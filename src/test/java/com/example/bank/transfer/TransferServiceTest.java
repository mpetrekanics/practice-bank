package com.example.bank.transfer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.example.bank.account.Account;
import com.example.bank.account.AccountRepository;
import com.example.bank.account.AccountService;
import com.example.bank.error.BusinessRuleException;
import com.example.bank.error.InvalidRequestException;
import com.example.bank.error.NotFoundException;
import java.math.BigDecimal;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class TransferServiceTest {

    @Mock
    private AccountRepository accountRepository;

    @Mock
    private TransferRepository transferRepository;

    private TransferService transferService;

    @BeforeEach
    void setUp() {
        // Real AccountService (it holds the withdraw/deposit rules), only the repositories are mocked.
        transferService = new TransferService(new AccountService(accountRepository), transferRepository);
    }

    @Test
    void transferMovesMoneyAndRecordsTransfer() {
        Account source = account(1L, "EUR", "1000.00");
        Account target = account(2L, "EUR", "50.00");
        when(transferRepository.save(any(Transfer.class))).thenAnswer(invocation -> invocation.getArgument(0));

        Transfer transfer = transferService.transfer(request(1L, 2L, "250.50"));

        assertThat(source.getBalance()).isEqualByComparingTo("749.50");
        assertThat(target.getBalance()).isEqualByComparingTo("300.50");
        assertThat(transfer.getSourceAccountId()).isEqualTo(1L);
        assertThat(transfer.getTargetAccountId()).isEqualTo(2L);
        assertThat(transfer.getAmount()).isEqualByComparingTo("250.50");
        assertThat(transfer.getCurrency()).isEqualTo("EUR");
    }

    @Test
    void transferOfWholeBalanceIsAllowed() {
        Account source = account(1L, "EUR", "100.00");
        Account target = account(2L, "EUR", "0.00");
        when(transferRepository.save(any(Transfer.class))).thenAnswer(invocation -> invocation.getArgument(0));

        transferService.transfer(request(1L, 2L, "100.00"));

        assertThat(source.getBalance()).isEqualByComparingTo("0.00");
        assertThat(target.getBalance()).isEqualByComparingTo("100.00");
    }

    @Test
    void transferFailsWhenBalanceIsInsufficient() {
        Account source = account(1L, "EUR", "100.00");
        Account target = account(2L, "EUR", "0.00");

        assertThatThrownBy(() -> transferService.transfer(request(1L, 2L, "100.01")))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessage("Insufficient balance on account 1");

        assertThat(source.getBalance()).isEqualByComparingTo("100.00");
        assertThat(target.getBalance()).isEqualByComparingTo("0.00");
        verify(transferRepository, never()).save(any());
    }

    @Test
    void transferFailsWhenCurrenciesDiffer() {
        Account source = account(1L, "EUR", "100.00");
        Account target = account(2L, "HUF", "0.00");

        assertThatThrownBy(() -> transferService.transfer(request(1L, 2L, "10.00")))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("Currency mismatch");

        assertThat(source.getBalance()).isEqualByComparingTo("100.00");
        assertThat(target.getBalance()).isEqualByComparingTo("0.00");
        verify(transferRepository, never()).save(any());
    }

    @Test
    void transferFailsWhenSourceAndTargetAreTheSame() {
        assertThatThrownBy(() -> transferService.transfer(request(1L, 1L, "10.00")))
                .isInstanceOf(InvalidRequestException.class);

        verify(transferRepository, never()).save(any());
    }

    @Test
    void transferFailsWhenAccountDoesNotExist() {
        account(1L, "EUR", "100.00");
        when(accountRepository.findWithLockById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> transferService.transfer(request(1L, 99L, "10.00")))
                .isInstanceOf(NotFoundException.class)
                .hasMessage("Account 99 not found");

        verify(transferRepository, never()).save(any());
    }

    /** Creates an account with a fixed id and makes the mocked repository return it. */
    private Account account(Long id, String currency, String balance) {
        Account account = new Account("Owner " + id, currency, new BigDecimal(balance));
        ReflectionTestUtils.setField(account, "id", id);
        when(accountRepository.findWithLockById(id)).thenReturn(Optional.of(account));
        return account;
    }

    private static TransferRequest request(Long sourceId, Long targetId, String amount) {
        return new TransferRequest(sourceId, targetId, new BigDecimal(amount));
    }
}
