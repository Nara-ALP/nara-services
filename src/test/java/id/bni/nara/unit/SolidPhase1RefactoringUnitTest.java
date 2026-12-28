package id.bni.nara.unit;

import id.bni.nara.common.config.SecurityProperties;
import id.bni.nara.common.constants.ErrorCodeEnum;
import id.bni.nara.common.exception.error.BusinessException;
import id.bni.nara.common.security.JwtAuthenticationFilter;
import id.bni.nara.common.security.JwtService;
import id.bni.nara.common.security.SessionValidationPort;
import id.bni.nara.common.util.WibTimeUtil;
import id.bni.nara.module.accounts.model.constants.AccountErrorEnum;
import id.bni.nara.module.accounts.model.entity.Account;
import id.bni.nara.module.accounts.repository.AccountRepository;
import id.bni.nara.module.accounts.service.AccountBalanceService;
import id.bni.nara.module.admin.model.constants.AdminCatalogAuditEventEnum;
import id.bni.nara.module.admin.model.dto.request.BankUpdateRequest;
import id.bni.nara.module.admin.model.dto.request.TransferMethodUpdateRequest;
import id.bni.nara.module.admin.service.AdminBankService;
import id.bni.nara.module.admin.service.AdminTransferMethodService;
import id.bni.nara.module.assistant.model.constants.AiProviderTypeEnum;
import id.bni.nara.module.auth.service.SecurityEventService;
import id.bni.nara.module.transactions.model.constants.LedgerCategoryCodeEnum;
import id.bni.nara.module.transactions.model.constants.LedgerEntryCodeEnum;
import id.bni.nara.module.transactions.model.dto.internal.DebitLedgerPostingCommand;
import id.bni.nara.module.transactions.model.entity.AccountLedgerEntry;
import id.bni.nara.module.transactions.repository.AccountLedgerEntryRepository;
import id.bni.nara.module.transactions.service.LedgerPostingService;
import id.bni.nara.module.transfers.model.entity.Bank;
import id.bni.nara.module.transfers.model.entity.TransferMethod;
import id.bni.nara.module.transfers.repository.BankRepository;
import id.bni.nara.module.transfers.repository.TransferMethodRepository;
import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.context.SecurityContextHolder;
import tools.jackson.databind.ObjectMapper;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class SolidPhase1RefactoringUnitTest {

    @Mock
    private AccountRepository accountRepository;
    @Mock
    private AccountLedgerEntryRepository accountLedgerEntryRepository;
    @Mock
    private SessionValidationPort sessionValidationPort;

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void jwtFilterDelegatesToSessionValidationPortWithoutModuleAuthCoupling() throws Exception {
        JwtService jwtService = new JwtService(new SecurityProperties("super-secret-jwt-key-minimum-32-chars", 900, 7, ""));
        JwtAuthenticationFilter filter = new JwtAuthenticationFilter(jwtService, sessionValidationPort, new ObjectMapper());
        String token = jwtService.issueAccessToken("usr_01", "nara@bni.co.id", "CUSTOMER", "ses_01");

        doThrow(new BusinessException(ErrorCodeEnum.ACCOUNT_INACTIVE))
                .when(sessionValidationPort).validateActiveSessionAndUser(any());

        MockHttpServletRequest req = new MockHttpServletRequest("GET", "/api/v1/accounts");
        req.addHeader("Authorization", "Bearer " + token);
        MockHttpServletResponse res = new MockHttpServletResponse();
        FilterChain chain = mock(FilterChain.class);

        filter.doFilter(req, res, chain);

        verify(sessionValidationPort).validateActiveSessionAndUser(any());
        verify(chain, never()).doFilter(any(), any());
        assertThat(res.getStatus()).isEqualTo(403);
        assertThat(res.getContentAsString()).contains(ErrorCodeEnum.ACCOUNT_INACTIVE.getCode());
    }

    @Test
    void accountDomainEnforcesBalanceInvariantsOnDebitCreditAndInitialize() {
        Account account = new Account();
        account.initializeBalance(new BigDecimal("500000.00"));
        OffsetDateTime now = WibTimeUtil.nowWib();

        BigDecimal afterDebit = account.debit(new BigDecimal("125000.00"), now);
        assertThat(afterDebit).isEqualByComparingTo("375000.00");
        assertThat(account.getEffectiveBalance()).isEqualByComparingTo("375000.00");
        assertThat(account.getUpdatedAt()).isEqualTo(now);

        BigDecimal afterCredit = account.credit(new BigDecimal("25000.00"), now.plusSeconds(5));
        assertThat(afterCredit).isEqualByComparingTo("400000.00");

        assertThatThrownBy(() -> account.debit(BigDecimal.ZERO, now))
                .isInstanceOf(BusinessException.class)
                .hasMessage(AccountErrorEnum.INVALID_DEBIT_AMOUNT.getMessage());

        assertThatThrownBy(() -> account.debit(new BigDecimal("500000.00"), now))
                .isInstanceOf(BusinessException.class)
                .hasMessage(AccountErrorEnum.INSUFFICIENT_EFFECTIVE_BALANCE.getMessage());

        assertThatThrownBy(() -> account.initializeBalance(new BigDecimal("-1")))
                .isInstanceOf(BusinessException.class)
                .hasMessage(AccountErrorEnum.INVALID_INITIAL_BALANCE.getMessage());
    }

    @Test
    void accountBalanceServiceAndLedgerPostingServiceEncapsulatePersistence() {
        AccountBalanceService balanceService = new AccountBalanceService(accountRepository);
        Account account = new Account();
        account.setId("acc_01");
        account.initializeBalance(new BigDecimal("200000.00"));
        OffsetDateTime now = WibTimeUtil.nowWib();

        BigDecimal remaining = balanceService.debitLockedAccount(account, new BigDecimal("50000.00"), now);
        assertThat(remaining).isEqualByComparingTo("150000.00");
        verify(accountRepository).save(account);

        LedgerPostingService ledgerService = new LedgerPostingService(accountLedgerEntryRepository);
        ledgerService.postDebit(new DebitLedgerPostingCommand(
                "acc_01", "trf_01", null,
                LedgerEntryCodeEnum.TRANSFER, LedgerCategoryCodeEnum.OUTGOING_TRANSFER,
                "BNI · Siti", "Transfer", new BigDecimal("50000.00"), remaining, now
        ));

        ArgumentCaptor<AccountLedgerEntry> captor = ArgumentCaptor.forClass(AccountLedgerEntry.class);
        verify(accountLedgerEntryRepository).save(captor.capture());
        assertThat(captor.getValue().getAccountId()).isEqualTo("acc_01");
        assertThat(captor.getValue().getTransferId()).isEqualTo("trf_01");
        assertThat(captor.getValue().getBalanceAfter()).isEqualByComparingTo("150000.00");
    }

    @Test
    void aiProviderTypeEnumResolvesSafelyWithoutRawStrings() {
        assertThat(AiProviderTypeEnum.fromConfigValue("onnx-local")).isEqualTo(AiProviderTypeEnum.ONNX_LOCAL);
        assertThat(AiProviderTypeEnum.fromConfigValue("  OPENAI-COMPATIBLE ")).isEqualTo(AiProviderTypeEnum.OPENAI_COMPATIBLE);
        assertThat(AiProviderTypeEnum.fromConfigValue("gemini")).isEqualTo(AiProviderTypeEnum.GEMINI);
        assertThat(AiProviderTypeEnum.fromConfigValue(null)).isEqualTo(AiProviderTypeEnum.DISABLED);
        assertThat(AiProviderTypeEnum.fromConfigValue("unknown-provider")).isEqualTo(AiProviderTypeEnum.DISABLED);
    }

    @Test
    void splitAdminCatalogServicesEnforceDomainRulesAndEmitAuditEnums() {
        BankRepository bankRepository = mock(BankRepository.class);
        TransferMethodRepository methodRepository = mock(TransferMethodRepository.class);
        SecurityEventService securityEventService = mock(SecurityEventService.class);

        AdminBankService bankService = new AdminBankService(bankRepository, securityEventService);
        Bank homeBank = new Bank();
        homeBank.setBankCode("009");
        homeBank.setIsHomeBank(1);
        when(bankRepository.findById("009")).thenReturn(Optional.of(homeBank));

        assertThatThrownBy(() -> bankService.updateBank(
                "adm_01", "009", new BankUpdateRequest("BNI", "BNI", "BNINIDJA", true, true, false)))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("tidak boleh dinonaktifkan");

        AdminTransferMethodService methodService = new AdminTransferMethodService(methodRepository, securityEventService);
        TransferMethod method = new TransferMethod();
        method.setMethodCode("BI_FAST");
        method.setMethodName("BI Fast");
        method.setFeeAmount(BigDecimal.valueOf(2500));
        method.setMinAmount(BigDecimal.valueOf(10000));
        method.setMaxAmount(BigDecimal.valueOf(250_000_000));
        method.setIsActive(1);
        when(methodRepository.findById("BI_FAST")).thenReturn(Optional.of(method));
        when(methodRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));

        methodService.updateTransferMethod("adm_01", "BI_FAST", new TransferMethodUpdateRequest(2500L, 10000L, 250_000_000L, true));
        verify(securityEventService).recordSecurityEvent(
                eq("adm_01"),
                eq(AdminCatalogAuditEventEnum.ADMIN_TRANSFER_METHOD_UPDATED.getEventCode()),
                any()
        );
    }
}
