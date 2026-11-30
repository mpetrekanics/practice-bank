package com.example.bank.transfer;

import static org.assertj.core.api.Assertions.assertThat;

import com.example.bank.account.Account;
import com.example.bank.account.AccountRepository;
import com.example.bank.error.BusinessRuleException;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

@SpringBootTest
class TransferConcurrencyTest {

    @Autowired
    private TransferService transferService;

    @Autowired
    private AccountRepository accountRepository;

    @Test
    void parallelTransfersNeverOverdrawOrLoseMoney() throws Exception {
        Account source = accountRepository.save(new Account("Source", "EUR", new BigDecimal("100.00")));
        Account target = accountRepository.save(new Account("Target", "EUR", new BigDecimal("0.00")));
        int attempts = 50; // 50 x 10.00 requested, but only 100.00 available

        List<Callable<Boolean>> tasks = new ArrayList<>();
        for (int i = 0; i < attempts; i++) {
            tasks.add(() -> {
                try {
                    transferService.transfer(
                            new TransferRequest(source.getId(), target.getId(), new BigDecimal("10.00")));
                    return true;
                } catch (BusinessRuleException insufficientBalance) {
                    return false;
                }
            });
        }

        ExecutorService executor = Executors.newFixedThreadPool(16);
        int succeeded = 0;
        try {
            for (Future<Boolean> result : executor.invokeAll(tasks)) {
                if (result.get()) {
                    succeeded++;
                }
            }
        } finally {
            executor.shutdown();
        }

        BigDecimal sourceBalance = accountRepository.findById(source.getId()).orElseThrow().getBalance();
        BigDecimal targetBalance = accountRepository.findById(target.getId()).orElseThrow().getBalance();
        assertThat(succeeded).isEqualTo(10);
        assertThat(sourceBalance).isEqualByComparingTo("0.00");
        assertThat(targetBalance).isEqualByComparingTo("100.00");
        assertThat(transferService.listForAccount(source.getId())).hasSize(10);
    }

    @Test
    void opposingParallelTransfersDoNotDeadlock() throws Exception {
        Account a = accountRepository.save(new Account("A", "EUR", new BigDecimal("1000.00")));
        Account b = accountRepository.save(new Account("B", "EUR", new BigDecimal("1000.00")));

        List<Callable<Object>> tasks = new ArrayList<>();
        for (int i = 0; i < 40; i++) {
            boolean aToB = i % 2 == 0;
            Long from = aToB ? a.getId() : b.getId();
            Long to = aToB ? b.getId() : a.getId();
            tasks.add(() -> transferService.transfer(new TransferRequest(from, to, new BigDecimal("1.00"))));
        }

        ExecutorService executor = Executors.newFixedThreadPool(16);
        try {
            for (Future<Object> result : executor.invokeAll(tasks)) {
                result.get(); // rethrows if any transfer failed (e.g. lock timeout)
            }
        } finally {
            executor.shutdown();
        }

        BigDecimal total = accountRepository.findById(a.getId()).orElseThrow().getBalance()
                .add(accountRepository.findById(b.getId()).orElseThrow().getBalance());
        assertThat(total).isEqualByComparingTo("2000.00");
    }
}
