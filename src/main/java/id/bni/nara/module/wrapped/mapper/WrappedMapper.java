package id.bni.nara.module.wrapped.mapper;

import id.bni.nara.common.util.CategoryMetaCatalog;
import id.bni.nara.module.gamification.model.dto.response.BadgeItemDto;
import id.bni.nara.module.gamification.model.dto.response.RewardsWalletDataDto;
import id.bni.nara.module.gamification.model.dto.response.VoucherItemDto;
import id.bni.nara.module.transfers.model.constants.TransferLedgerDescriptionEnum;
import id.bni.nara.module.wrapped.model.Tally;
import id.bni.nara.module.wrapped.model.constants.PeakHourBucketEnum;
import id.bni.nara.module.wrapped.model.dto.response.PeakHourPatternDto;
import id.bni.nara.module.wrapped.model.dto.response.RpgSummaryDto;
import id.bni.nara.module.wrapped.model.dto.response.TopCategoryDto;
import id.bni.nara.module.wrapped.model.dto.response.TopMerchantDto;
import id.bni.nara.module.wrapped.model.dto.response.TopPartnerDto;
import org.springframework.stereotype.Component;

@Component
public class WrappedMapper {

    public static final String DEFAULT_PARTNER_BANK = "BNI";

    private static final TopCategoryDto EMPTY_TOP_CATEGORY =
            new TopCategoryDto("NONE", "Belum ada transaksi", 0.0, 0L, 0);
    private static final TopMerchantDto EMPTY_TOP_MERCHANT =
            new TopMerchantDto("Belum ada merchant favorit", 0, 0L, "-");
    private static final TopPartnerDto EMPTY_TOP_PARTNER =
            new TopPartnerDto("Belum ada partner transfer", DEFAULT_PARTNER_BANK, 0, 0L);

    public record Partner(String name, String bank) {}

    /**
     * Seeded transfers have no TRANSFERS row, so the view hands back the ledger label "BANK · NAME" with no bank.
     * Split it the way TransferLedgerService writes it instead of labelling every such partner as BNI.
     */
    public static Partner toPartner(String counterpartyName, String counterpartyBank, String merchantName) {
        String name = counterpartyName != null ? counterpartyName : merchantName;
        if (counterpartyBank != null) {
            return new Partner(name, counterpartyBank);
        }
        String separator = TransferLedgerDescriptionEnum.MERCHANT_SEPARATOR.getValue();
        int at = name.indexOf(separator);
        return at > 0
                ? new Partner(name.substring(at + separator.length()), name.substring(0, at))
                : new Partner(name, DEFAULT_PARTNER_BANK);
    }

    /** {@code totalExpense} is the month's total DEBIT amount; share is rounded to one decimal. */
    public TopCategoryDto toTopCategoryDto(String categoryCode, Tally tally, long totalExpense) {
        CategoryMetaCatalog.CategoryMeta meta = CategoryMetaCatalog.get(categoryCode);
        double share = totalExpense > 0 ? Math.round((tally.getSum() * 1000.0) / totalExpense) / 10.0 : 0.0;
        return new TopCategoryDto(meta.code(), meta.name(), share, tally.getSum(), tally.getCount());
    }

    /** Merchant tally label = category code of the merchant's first transaction. */
    public TopMerchantDto toTopMerchantDto(String merchantName, Tally tally) {
        String favoriteCategory = CategoryMetaCatalog.get(tally.getLabel()).name();
        return new TopMerchantDto(merchantName, tally.getCount(), tally.getSum(), favoriteCategory);
    }

    /** Partner tally label = bank of the partner's first transfer. */
    public TopPartnerDto toTopPartnerDto(String partnerName, Tally tally) {
        return new TopPartnerDto(partnerName, tally.getLabel(), tally.getCount(), tally.getSum());
    }

    public PeakHourPatternDto toPeakHourPatternDto(PeakHourBucketEnum bucket, int sharePct) {
        return new PeakHourPatternDto(bucket.getWindowLabel(), sharePct, bucket.getHeadline(), bucket.getInsightCopy());
    }

    public RpgSummaryDto toRpgSummaryDto(RewardsWalletDataDto rewards) {
        int unlockedBadges = (int) rewards.badges().stream().filter(BadgeItemDto::unlocked).count();
        // Only redeemed vouchers saved the user money; unused ones are a promise, not savings.
        long voucherSaved = rewards.vouchers().stream()
                .filter(v -> "USED".equals(v.status()))
                .mapToLong(VoucherItemDto::discountAmount)
                .sum();
        return new RpgSummaryDto(
                rewards.profile().level(),
                rewards.profile().xp(),
                rewards.profile().financialClass().title(),
                rewards.profile().financialClass().description(),
                unlockedBadges,
                rewards.badges().size(),
                rewards.profile().pinnedBadgeIds().size(),
                voucherSaved
        );
    }

    public String toPersonalityTagline(RewardsWalletDataDto rewards) {
        return rewards.profile().financialClass().title() + " · Begini pola transaksimu bulan ini.";
    }

    public TopCategoryDto emptyTopCategory() {
        return EMPTY_TOP_CATEGORY;
    }

    public TopMerchantDto emptyTopMerchant() {
        return EMPTY_TOP_MERCHANT;
    }

    public TopPartnerDto emptyTopPartner() {
        return EMPTY_TOP_PARTNER;
    }
}
