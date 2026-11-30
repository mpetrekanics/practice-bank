package com.example.bank.account;

import com.example.bank.error.BusinessRuleException;
import com.example.bank.error.InvalidRequestException;
import com.example.bank.error.NotFoundException;
import java.math.BigDecimal;
import java.util.Currency;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AccountService {

    private final AccountRepository accountRepository;

    public AccountService(AccountRepository accountRepository) {
        this.accountRepository = accountRepository;
    }

    @Transactional
    public Account create(CreateAccountRequest request) {
        requireKnownCurrency(request.currency());
        Account account = new Account(request.ownerName().trim(), request.currency(), request.initialBalance());
        return accountRepository.save(account);
    }

    @Transactional(readOnly = true)
    public Account get(Long id) {
        return accountRepository.findById(id).orElseThrow(() -> NotFoundException.account(id));
    }

    @Transactional(readOnly = true)
    public void requireExists(Long id) {
        if (!accountRepository.existsById(id)) {
            throw NotFoundException.account(id);
        }
    }

    /**
     * Loads the account and locks its row until the caller's transaction ends.
     * MANDATORY: a lock outside a transaction would be released immediately, so calling this without one is a bug.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public Account getAndLock(Long id) {
        return accountRepository.findWithLockById(id).orElseThrow(() -> NotFoundException.account(id));
    }

    /**
     * Takes money from a (locked) account. No save() is needed: the account is a managed entity, so JPA
     * writes the new balance to the database when the surrounding transaction commits (dirty checking).
     */
    public void withdraw(Account account, BigDecimal amount) {
        if (account.getBalance().compareTo(amount) < 0) {
            throw new BusinessRuleException("Insufficient balance on account " + account.getId());
        }
        account.setBalance(account.getBalance().subtract(amount));
    }

    /** Adds money to a (locked) account. Saved at commit, like {@link #withdraw}. */
    public void deposit(Account account, BigDecimal amount) {
        account.setBalance(account.getBalance().add(amount));
    }

    /**
     * Accepts only real ISO 4217 currencies. Codes that exist in ISO 4217 but are not money
     * (XXX "no currency", XTS testing, XAU gold, XDR, ...) have no minor unit (-1) and are rejected too.
     */
    private static void requireKnownCurrency(String code) {
        try {
            if (Currency.getInstance(code).getDefaultFractionDigits() >= 0) {
                return;
            }
        } catch (IllegalArgumentException e) {
            // not an ISO 4217 code at all
        }
        throw new InvalidRequestException("Unknown currency code: " + code);
    }
}
