package com.novasys.school.payment.dto;

import com.novasys.school.payment.entity.DriverBankAccount;
import com.novasys.school.payment.entity.DriverSettlement;
import com.novasys.school.payment.entity.enums.SettlementStatus;

import java.math.BigDecimal;
import java.time.LocalDate;

/** One month's payout to the driver, as the driver app shows it. */
public record DriverSettlementResponse(
        String settlementCode,
        LocalDate settlementMonth,
        LocalDate settlementDate,
        BigDecimal grossEarnings,
        BigDecimal feePercent,
        BigDecimal feeAmount,
        BigDecimal netAmount,
        int paidCount,
        int unpaidCount,
        BigDecimal unpaidAmount,
        SettlementStatus status,
        String note,
        /**
         * The account this payout went into, as it stood when the settlement was
         * built. All four are null when the driver had no account on file then.
         */
        String bankName,
        String maskedAccount,
        String accountHolder,
        String branch
) {

    public static DriverSettlementResponse from(DriverSettlement settlement) {
        DriverBankAccount account = settlement.getBankAccount();

        return new DriverSettlementResponse(
                settlement.getSettlementCode(),
                settlement.getSettlementMonth(),
                settlement.getSettlementDate(),
                settlement.getGrossEarnings(),
                settlement.getFeePercent(),
                settlement.getFeeAmount(),
                settlement.getNetAmount(),
                settlement.getPaidCount(),
                settlement.getUnpaidCount(),
                settlement.getUnpaidAmount(),
                settlement.getStatus(),
                settlement.getNote(),
                account == null ? null : account.getBankName(),
                account == null ? null : DriverBankAccountResponse.mask(account),
                account == null ? null : account.getAccountHolder(),
                account == null ? null : account.getBranch());
    }
}
