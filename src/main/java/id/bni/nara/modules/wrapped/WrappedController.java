package id.bni.nara.modules.wrapped;

import id.bni.nara.common.api.ApiException;
import id.bni.nara.common.api.ApiResponse;
import id.bni.nara.common.api.ErrorCode;
import id.bni.nara.common.security.AuthPrincipal;
import id.bni.nara.common.security.CryptoHashUtil;
import id.bni.nara.common.util.CategoryMetaCatalog;
import id.bni.nara.common.util.WibTimeUtil;
import id.bni.nara.modules.gamification.GamificationDtos;
import id.bni.nara.modules.gamification.GamificationService;
import id.bni.nara.modules.privacy.PrivacyService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import tools.jackson.databind.ObjectMapper;

import java.time.OffsetDateTime;
import java.util.*;

@RestController
@RequestMapping("/api/v1/assistant/wrapped")
@Tag(name = "wondr Wrapped (MVP-05)", description = "Kilas finansial 6-slide deterministik bulanan")
public class WrappedController {

    private final WrappedService wrappedService;

    public WrappedController(WrappedService wrappedService) {
        this.wrappedService = wrappedService;
    }

    @GetMapping
    @Operation(summary = "Ambil ringkasan 6-slide wondr Wrapped deterministik untuk suatu periode")
    public ApiResponse<WrappedDtos.WondrWrappedDataDto> getWrapped(
            @AuthenticationPrincipal AuthPrincipal principal,
            @RequestParam(required = false) String period
    ) {
        return ApiResponse.ok("Kilas finansial berhasil disusun",
                wrappedService.getWrapped(principal.userId(), period));
    }
}

final class WrappedDtos {
    private WrappedDtos() {}

    public record TopCategoryDto(String code, String name, double sharePct, long totalAmount, int transactionCount) {}
    public record TopMerchantDto(String name, int visitCount, long totalAmount, String favoriteCategory) {}
    public record PeakHourPatternDto(String windowLabel, int sharePct, String headline, String insightCopy) {}
    public record TopPartnerDto(String name, String bankName, int interactionCount, long totalAmount) {}
    public record RpgSummaryDto(
            int level, int xp, String financialClassTitle, String financialClassDescription,
            int unlockedBadgesCount, int totalBadgesCount, int pinnedBadgesCount, long totalVoucherSaved
    ) {}

    public record WondrWrappedDataDto(
            String period,
            String periodLabel,
            int activeDaysCount,
            int totalTransactionsCount,
            TopCategoryDto topCategory,
            TopMerchantDto topMerchant,
            PeakHourPatternDto peakHourPattern,
            TopPartnerDto topPartner,
            RpgSummaryDto rpgSummary,
            String personalityTagline
    ) {}
}

@Service
class WrappedService {

    private final JdbcTemplate jdbcTemplate;
    private final PrivacyService privacyService;
    private final GamificationService gamificationService;
    private final ObjectMapper objectMapper;

    WrappedService(
            JdbcTemplate jdbcTemplate,
            PrivacyService privacyService,
            GamificationService gamificationService,
            ObjectMapper objectMapper
    ) {
        this.jdbcTemplate = jdbcTemplate;
        this.privacyService = privacyService;
        this.gamificationService = gamificationService;
        this.objectMapper = objectMapper;
    }

    @Transactional
    public WrappedDtos.WondrWrappedDataDto getWrapped(String userId, String periodParam) {
        if (!privacyService.isWrappedAllowed(userId)) {
            throw new ApiException(ErrorCode.FORBIDDEN,
                    "Fitur wondr Wrapped dinonaktifkan di AI Privacy Vault. Aktifkan izin analitik untuk membukanya.");
        }

        String currentPeriod = WibTimeUtil.currentPeriodYm();
        String period = (periodParam == null || periodParam.isBlank()) ? currentPeriod : periodParam.trim();
        boolean isClosedPastMonth = period.compareTo(currentPeriod) < 0;

        if (isClosedPastMonth) {
            List<String> cached = jdbcTemplate.queryForList(
                    "SELECT payload_json FROM WRAPPED_MONTHLY_SNAPSHOTS WHERE user_id = ? AND period_ym = ?",
                    String.class, userId, period
            );
            if (!cached.isEmpty()) {
                try {
                    return objectMapper.readValue(cached.getFirst(), WrappedDtos.WondrWrappedDataDto.class);
                } catch (Exception ignored) {
                    // recompute if stale json format
                }
            }
        }

        WrappedDtos.WondrWrappedDataDto computed = computeDeterministically(userId, period);
        if (isClosedPastMonth) {
            try {
                String json = objectMapper.writeValueAsString(computed);
                jdbcTemplate.update(
                        """
                        MERGE INTO WRAPPED_MONTHLY_SNAPSHOTS t
                        USING (SELECT ? AS user_id, ? AS period_ym FROM DUAL) s
                        ON (t.user_id = s.user_id AND t.period_ym = s.period_ym)
                        WHEN NOT MATCHED THEN
                            INSERT (id, user_id, period_ym, payload_json)
                            VALUES (?, ?, ?, ?)
                        """,
                        userId, period, "wrp_" + CryptoHashUtil.newUuid().substring(0, 8), userId, period, json
                );
            } catch (Exception ignored) {
                // ignore cache write issues
            }
        }
        return computed;
    }

    private WrappedDtos.WondrWrappedDataDto computeDeterministically(String userId, String period) {
        List<Map<String, Object>> txs = jdbcTemplate.queryForList(
                """
                SELECT entry_type, category_code, merchant_name, amount, created_at, counterparty_name, counterparty_bank, transfer_id
                FROM v_all_transactions
                WHERE user_id = ? AND period_ym = ?
                ORDER BY created_at DESC
                """,
                userId, period
        );

        Set<String> activeDays = new HashSet<>();
        long totalExpense = 0L;
        Map<String, long[]> catAgg = new HashMap<>(); // [sum, count]
        Map<String, Object[]> merchantAgg = new HashMap<>(); // [sum, count, catCode]
        Map<String, int[]> hourBuckets = new HashMap<>();
        Map<String, Object[]> partnerAgg = new HashMap<>(); // [sum, count, bank]

        for (Map<String, Object> tx : txs) {
            OffsetDateTime dt = toWibOffset(tx.get("CREATED_AT"));
            OffsetDateTime wibDt = dt.atZoneSameInstant(WibTimeUtil.WIB_ZONE).toOffsetDateTime();
            activeDays.add(wibDt.toLocalDate().toString());

            int hour = wibDt.getHour();
            String bucket = hour >= 6 && hour < 12 ? "MORNING"
                    : (hour >= 12 && hour < 15 ? "NOON"
                    : (hour >= 15 && hour < 18 ? "AFTERNOON" : "NIGHT"));
            hourBuckets.computeIfAbsent(bucket, k -> new int[]{0})[0]++;

            String entryType = String.valueOf(tx.get("ENTRY_TYPE"));
            long amt = ((Number) tx.get("AMOUNT")).longValue();
            if ("DEBIT".equals(entryType)) {
                String cat = String.valueOf(tx.get("CATEGORY_CODE"));
                totalExpense += amt;
                long[] ca = catAgg.computeIfAbsent(cat, k -> new long[]{0L, 0L});
                ca[0] += amt;
                ca[1] += 1;

                String merchant = tx.get("MERCHANT_name") != null ? String.valueOf(tx.get("MERCHANT_name"))
                        : (tx.get("MERCHANT_NAME") != null ? String.valueOf(tx.get("MERCHANT_NAME")) : null);
                if (merchant != null && !merchant.isBlank() && !"FEE".equals(cat)) {
                    Object[] ma = merchantAgg.computeIfAbsent(merchant, k -> new Object[]{0L, 0, cat});
                    ma[0] = ((Long) ma[0]) + amt;
                    ma[1] = ((Integer) ma[1]) + 1;
                }

                if ("OUTGOING_TRANSFER".equals(cat) && merchant != null) {
                    String partnerName = tx.get("COUNTERPARTY_NAME") != null
                            ? String.valueOf(tx.get("COUNTERPARTY_NAME")) : merchant;
                    String partnerBank = tx.get("COUNTERPARTY_BANK") != null
                            ? String.valueOf(tx.get("COUNTERPARTY_BANK")) : "BNI";
                    Object[] pa = partnerAgg.computeIfAbsent(partnerName, k -> new Object[]{0L, 0, partnerBank});
                    pa[0] = ((Long) pa[0]) + amt;
                    pa[1] = ((Integer) pa[1]) + 1;
                }
            }
        }

        final long finalTotalExpense = totalExpense;
        WrappedDtos.TopCategoryDto topCategory = catAgg.entrySet().stream()
                .max(Comparator.comparingLong(e -> e.getValue()[0]))
                .map(e -> {
                    var meta = CategoryMetaCatalog.get(e.getKey());
                    long amt = e.getValue()[0];
                    int cnt = (int) e.getValue()[1];
                    double share = finalTotalExpense > 0 ? Math.round((amt * 1000.0) / finalTotalExpense) / 10.0 : 0.0;
                    return new WrappedDtos.TopCategoryDto(meta.code(), meta.name(), share, amt, cnt);
                })
                .orElse(new WrappedDtos.TopCategoryDto("NONE", "Belum ada transaksi", 0.0, 0L, 0));

        WrappedDtos.TopMerchantDto topMerchant = merchantAgg.entrySet().stream()
                .max(Comparator.<Map.Entry<String, Object[]>>comparingInt(e -> (Integer) e.getValue()[1])
                        .thenComparingLong(e -> (Long) e.getValue()[0]))
                .map(e -> {
                    String favCat = CategoryMetaCatalog.get(String.valueOf(e.getValue()[2])).name();
                    return new WrappedDtos.TopMerchantDto(
                            e.getKey(), (Integer) e.getValue()[1], (Long) e.getValue()[0], favCat
                    );
                })
                .orElse(new WrappedDtos.TopMerchantDto("Belum ada merchant favorit", 0, 0L, "-"));

        String peakBucket = hourBuckets.entrySet().stream()
                .max(Comparator.comparingInt(e -> e.getValue()[0]))
                .map(Map.Entry::getKey)
                .orElse("NOON");
        int peakCount = hourBuckets.getOrDefault(peakBucket, new int[]{0})[0];
        int peakShare = txs.isEmpty() ? 0 : (int) Math.round((peakCount * 100.0) / txs.size());
        WrappedDtos.PeakHourPatternDto peakPattern = switch (peakBucket) {
            case "MORNING" -> new WrappedDtos.PeakHourPatternDto("Pagi (06:00–11:59 WIB)", peakShare,
                    "Pagi Produktif!", "Kamu paling aktif bertransaksi di pagi hari sebelum sibuk.");
            case "AFTERNOON" -> new WrappedDtos.PeakHourPatternDto("Sore (15:00–17:59 WIB)", peakShare,
                    "Sore Penuh Aksi!", "Jam pulang kerja jadi waktu andalan transaksimu.");
            case "NIGHT" -> new WrappedDtos.PeakHourPatternDto("Malam (18:00–23:59 WIB)", peakShare,
                    "Malam Santai & Terencana!", "Sebagian besar transfer dan jajanmu terjadi di malam hari.");
            default -> new WrappedDtos.PeakHourPatternDto("Siang (12:00–14:59 WIB)", peakShare,
                    "Siangmu Penuh Gerak!", "Jam makan siang jadi waktu andalanmu bertransaksi dengan cepat.");
        };

        WrappedDtos.TopPartnerDto topPartner = partnerAgg.entrySet().stream()
                .max(Comparator.<Map.Entry<String, Object[]>>comparingInt(e -> (Integer) e.getValue()[1])
                        .thenComparingLong(e -> (Long) e.getValue()[0]))
                .map(e -> new WrappedDtos.TopPartnerDto(
                        e.getKey(), String.valueOf(e.getValue()[2]), (Integer) e.getValue()[1], (Long) e.getValue()[0]
                ))
                .orElse(new WrappedDtos.TopPartnerDto("Belum ada partner transfer", "BNI", 0, 0L));

        GamificationDtos.RewardsWalletDataDto rewards = gamificationService.getRewardsWallet(userId);
        int unlockedBadges = (int) rewards.badges().stream().filter(GamificationDtos.BadgeItemDto::unlocked).count();
        long voucherSaved = rewards.vouchers().stream().mapToLong(GamificationDtos.VoucherItemDto::discountAmount).sum();

        WrappedDtos.RpgSummaryDto rpgSummary = new WrappedDtos.RpgSummaryDto(
                rewards.profile().level(),
                rewards.profile().xp(),
                rewards.profile().financialClass().title(),
                rewards.profile().financialClass().description(),
                unlockedBadges,
                rewards.badges().size(),
                rewards.profile().pinnedBadgeIds().size(),
                voucherSaved
        );

        String tagline = rewards.profile().financialClass().title()
                + " · Kebiasaan sehatmu makin konsisten bulan ini!";

        return new WrappedDtos.WondrWrappedDataDto(
                period,
                WibTimeUtil.formatMonthLabel(period),
                activeDays.size(),
                txs.size(),
                topCategory,
                topMerchant,
                peakPattern,
                topPartner,
                rpgSummary,
                tagline
        );
    }

    private OffsetDateTime toWibOffset(Object val) {
        if (val instanceof OffsetDateTime odt) return odt;
        if (val instanceof java.sql.Timestamp ts) return WibTimeUtil.toWib(ts.toInstant());
        return WibTimeUtil.nowWib();
    }
}
