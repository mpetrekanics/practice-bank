package com.example.bank.transfer;

import java.math.BigDecimal;
import java.time.Instant;

public record TransferResponse(
        Long id, Long sourceAccountId, Long targetAccountId, BigDecimal amount, String currency, Instant createdAt) {

    public static TransferResponse from(Transfer transfer) {
        return new TransferResponse(
                transfer.getId(),
                transfer.getSourceAccountId(),
                transfer.getTargetAccountId(),
                transfer.getAmount(),
                transfer.getCurrency(),
                transfer.getCreatedAt());
    }
}
