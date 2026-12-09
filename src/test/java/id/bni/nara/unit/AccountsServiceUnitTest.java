package id.bni.nara.unit;

import id.bni.nara.common.constants.CurrencyCodeEnum;
import id.bni.nara.module.accounts.mapper.AccountMapper;
import id.bni.nara.module.accounts.model.constants.AccountStatusEnum;
import id.bni.nara.module.accounts.model.constants.CardThemeEnum;
import id.bni.nara.module.accounts.model.constants.GrowthProductCatalogEnum;
import id.bni.nara.module.accounts.model.dto.response.AccountItemDto;
import id.bni.nara.module.accounts.model.dto.response.EwalletSummaryItemDto;
import id.bni.nara.module.accounts.model.dto.response.GrowthOverviewDataDto;
import id.bni.nara.module.accounts.model.dto.response.GrowthProductItemDto;
import id.bni.nara.module.accounts.model.dto.response.PromoItemDto;
import id.bni.nara.module.accounts.model.entity.Account;
import id.bni.nara.module.accounts.model.entity.EwalletAccount;
import id.bni.nara.module.accounts.repository.AccountRepository;
import id.bni.nara.module.accounts.repository.EwalletAccountRepository;
import id.bni.nara.module.accounts.service.AccountsService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AccountsServiceUnitTest {

    @Mock
    private AccountRepository accountRepository;

    @Mock
    private EwalletAccountRepository ewalletAccountRepository;

    private AccountMapper accountMapper;
    private AccountsService accountsService;

    @BeforeEach
    void setUp() {
        accountMapper = new AccountMapper();
        accountsService = new AccountsService(accountRepository, ewalletAccountRepository, accountMapper);
    }

    @Test
    void getAccounts_queriesActiveStatusAndMapsViaAccountMapper() {
        Account account = new Account();
        account.setId("acc-001");
        account.setUserId("usr-001");
        account.setProductName("BNI Taplus Muda");
        account.setAccountNumber("1234567890");
        account.setIsPrimary(1);
        account.setCurrency("IDR ");
        account.setStatus(AccountStatusEnum.ACTIVE.name());
        account.setEffectiveBalance(new BigDecimal("1500000.00"));
        account.setCardTheme(CardThemeEnum.ORANGE.getTheme());

        when(accountRepository.findByUserIdAndStatusOrderByIsPrimaryDescAccountNumberAsc(
                "usr-001", AccountStatusEnum.ACTIVE.name()))
                .thenReturn(List.of(account));

        List<AccountItemDto> result = accountsService.getAccounts("usr-001");

        verify(accountRepository).findByUserIdAndStatusOrderByIsPrimaryDescAccountNumberAsc(
                "usr-001", AccountStatusEnum.ACTIVE.name());
        assertThat(result).hasSize(1);
        AccountItemDto dto = result.getFirst();
        assertThat(dto.id()).isEqualTo("acc-001");
        assertThat(dto.productName()).isEqualTo("BNI Taplus Muda");
        assertThat(dto.accountNumber()).isEqualTo("1234567890");
        assertThat(dto.maskedAccountNumber()).isEqualTo("******890");
        assertThat(dto.isPrimary()).isTrue();
        assertThat(dto.currency()).isEqualTo(CurrencyCodeEnum.IDR.name());
        assertThat(dto.effectiveBalance()).isEqualByComparingTo("1500000.00");
        assertThat(dto.cardTheme()).isEqualTo(CardThemeEnum.ORANGE.getTheme());
    }

    @Test
    void getEwalletSummaries_mapsLinkedBalanceAndUnlinkedNullBalance() {
        EwalletAccount linked = new EwalletAccount();
        linked.setProviderCode("GOPAY");
        linked.setProviderName("GoPay");
        linked.setIsLinked(1);
        linked.setCachedBalance(new BigDecimal("250000.00"));

        EwalletAccount unlinked = new EwalletAccount();
        unlinked.setProviderCode("OVO");
        unlinked.setProviderName("OVO");
        unlinked.setIsLinked(0);
        unlinked.setCachedBalance(new BigDecimal("50000.00"));

        when(ewalletAccountRepository.findByUserIdOrderByProviderCodeAsc("usr-001"))
                .thenReturn(List.of(linked, unlinked));

        List<EwalletSummaryItemDto> result = accountsService.getEwalletSummaries("usr-001");

        assertThat(result).hasSize(2);
        assertThat(result.get(0)).isEqualTo(new EwalletSummaryItemDto("GOPAY", "GoPay", true, new BigDecimal("250000.00")));
        assertThat(result.get(1)).isEqualTo(new EwalletSummaryItemDto("OVO", "OVO", false, null));
    }

    @Test
    void getPromos_resolvesPreloginAndDashboardPlacementsWithFormattedPeriods() {
        List<PromoItemDto> preloginLower = accountsService.getPromos("prelogin");
        List<PromoItemDto> preloginUpper = accountsService.getPromos("PRELOGIN");
        List<PromoItemDto> dashboardExplicit = accountsService.getPromos("dashboard");
        List<PromoItemDto> dashboardFallback = accountsService.getPromos(null);

        assertThat(preloginLower).extracting(PromoItemDto::id)
                .containsExactly("prm_pre_01", "prm_pre_02");
        assertThat(preloginUpper).isEqualTo(preloginLower);
        assertThat(preloginLower).allSatisfy(item -> assertThat(item.periodLabel()).isNotBlank());

        assertThat(dashboardExplicit).extracting(PromoItemDto::id)
                .containsExactly("prm_dash_01", "prm_dash_02");
        assertThat(dashboardFallback).isEqualTo(dashboardExplicit);
        assertThat(dashboardExplicit).allSatisfy(item -> assertThat(item.periodLabel()).isNotBlank());
    }

    @Test
    void getGrowthOverview_returnsPortfolioAndFiveCatalogProducts() {
        GrowthOverviewDataDto overview = accountsService.getGrowthOverview();

        assertThat(overview.portfolio().categoryName()).isEqualTo("Dana Pensiun");
        assertThat(overview.portfolio().totalValue()).isEqualByComparingTo("2500000");
        assertThat(overview.portfolio().growthAmount()).isEqualByComparingTo("12500");
        assertThat(overview.portfolio().growthPercentage()).isEqualByComparingTo("0.5");

        assertThat(overview.products()).hasSize(5);
        assertThat(overview.products()).extracting(GrowthProductItemDto::code)
                .containsExactly(
                        GrowthProductCatalogEnum.LIFE_GOALS.name(),
                        GrowthProductCatalogEnum.DEPOSITO.name(),
                        GrowthProductCatalogEnum.REKSA_DANA.name(),
                        GrowthProductCatalogEnum.OBLIGASI_SUKUK.name(),
                        GrowthProductCatalogEnum.EMAS.name()
                );
        assertThat(overview.products()).extracting(GrowthProductItemDto::isAvailable)
                .containsExactly(false, false, true, true, true);
    }
}
