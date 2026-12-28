package id.bni.nara.module.accounts.service;

import id.bni.nara.module.accounts.model.entity.Account;
import id.bni.nara.module.accounts.repository.AccountRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.Optional;

/**
 * Public facade owned by {@code module.accounts} for pessimistic locking and balance mutations,
 * preventing other modules from mutating {@link Account} balances via {@link AccountRepository} directly.
 */
@Service
@RequiredArgsConstructor
public class AccountBalanceService {

    private final AccountRepository accountRepository;

    @Transactional
    public Optional<Account> lockOwnedAccount(String accountId, String userId) {
        return accountRepository.findByIdAndUserIdForUpdate(accountId.trim(), userId);
    }

    @Transactional(readOnly = true)
    public boolean accountExists(String accountId) {
        return accountRepository.findById(accountId.trim()).isPresent();
    }

    @Transactional
    public BigDecimal debitLockedAccount(Account lockedAccount, BigDecimal totalAmount, OffsetDateTime executedAt) {
        BigDecimal remainingBalance = lockedAccount.debit(totalAmount, executedAt);
        accountRepository.save(lockedAccount);
        return remainingBalance;
    }
}
