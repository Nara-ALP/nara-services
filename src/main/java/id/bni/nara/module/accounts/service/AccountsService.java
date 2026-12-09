package id.bni.nara.module.accounts.service;

import id.bni.nara.common.util.WibTimeUtil;
import id.bni.nara.module.accounts.mapper.AccountMapper;
import id.bni.nara.module.accounts.model.constants.AccountStatusEnum;
import id.bni.nara.module.accounts.model.constants.GrowthPortfolioCatalogEnum;
import id.bni.nara.module.accounts.model.constants.GrowthProductCatalogEnum;
import id.bni.nara.module.accounts.model.constants.PromoCatalogEnum;
import id.bni.nara.module.accounts.model.constants.PromoPeriodTypeEnum;
import id.bni.nara.module.accounts.model.constants.PromoPlacementEnum;
import id.bni.nara.module.accounts.model.dto.response.AccountItemDto;
import id.bni.nara.module.accounts.model.dto.response.EwalletSummaryItemDto;
import id.bni.nara.module.accounts.model.dto.response.GrowthOverviewDataDto;
import id.bni.nara.module.accounts.model.dto.response.GrowthPortfolioDto;
import id.bni.nara.module.accounts.model.dto.response.GrowthProductItemDto;
import id.bni.nara.module.accounts.model.dto.response.PromoItemDto;
import id.bni.nara.module.accounts.repository.AccountRepository;
import id.bni.nara.module.accounts.repository.EwalletAccountRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

@Slf4j
@Service
@RequiredArgsConstructor
public class AccountsService {

    private static final DateTimeFormatter PROMO_DAY_MONTH =
            DateTimeFormatter.ofPattern("d MMM", Locale.forLanguageTag("id-ID"));

    private final AccountRepository accountRepository;
    private final EwalletAccountRepository ewalletAccountRepository;
    private final AccountMapper accountMapper;

    @Transactional(readOnly = true)
    public List<AccountItemDto> getAccounts(String userId) {
        return accountRepository
                .findByUserIdAndStatusOrderByIsPrimaryDescAccountNumberAsc(userId, AccountStatusEnum.ACTIVE.name())
                .stream()
                .map(accountMapper::toAccountItemDto)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<EwalletSummaryItemDto> getEwalletSummaries(String userId) {
        return ewalletAccountRepository.findByUserIdOrderByProviderCodeAsc(userId).stream()
                .map(accountMapper::toEwalletSummaryDto)
                .toList();
    }

    public List<PromoItemDto> getPromos(String placement) {
        PromoPlacementEnum resolvedPlacement = PromoPlacementEnum.from(placement);
        YearMonth currentYm = YearMonth.now(WibTimeUtil.WIB_ZONE);

        return PromoCatalogEnum.findByPlacement(resolvedPlacement).stream()
                .map(promo -> accountMapper.toPromoItemDto(
                        promo,
                        formatPromoPeriod(promo.getPeriodType(), currentYm)
                ))
                .toList();
    }

    public GrowthOverviewDataDto getGrowthOverview() {
        GrowthPortfolioDto portfolio = accountMapper.toGrowthPortfolioDto(GrowthPortfolioCatalogEnum.DANA_PENSIUN);
        List<GrowthProductItemDto> products = Arrays.stream(GrowthProductCatalogEnum.values())
                .map(accountMapper::toGrowthProductItemDto)
                .toList();
        return new GrowthOverviewDataDto(portfolio, products);
    }

    private String formatPromoPeriod(PromoPeriodTypeEnum periodType, YearMonth currentYm) {
        return switch (periodType) {
            case CURRENT_MONTH -> "1 - " + currentYm.atEndOfMonth().format(PROMO_DAY_MONTH);
            case CROSS_MONTH_TEN -> currentYm.atDay(1).format(PROMO_DAY_MONTH)
                    + " - " + currentYm.plusMonths(1).atDay(10).format(PROMO_DAY_MONTH);
            case TWO_MONTH_WINDOW -> currentYm.minusMonths(1).atDay(1).format(PROMO_DAY_MONTH)
                    + " - " + currentYm.atEndOfMonth().format(PROMO_DAY_MONTH);
        };
    }
}
