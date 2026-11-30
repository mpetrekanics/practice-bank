package com.example.bank.transfer;

import com.example.bank.account.Account;
import com.example.bank.account.AccountService;
import com.example.bank.error.BusinessRuleException;
import com.example.bank.error.InvalidRequestException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class TransferService {

    private final AccountService accountService;
    private final TransferRepository transferRepository;

    public TransferService(AccountService accountService, TransferRepository transferRepository) {
        this.accountService = accountService;
        this.transferRepository = transferRepository;
    }

    /**
     * Moves money between two accounts. Runs in one transaction, so both balances change
     * together or (on any exception) neither changes.
     */
    @Transactional
    public Transfer transfer(TransferRequest request) {
        Long sourceId = request.sourceAccountId();
        Long targetId = request.targetAccountId();
        if (sourceId.equals(targetId)) {
            throw new InvalidRequestException("Source and target account must be different");
        }
        BigDecimal amount = request.amount().setScale(2, RoundingMode.UNNECESSARY);

        // Lock both rows BEFORE checking the rules: the balance check is only reliable while no other
        // transfer can change the balance. Lock in a fixed (ascending id) order so that two opposite
        // transfers (A->B and B->A) cannot deadlock.
        Account first = accountService.getAndLock(Math.min(sourceId, targetId));
        Account second = accountService.getAndLock(Math.max(sourceId, targetId));
        Account source = first.getId().equals(sourceId) ? first : second;
        Account target = source == first ? second : first;

        if (!source.getCurrency().equals(target.getCurrency())) {
            throw new BusinessRuleException("Currency mismatch: account %d is %s, account %d is %s"
                    .formatted(sourceId, source.getCurrency(), targetId, target.getCurrency()));
        }
        accountService.withdraw(source, amount); // throws if the balance is insufficient
        accountService.deposit(target, amount);
        // The two accounts are saved automatically at commit (JPA dirty checking); only the new Transfer needs save().
        return transferRepository.save(new Transfer(sourceId, targetId, amount, source.getCurrency()));
    }

    @Transactional(readOnly = true)
    public List<Transfer> listForAccount(Long accountId) {
        accountService.requireExists(accountId);
        return transferRepository.findBySourceAccountIdOrTargetAccountIdOrderByCreatedAtDescIdDesc(accountId, accountId);
    }
}
