package id.bni.nara.module.accounts.service;

import id.bni.nara.common.util.AccountMaskingUtil;
import id.bni.nara.common.util.WibTimeUtil;
import id.bni.nara.module.accounts.model.dto.response.AccountItemDto;
import id.bni.nara.module.accounts.model.dto.response.EwalletSummaryItemDto;
import id.bni.nara.module.accounts.model.dto.response.GrowthOverviewDataDto;
import id.bni.nara.module.accounts.model.dto.response.GrowthPortfolioDto;
import id.bni.nara.module.accounts.model.dto.response.GrowthProductItemDto;
import id.bni.nara.module.accounts.model.dto.response.PromoItemDto;
import id.bni.nara.module.accounts.model.entity.Account;
import id.bni.nara.module.accounts.repository.AccountRepository;
import id.bni.nara.module.accounts.repository.EwalletAccountRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;

@Service
public class AccountsService {

    private static final DateTimeFormatter PROMO_DAY_MONTH =
            DateTimeFormatter.ofPattern("d MMM", Locale.forLanguageTag("id-ID"));

    private final AccountRepository accountRepository;
    private final EwalletAccountRepository ewalletAccountRepository;

    public AccountsService(AccountRepository accountRepository, EwalletAccountRepository ewalletAccountRepository) {
        this.accountRepository = accountRepository;
        this.ewalletAccountRepository = ewalletAccountRepository;
    }

    @Transactional(readOnly = true)
    public List<AccountItemDto> getAccounts(String userId) {
        return accountRepository.findByUserIdOrderByIsPrimaryDescAccountNumberAsc(userId).stream()
                .filter(a -> "ACTIVE".equals(a.getStatus()))
                .map(AccountsService::toDto)
                .toList();
    }

    public static AccountItemDto toDto(Account entity) {
        return new AccountItemDto(
                entity.getId(),
                entity.getProductName(),
                entity.getAccountNumber(),
                AccountMaskingUtil.maskAccountNumber(entity.getAccountNumber()),
                entity.isPrimaryAccount(),
                entity.getCurrency().trim(),
                entity.getEffectiveBalance().longValue(),
                entity.getCardTheme()
        );
    }

    @Transactional(readOnly = true)
    public List<EwalletSummaryItemDto> getEwalletSummaries(String userId) {
        return ewalletAccountRepository.findByUserIdOrderByProviderCodeAsc(userId).stream()
                .map(w -> new EwalletSummaryItemDto(
                        w.getProviderCode(),
                        w.getProviderName(),
                        w.isLinkedAccount(),
                        w.isLinkedAccount() ? w.getCachedBalance().longValue() : null
                ))
                .toList();
    }

    public List<PromoItemDto> getPromos(String placement) {
        YearMonth currentYm = YearMonth.now(WibTimeUtil.WIB_ZONE);
        YearMonth nextYm = currentYm.plusMonths(1);
        YearMonth prevYm = currentYm.minusMonths(1);
        String currRange = "1 - " + currentYm.atEndOfMonth().format(PROMO_DAY_MONTH);
        String crossYearRange = currentYm.atDay(1).format(PROMO_DAY_MONTH) + " - " + nextYm.atDay(10).format(PROMO_DAY_MONTH);
        String quarterRange = prevYm.atDay(1).format(PROMO_DAY_MONTH) + " - " + currentYm.atEndOfMonth().format(PROMO_DAY_MONTH);

        if ("prelogin".equalsIgnoreCase(placement)) {
            return List.of(
                    new PromoItemDto("prm_pre_01", crossYearRange,
                            "Selalu Ada Cara Baru Rayain Akhir Tahunmu", "QRIS & Kartu BNI",
                            "Promo", null, "#E7F3B5"),
                    new PromoItemDto("prm_pre_02", currRange,
                            "Cashback QRIS hingga Rp50.000", "Merchant Pilihan",
                            "QRIS", null, "#DDF5EF")
            );
        }
        return List.of(
                new PromoItemDto("prm_dash_01", currRange,
                        "Beli ST017 Cashback s.d Rp15 Juta", "Investasi aman dijamin negara",
                        "ST017", null, "#F7F8FA"),
                new PromoItemDto("prm_dash_02", quarterRange,
                        "Joumpa Airport VIP Service", "Nikmati layanan bandara eksklusif",
                        "Lifestyle", null, "#EEEAFB")
        );
    }

    public GrowthOverviewDataDto getGrowthOverview() {
        GrowthPortfolioDto portfolio = new GrowthPortfolioDto(
                "Dana Pensiun",
                2_500_000L,
                12_500L,
                0.5
        );
        List<GrowthProductItemDto> products = List.of(
                new GrowthProductItemDto(
                        "LIFE_GOALS", "Nabung otomatis", "Life Goals", null, "Cashback",
                        "Capai impianmu dengan diproteksi asuransi.",
                        false,
                        "Life Goals lagi tidak tersedia",
                        "Kamu bisa kembali setelah jam 02.00 WIB untuk mengakses fitur Life Goals."
                ),
                new GrowthProductItemDto(
                        "DEPOSITO", "Bunga menarik", "Deposito", null, null,
                        "Banyak opsi mata uang, bunga sampai 4% p.a.",
                        false,
                        "Deposito lagi tidak tersedia",
                        "Kamu bisa kembali lagi setelah 02.00 WIB untuk buka atau cairin Deposito."
                ),
                new GrowthProductItemDto(
                        "REKSA_DANA", "Banyak pilihan", "Reksa Dana", null, null,
                        "Dikelola oleh profesional, mulai dari Rp10.000.",
                        true, null, null
                ),
                new GrowthProductItemDto(
                        "OBLIGASI_SUKUK", "Dijamin negara", "Obligasi/Sukuk", null, null,
                        "Untuk passive income, mulai dari Rp1.000.000.",
                        true, null, null
                ),
                new GrowthProductItemDto(
                        "EMAS", "Jaga nilai asetmu", "Emas", "Pegadaian", null,
                        "Lindungi asetmu dengan investasi emas terpercaya.",
                        true, null, null
                )
        );
        return new GrowthOverviewDataDto(portfolio, products);
    }
}
