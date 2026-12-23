package com.novasys.school.payment.service;

import com.novasys.school.entity.Driver;
import com.novasys.school.entity.User;
import com.novasys.school.entity.enums.Role;
import com.novasys.school.payment.dto.DriverBankAccountResponse;
import com.novasys.school.payment.dto.DriverPricingResponse;
import com.novasys.school.payment.dto.UpdateBankAccountRequest;
import com.novasys.school.payment.dto.UpdatePricingRequest;
import com.novasys.school.payment.entity.DriverBankAccount;
import com.novasys.school.payment.entity.DriverPricing;
import com.novasys.school.payment.exception.PaymentException;
import com.novasys.school.payment.repository.DriverBankAccountRepository;
import com.novasys.school.payment.repository.DriverPricingRepository;
import com.novasys.school.payment.repository.PaymentDriverRepository;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.HttpStatus;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class DriverAccountServiceTests {

    private static final Long USER_ID = 6L;
    private static final Long DRIVER_ID = 22L;

    /** The number a driver types in. Only its last four digits may ever be stored. */
    private static final String FULL_ACCOUNT_NUMBER = "1234567890123456";
    private static final String LAST_FOUR = "3456";

    private final DriverBankAccountRepository driverBankAccountRepository =
            mock(DriverBankAccountRepository.class);
    private final DriverPricingRepository driverPricingRepository = mock(DriverPricingRepository.class);
    private final PaymentDriverRepository paymentDriverRepository = mock(PaymentDriverRepository.class);

    private final DriverAccountService service = new DriverAccountService(
            driverBankAccountRepository, driverPricingRepository, paymentDriverRepository);

    // ---------- (a) only the last four digits are stored ----------

    @Test
    void savingBankDetailsKeepsOnlyTheLastFourDigitsOfTheAccountNumber() {
        givenDriverExists();
        when(driverBankAccountRepository.findByDriverIdAndIsActiveTrue(DRIVER_ID))
                .thenReturn(Optional.empty());
        givenBankSaveReturnsWhateverItIsGiven();

        DriverBankAccountResponse response = service.updateBankAccount(USER_ID, request());

        DriverBankAccount saved = captureSavedAccount();

        // Only four digits were kept.
        assertThat(saved.getAccountLastFour()).isEqualTo(LAST_FOUR);
        assertThat(saved.getAccountLastFour()).hasSize(4);

        // The full number appears in NONE of the stored fields.
        assertThat(List.of(
                saved.getBankName(),
                saved.getAccountHolder(),
                saved.getAccountLastFour(),
                saved.getBranch()))
                .noneSatisfy(value -> assertThat(value).contains(FULL_ACCOUNT_NUMBER));

        // Nor anywhere in what is sent back to the app.
        assertThat(response.maskedAccount()).isEqualTo("Bank of Ceylon ••3456");
        assertThat(List.of(
                response.bankName(),
                response.accountHolder(),
                response.maskedAccount(),
                response.branch()))
                .noneSatisfy(value -> assertThat(value).contains(FULL_ACCOUNT_NUMBER));
    }

    // ---------- (b) updating twice replaces the row ----------

    @Test
    void savingBankDetailsTwiceUpdatesTheSameRowRatherThanAddingAnother() {
        givenDriverExists();
        DriverBankAccount existing = DriverBankAccount.builder()
                .id(5L)
                .driver(driver())
                .bankName("Old Bank")
                .accountHolder("Old Holder")
                .accountLastFour("9999")
                .branch("Old Branch")
                .isActive(true)
                .build();

        when(driverBankAccountRepository.findByDriverIdAndIsActiveTrue(DRIVER_ID))
                .thenReturn(Optional.of(existing));
        givenBankSaveReturnsWhateverItIsGiven();

        service.updateBankAccount(USER_ID, request());

        DriverBankAccount saved = captureSavedAccount();

        // The SAME row, keeping its id - not a new one.
        assertThat(saved).isSameAs(existing);
        assertThat(saved.getId()).isEqualTo(5L);
        assertThat(saved.getBankName()).isEqualTo("Bank of Ceylon");
        assertThat(saved.getAccountLastFour()).isEqualTo(LAST_FOUR);
        verify(driverBankAccountRepository, times(1)).save(any(DriverBankAccount.class));
    }

    // ---------- (c) changing the price keeps the old row as history ----------

    @Test
    void changingThePriceDeactivatesTheOldRowAndCreatesANewActiveOne() {
        givenDriverExists();
        DriverPricing old = DriverPricing.builder()
                .id(1L)
                .driver(driver())
                .pricePerKm(new BigDecimal("1200.00"))
                .effectiveFrom(LocalDate.of(2026, 1, 1))
                .isActive(true)
                .build();

        when(driverPricingRepository.findByDriverIdAndIsActiveTrue(DRIVER_ID))
                .thenReturn(Optional.of(old));
        when(driverPricingRepository.save(any(DriverPricing.class)))
                .thenAnswer(call -> call.getArgument(0));

        DriverPricingResponse response =
                service.updatePricing(USER_ID, new UpdatePricingRequest(new BigDecimal("1500.00")));

        ArgumentCaptor<DriverPricing> captor = ArgumentCaptor.forClass(DriverPricing.class);
        verify(driverPricingRepository, times(2)).save(captor.capture());
        List<DriverPricing> saved = captor.getAllValues();

        // The old row is kept, just switched off, so past invoices can still be explained.
        assertThat(saved.getFirst()).isSameAs(old);
        assertThat(saved.getFirst().isActive()).isFalse();
        assertThat(saved.getFirst().getPricePerKm()).isEqualByComparingTo("1200.00");

        // The new row is active and dated today.
        DriverPricing replacement = saved.getLast();
        assertThat(replacement).isNotSameAs(old);
        assertThat(replacement.isActive()).isTrue();
        assertThat(replacement.getPricePerKm()).isEqualByComparingTo("1500.00");
        assertThat(replacement.getEffectiveFrom()).isEqualTo(LocalDate.now());

        assertThat(response.pricePerKm()).isEqualByComparingTo("1500.00");
    }

    @Test
    void aDriverSettingAPriceForTheFirstTimeNeedsNoOldRow() {
        givenDriverExists();
        when(driverPricingRepository.findByDriverIdAndIsActiveTrue(DRIVER_ID)).thenReturn(Optional.empty());
        when(driverPricingRepository.save(any(DriverPricing.class)))
                .thenAnswer(call -> call.getArgument(0));

        service.updatePricing(USER_ID, new UpdatePricingRequest(new BigDecimal("1500.00")));

        verify(driverPricingRepository, times(1)).save(any(DriverPricing.class));
    }

    // ---------- (d) the caller is not a driver ----------

    @Test
    void aUserWithNoDriverProfileIsRefused() {
        when(paymentDriverRepository.findByUserId(USER_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.getBankAccount(USER_ID))
                .isInstanceOf(PaymentException.class)
                .hasMessage("Driver profile not found.")
                .extracting(ex -> ((PaymentException) ex).getStatus())
                .isEqualTo(HttpStatus.NOT_FOUND);

        assertThatThrownBy(() -> service.updateBankAccount(USER_ID, request()))
                .isInstanceOf(PaymentException.class)
                .hasMessage("Driver profile not found.");

        assertThatThrownBy(() -> service.getPricing(USER_ID))
                .isInstanceOf(PaymentException.class)
                .hasMessage("Driver profile not found.");

        assertThatThrownBy(() -> service.updatePricing(USER_ID, new UpdatePricingRequest(new BigDecimal("1500.00"))))
                .isInstanceOf(PaymentException.class)
                .hasMessage("Driver profile not found.");

        verify(driverBankAccountRepository, never()).save(any(DriverBankAccount.class));
        verify(driverPricingRepository, never()).save(any(DriverPricing.class));
    }

    // ---------- nothing saved yet ----------

    @Test
    void aDriverWithNoBankAccountOrPriceGetsAClearMessage() {
        givenDriverExists();
        when(driverBankAccountRepository.findByDriverIdAndIsActiveTrue(DRIVER_ID)).thenReturn(Optional.empty());
        when(driverPricingRepository.findByDriverIdAndIsActiveTrue(DRIVER_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.getBankAccount(USER_ID))
                .isInstanceOf(PaymentException.class)
                .hasMessage("No bank account saved yet.")
                .extracting(ex -> ((PaymentException) ex).getStatus())
                .isEqualTo(HttpStatus.NOT_FOUND);

        assertThatThrownBy(() -> service.getPricing(USER_ID))
                .isInstanceOf(PaymentException.class)
                .hasMessage("No price per kilometre saved yet.")
                .extracting(ex -> ((PaymentException) ex).getStatus())
                .isEqualTo(HttpStatus.NOT_FOUND);
    }

    // ---------- fixtures ----------

    private DriverBankAccount captureSavedAccount() {
        ArgumentCaptor<DriverBankAccount> captor = ArgumentCaptor.forClass(DriverBankAccount.class);
        verify(driverBankAccountRepository).save(captor.capture());
        return captor.getValue();
    }

    private void givenDriverExists() {
        when(paymentDriverRepository.findByUserId(USER_ID)).thenReturn(Optional.of(driver()));
    }

    private void givenBankSaveReturnsWhateverItIsGiven() {
        when(driverBankAccountRepository.save(any(DriverBankAccount.class)))
                .thenAnswer(call -> call.getArgument(0));
    }

    private static UpdateBankAccountRequest request() {
        return new UpdateBankAccountRequest(
                "Bank of Ceylon", "Ruwan Jayasinghe", FULL_ACCOUNT_NUMBER, "Colombo Fort");
    }

    private static Driver driver() {
        return Driver.builder()
                .id(DRIVER_ID)
                .user(User.builder().id(USER_ID).email("test.driver@example.com").role(Role.DRIVER).build())
                .licenseNumber("TEST-LICENCE-1")
                .build();
    }
}
