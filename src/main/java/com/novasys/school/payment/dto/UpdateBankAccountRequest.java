package com.novasys.school.payment.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Body of PUT /api/driver/payments/bank-account.
 *
 * <p>The account number is accepted here so the driver can type it in, but only
 * its last four digits are kept. The full number is never stored or logged.
 */
public record UpdateBankAccountRequest(

        @NotBlank(message = "Bank name is required")
        @Size(min = 2, message = "Bank name is too short")
        String bankName,

        @NotBlank(message = "Account holder is required")
        @Size(min = 2, message = "Account holder is too short")
        String accountHolder,

        @NotBlank(message = "Account number is required")
        @Pattern(regexp = "^\\d{8,16}$", message = "Enter 8-16 digits.")
        String accountNumber,

        @NotBlank(message = "Branch is required")
        @Size(min = 2, message = "Branch is too short")
        String branch
) {
}
