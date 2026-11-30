package com.example.bank.transfer;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TransferRepository extends JpaRepository<Transfer, Long> {

    /**
     * Derived query: transfers where the account is the source OR the target, newest first.
     * Id breaks ties between transfers created in the same instant.
     * Pass the same account id for both parameters.
     */
    List<Transfer> findBySourceAccountIdOrTargetAccountIdOrderByCreatedAtDescIdDesc(
            Long sourceAccountId, Long targetAccountId);
}
