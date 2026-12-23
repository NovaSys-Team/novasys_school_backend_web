package com.novasys.school.payment.dto;

import com.novasys.school.payment.entity.DriverBankAccount;

/**
 * A driver's payout account as the driver app shows it.
 *
 * <p>Only the masked form ever leaves the server. The full account number is
 * never stored, so it cannot be returned even by mistake.
 */
public record DriverBankAccountResponse(
        String bankName,
        String accountHolder,
        String maskedAccount,
        String branch
) {

    public static DriverBankAccountResponse from(DriverBankAccount account) {
        return new DriverBankAccountResponse(
                account.getBankName(),
                account.getAccountHolder(),
                mask(account),
                account.getBranch());
    }

    /**
     * The only form of an account number allowed to leave the server. Kept here
     * so every response that shows an account masks it the same way.
     */
    public static String mask(DriverBankAccount account) {
        return account.getBankName() + " ••" + account.getAccountLastFour();
    }
}
