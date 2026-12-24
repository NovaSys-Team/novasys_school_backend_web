package com.novasys.school.payment.service;

import com.novasys.school.driver.entity.DriverPricing;
import com.novasys.school.driver.repository.DriverPricingRepository;
import com.novasys.school.entity.Driver;
import com.novasys.school.payment.dto.DriverBankAccountResponse;
import com.novasys.school.payment.dto.DriverPricingResponse;
import com.novasys.school.payment.dto.UpdateBankAccountRequest;
import com.novasys.school.payment.dto.UpdatePricingRequest;
import com.novasys.school.payment.entity.DriverBankAccount;
import com.novasys.school.payment.exception.PaymentException;
import com.novasys.school.payment.repository.DriverBankAccountRepository;
import com.novasys.school.payment.repository.PaymentDriverRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.RoundingMode;

/**
 * A driver's own payout settings: where they are paid, and what they charge.
 *
 * <p>Every method takes the caller's USER id from the verified token, so a
 * driver can only ever read or change their own settings.
 */
@Service
public class DriverAccountService {

    static final String DRIVER_NOT_FOUND = "Driver profile not found.";
    static final String NO_BANK_ACCOUNT = "No bank account saved yet.";
    static final String NO_PRICING = "No price per kilometre saved yet.";

    /** How many digits of the account number are kept. Never more than this. */
    private static final int STORED_DIGITS = 4;

    private final DriverBankAccountRepository driverBankAccountRepository;
    private final DriverPricingRepository driverPricingRepository;
    private final PaymentDriverRepository paymentDriverRepository;

    public DriverAccountService(DriverBankAccountRepository driverBankAccountRepository,
                                DriverPricingRepository driverPricingRepository,
                                PaymentDriverRepository paymentDriverRepository) {
        this.driverBankAccountRepository = driverBankAccountRepository;
        this.driverPricingRepository = driverPricingRepository;
        this.paymentDriverRepository = paymentDriverRepository;
    }

    /** The driver's saved payout account. */
    @Transactional(readOnly = true)
    public DriverBankAccountResponse getBankAccount(Long userId) {
        Driver driver = requireDriver(userId);

        return driverBankAccountRepository.findByDriverIdAndIsActiveTrue(driver.getId())
                .map(DriverBankAccountResponse::from)
                .orElseThrow(() -> new PaymentException(NO_BANK_ACCOUNT, HttpStatus.NOT_FOUND));
    }

    /**
     * Saves where this driver is paid.
     *
     * <p>Only the last four digits of the account number are kept. The number the
     * driver typed is used to take those four characters and is then discarded —
     * it is never written to the database and never written to a log.
     */
    @Transactional
    public DriverBankAccountResponse updateBankAccount(Long userId, UpdateBankAccountRequest request) {
        Driver driver = requireDriver(userId);

        String lastFour = lastFourOf(request.accountNumber());

        DriverBankAccount account = driverBankAccountRepository
                .findByDriverIdAndIsActiveTrue(driver.getId())
                .orElseGet(() -> DriverBankAccount.builder()
                        .driver(driver)
                        .isActive(true)
                        .build());

        account.setBankName(request.bankName());
        account.setAccountHolder(request.accountHolder());
        account.setAccountLastFour(lastFour);
        account.setBranch(request.branch());

        return DriverBankAccountResponse.from(driverBankAccountRepository.save(account));
    }

    /** What this driver currently charges per kilometre. */
    @Transactional(readOnly = true)
    public DriverPricingResponse getPricing(Long userId) {
        Driver driver = requireDriver(userId);

        return driverPricingRepository.findByDriverId(driver.getId())
                .map(DriverPricingResponse::from)
                .orElseThrow(() -> new PaymentException(NO_PRICING, HttpStatus.NOT_FOUND));
    }

    /**
     * Sets a new price per kilometre.
     *
     * <p>The driver's single {@code driver_pricing} row is overwritten in place,
     * because that table is owned by Samani's driver module and holds one row per
     * driver with no history. Past invoices stay correct regardless: an invoice
     * line copies {@code rate_per_km} when it is created, so a later price change
     * cannot rewrite an old invoice.
     *
     * <p>The column is an {@code Integer}, so the incoming decimal is rounded to
     * whole rupees (HALF_UP) before it is stored.
     */
    @Transactional
    public DriverPricingResponse updatePricing(Long userId, UpdatePricingRequest request) {
        Driver driver = requireDriver(userId);

        DriverPricing pricing = driverPricingRepository.findByDriverId(driver.getId())
                .orElseGet(() -> DriverPricing.builder().driver(driver).build());

        pricing.setPricePerKm(request.pricePerKm()
                .setScale(0, RoundingMode.HALF_UP)
                .intValue());

        return DriverPricingResponse.from(driverPricingRepository.save(pricing));
    }

    /**
     * Maps the caller's USER id to their DRIVER profile. The JWT carries a user
     * id, not a driver id, so this step is needed on every driver endpoint.
     */
    private Driver requireDriver(Long userId) {
        return paymentDriverRepository.findByUserId(userId)
                .orElseThrow(() -> new PaymentException(DRIVER_NOT_FOUND, HttpStatus.NOT_FOUND));
    }

    /** Keeps only the last four characters of the number the driver typed. */
    private static String lastFourOf(String accountNumber) {
        return accountNumber.length() <= STORED_DIGITS
                ? accountNumber
                : accountNumber.substring(accountNumber.length() - STORED_DIGITS);
    }
}
