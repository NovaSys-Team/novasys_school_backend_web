package com.novasys.school.payment.service;

import com.novasys.school.entity.Driver;
import com.novasys.school.entity.User;
import com.novasys.school.entity.enums.Role;
import com.novasys.school.payment.dto.DriverMonthSummaryResponse;
import com.novasys.school.payment.dto.DriverSettlementResponse;
import com.novasys.school.payment.entity.DriverBankAccount;
import com.novasys.school.payment.entity.DriverSettlement;
import com.novasys.school.payment.entity.DriverSettlementLine;
import com.novasys.school.payment.entity.PaymentInvoiceLine;
import com.novasys.school.payment.entity.PaymentReminder;
import com.novasys.school.payment.entity.enums.InvoiceStatus;
import com.novasys.school.payment.entity.enums.SettlementStatus;
import com.novasys.school.payment.exception.PaymentException;
import com.novasys.school.payment.repository.DriverBankAccountRepository;
import com.novasys.school.payment.repository.DriverSettlementLineRepository;
import com.novasys.school.payment.repository.DriverSettlementRepository;
import com.novasys.school.payment.repository.PaymentDriverRepository;
import com.novasys.school.payment.repository.PaymentInvoiceLineRepository;
import com.novasys.school.payment.repository.PaymentReminderRepository;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.Optional;

import static com.novasys.school.payment.service.DriverEarningsServiceTests.line;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class SettlementServiceTests {

    private static final Long USER_ID = 6L;
    private static final Long DRIVER_ID = 22L;
    private static final Long OTHER_DRIVER_ID = 77L;
    private static final YearMonth MONTH = YearMonth.of(2026, 10);
    private static final LocalDate MONTH_START = LocalDate.of(2026, 10, 1);

    private final DriverSettlementRepository driverSettlementRepository =
            mock(DriverSettlementRepository.class);
    private final DriverSettlementLineRepository driverSettlementLineRepository =
            mock(DriverSettlementLineRepository.class);
    private final DriverBankAccountRepository driverBankAccountRepository =
            mock(DriverBankAccountRepository.class);
    private final PaymentInvoiceLineRepository paymentInvoiceLineRepository =
            mock(PaymentInvoiceLineRepository.class);
    private final PaymentReminderRepository paymentReminderRepository =
            mock(PaymentReminderRepository.class);
    private final PaymentDriverRepository paymentDriverRepository = mock(PaymentDriverRepository.class);
    private final DriverEarningsService driverEarningsService = mock(DriverEarningsService.class);

    private final SettlementService service = new SettlementService(
            driverSettlementRepository, driverSettlementLineRepository, driverBankAccountRepository,
            paymentInvoiceLineRepository, paymentReminderRepository, paymentDriverRepository,
            driverEarningsService);

    // ---------- (e) settlement code ----------

    @Test
    void theSettlementCodeIsPoFollowedByTheYearAndTwoDigitMonth() {
        givenDriverExists();
        givenNoSettlementYet();
        givenEarnings("16180.00", "809.00", "15371.00", 2, 1, "6840.00");
        givenNoPaidLines();
        givenSettlementSaveReturnsWhateverItIsGiven();

        DriverSettlement settlement = service.getOrCreateDraft(USER_ID, MONTH);

        assertThat(settlement.getSettlementCode()).isEqualTo("PO-202610");
    }

    @Test
    void aSingleDigitMonthIsPaddedInTheCode() {
        givenDriverExists();
        when(driverSettlementRepository.findByDriverIdAndSettlementMonth(DRIVER_ID, LocalDate.of(2026, 3, 1)))
                .thenReturn(Optional.empty());
        when(driverEarningsService.getMonthSummary(USER_ID, YearMonth.of(2026, 3)))
                .thenReturn(summary("0.00", "0.00", "0.00", 0, 0, "0.00"));
        when(paymentInvoiceLineRepository.findForDriverMonth(DRIVER_ID, LocalDate.of(2026, 3, 1)))
                .thenReturn(List.of());
        givenSettlementSaveReturnsWhateverItIsGiven();

        DriverSettlement settlement = service.getOrCreateDraft(USER_ID, YearMonth.of(2026, 3));

        assertThat(settlement.getSettlementCode()).isEqualTo("PO-202603");
    }

    // ---------- (f) settlement date ----------

    @Test
    void theDriverIsPaidOnTheFifthOfTheFollowingMonth() {
        givenDriverExists();
        givenNoSettlementYet();
        givenEarnings("16180.00", "809.00", "15371.00", 2, 1, "6840.00");
        givenNoPaidLines();
        givenSettlementSaveReturnsWhateverItIsGiven();

        DriverSettlement settlement = service.getOrCreateDraft(USER_ID, MONTH);

        assertThat(settlement.getSettlementMonth()).isEqualTo(LocalDate.of(2026, 10, 1));
        assertThat(settlement.getSettlementDate()).isEqualTo(LocalDate.of(2026, 11, 5));
        assertThat(settlement.getStatus()).isEqualTo(SettlementStatus.DRAFT);
        assertThat(settlement.getFeePercent()).isEqualByComparingTo("5.00");
        assertThat(settlement.getGrossEarnings()).isEqualByComparingTo("16180.00");
        assertThat(settlement.getNetAmount()).isEqualByComparingTo("15371.00");
    }

    @Test
    void aDecemberSettlementIsPaidInJanuaryOfTheNextYear() {
        givenDriverExists();
        when(driverSettlementRepository.findByDriverIdAndSettlementMonth(DRIVER_ID, LocalDate.of(2026, 12, 1)))
                .thenReturn(Optional.empty());
        when(driverEarningsService.getMonthSummary(USER_ID, YearMonth.of(2026, 12)))
                .thenReturn(summary("1000.00", "50.00", "950.00", 1, 0, "0.00"));
        when(paymentInvoiceLineRepository.findForDriverMonth(DRIVER_ID, LocalDate.of(2026, 12, 1)))
                .thenReturn(List.of());
        givenSettlementSaveReturnsWhateverItIsGiven();

        DriverSettlement settlement = service.getOrCreateDraft(USER_ID, YearMonth.of(2026, 12));

        assertThat(settlement.getSettlementDate()).isEqualTo(LocalDate.of(2027, 1, 5));
    }

    // ---------- (g) never recalculated ----------

    @Test
    void anExistingSettlementIsReturnedUnchangedAndNotSavedAgain() {
        givenDriverExists();
        DriverSettlement alreadyThere = DriverSettlement.builder()
                .id(9L)
                .settlementCode("PO-202610")
                .settlementMonth(MONTH_START)
                .settlementDate(LocalDate.of(2026, 11, 5))
                .grossEarnings(new BigDecimal("102000.00"))
                .feePercent(new BigDecimal("5.00"))
                .feeAmount(new BigDecimal("5100.00"))
                .netAmount(new BigDecimal("96900.00"))
                .paidCount(12)
                .unpaidCount(0)
                .unpaidAmount(BigDecimal.ZERO)
                .status(SettlementStatus.SCHEDULED)
                .build();

        when(driverSettlementRepository.findByDriverIdAndSettlementMonth(DRIVER_ID, MONTH_START))
                .thenReturn(Optional.of(alreadyThere));

        DriverSettlement first = service.getOrCreateDraft(USER_ID, MONTH);
        DriverSettlement second = service.getOrCreateDraft(USER_ID, MONTH);

        assertThat(first).isSameAs(alreadyThere);
        assertThat(second).isSameAs(alreadyThere);

        // An approved settlement must never be recalculated or written again.
        assertThat(first.getStatus()).isEqualTo(SettlementStatus.SCHEDULED);
        verify(driverSettlementRepository, never()).save(any(DriverSettlement.class));
        verify(driverSettlementLineRepository, never()).save(any(DriverSettlementLine.class));
    }

    @Test
    void aDraftIsRefreshedWhenItIsReadAgainAfterALatePayment() {
        givenDriverExists();

        // The preview written earlier in the month: only one parent had paid.
        DriverSettlement draft = DriverSettlement.builder()
                .id(9L)
                .settlementCode("PO-202610")
                .driver(DriverEarningsServiceTests.driver())
                .settlementMonth(MONTH_START)
                .settlementDate(LocalDate.of(2026, 11, 5))
                .grossEarnings(new BigDecimal("8500.00"))
                .feePercent(new BigDecimal("5.00"))
                .feeAmount(new BigDecimal("425.00"))
                .netAmount(new BigDecimal("8075.00"))
                .paidCount(1)
                .unpaidCount(1)
                .unpaidAmount(new BigDecimal("7680.00"))
                .status(SettlementStatus.DRAFT)
                .build();

        when(driverSettlementRepository.findByDriverIdAndSettlementMonth(DRIVER_ID, MONTH_START))
                .thenReturn(Optional.of(draft));

        // Since then the second parent paid too, so earnings have gone up.
        givenEarnings("16180.00", "809.00", "15371.00", 2, 0, "0.00");
        when(paymentInvoiceLineRepository.findForDriverMonth(DRIVER_ID, MONTH_START)).thenReturn(List.of(
                line(1L, "Sanuli", "Amal Perera", "8500.00", InvoiceStatus.PAID),
                line(2L, "Kavin", "Amal Perera", "7680.00", InvoiceStatus.PAID)));
        givenSettlementSaveReturnsWhateverItIsGiven();
        when(driverSettlementLineRepository.save(any(DriverSettlementLine.class)))
                .thenAnswer(call -> call.getArgument(0));

        DriverSettlement refreshed = service.getOrCreateDraft(USER_ID, MONTH);

        // The SAME row, brought up to date - not a second settlement.
        assertThat(refreshed).isSameAs(draft);
        assertThat(refreshed.getId()).isEqualTo(9L);
        assertThat(refreshed.getGrossEarnings()).isEqualByComparingTo("16180.00");
        assertThat(refreshed.getFeeAmount()).isEqualByComparingTo("809.00");
        assertThat(refreshed.getNetAmount()).isEqualByComparingTo("15371.00");
        assertThat(refreshed.getPaidCount()).isEqualTo(2);
        assertThat(refreshed.getUnpaidCount()).isZero();
        assertThat(refreshed.getUnpaidAmount()).isEqualByComparingTo("0.00");
        assertThat(refreshed.getStatus()).isEqualTo(SettlementStatus.DRAFT);

        // Its old lines were cleared and rewritten from the paid lines as they stand now.
        verify(driverSettlementLineRepository).deleteBySettlementId(9L);
        verify(driverSettlementLineRepository, times(2)).save(any(DriverSettlementLine.class));
        verify(driverSettlementRepository).save(draft);
    }

    @Test
    void everyApprovedStatusIsLeftAloneNotJustScheduled() {
        for (SettlementStatus frozen : List.of(SettlementStatus.SCHEDULED, SettlementStatus.PROCESSING,
                                               SettlementStatus.PAID, SettlementStatus.FAILED)) {
            DriverSettlementRepository settlements = mock(DriverSettlementRepository.class);
            DriverSettlementLineRepository settlementLines = mock(DriverSettlementLineRepository.class);
            DriverEarningsService earnings = mock(DriverEarningsService.class);
            PaymentDriverRepository drivers = mock(PaymentDriverRepository.class);

            when(drivers.findByUserId(USER_ID)).thenReturn(Optional.of(DriverEarningsServiceTests.driver()));

            DriverSettlement approved = DriverSettlement.builder()
                    .id(9L)
                    .settlementCode("PO-202610")
                    .settlementMonth(MONTH_START)
                    .settlementDate(LocalDate.of(2026, 11, 5))
                    .grossEarnings(new BigDecimal("102000.00"))
                    .feePercent(new BigDecimal("5.00"))
                    .feeAmount(new BigDecimal("5100.00"))
                    .netAmount(new BigDecimal("96900.00"))
                    .paidCount(12)
                    .unpaidCount(0)
                    .unpaidAmount(BigDecimal.ZERO)
                    .status(frozen)
                    .build();

            when(settlements.findByDriverIdAndSettlementMonth(DRIVER_ID, MONTH_START))
                    .thenReturn(Optional.of(approved));

            SettlementService isolated = new SettlementService(settlements, settlementLines,
                    driverBankAccountRepository, paymentInvoiceLineRepository, paymentReminderRepository,
                    drivers, earnings);

            DriverSettlement result = isolated.getOrCreateDraft(USER_ID, MONTH);

            assertThat(result).isSameAs(approved);
            assertThat(result.getGrossEarnings()).isEqualByComparingTo("102000.00");
            verify(settlements, never()).save(any(DriverSettlement.class));
            verify(settlementLines, never()).deleteBySettlementId(any());
            verify(earnings, never()).getMonthSummary(any(), any());
        }
    }

    @Test
    void onePaidLineBecomesOneSettlementLine() {
        givenDriverExists();
        givenNoSettlementYet();
        givenEarnings("16180.00", "809.00", "15371.00", 2, 1, "6840.00");
        when(paymentInvoiceLineRepository.findForDriverMonth(DRIVER_ID, MONTH_START)).thenReturn(List.of(
                line(1L, "Sanuli", "Amal Perera", "8500.00", InvoiceStatus.PAID),
                line(2L, "Kavin", "Amal Perera", "7680.00", InvoiceStatus.PAID),
                line(3L, "Nethmi", "Sunil Silva", "6840.00", InvoiceStatus.PENDING)));
        givenSettlementSaveReturnsWhateverItIsGiven();
        when(driverSettlementLineRepository.save(any(DriverSettlementLine.class)))
                .thenAnswer(call -> call.getArgument(0));

        service.getOrCreateDraft(USER_ID, MONTH);

        // Two paid lines, so two settlement lines. The unpaid one is left out.
        verify(driverSettlementLineRepository, times(2)).save(any(DriverSettlementLine.class));
    }

    // ---------- the account a payout goes into ----------

    @Test
    void aNewSettlementRecordsTheAccountThatWasActiveWhenItWasBuilt() {
        givenDriverExists();
        givenNoSettlementYet();
        givenEarnings("16180.00", "809.00", "15371.00", 2, 1, "6840.00");
        givenNoPaidLines();
        givenSettlementSaveReturnsWhateverItIsGiven();

        DriverBankAccount account = account("Bank of Ceylon", "4417");
        when(driverBankAccountRepository.findByDriverIdAndIsActiveTrue(DRIVER_ID))
                .thenReturn(Optional.of(account));

        DriverSettlement settlement = service.getOrCreateDraft(USER_ID, MONTH);

        assertThat(settlement.getBankAccount()).isSameAs(account);

        DriverSettlementResponse response = DriverSettlementResponse.from(settlement);
        assertThat(response.bankName()).isEqualTo("Bank of Ceylon");
        assertThat(response.maskedAccount()).isEqualTo("Bank of Ceylon ••4417");
        assertThat(response.accountHolder()).isEqualTo("Ruwan Jayasinghe");
        assertThat(response.branch()).isEqualTo("Nugegoda");
    }

    @Test
    void aSettlementHasNoAccountWhenTheDriverHasNotAddedOne() {
        givenDriverExists();
        givenNoSettlementYet();
        givenEarnings("16180.00", "809.00", "15371.00", 2, 1, "6840.00");
        givenNoPaidLines();
        givenSettlementSaveReturnsWhateverItIsGiven();

        when(driverBankAccountRepository.findByDriverIdAndIsActiveTrue(DRIVER_ID))
                .thenReturn(Optional.empty());

        DriverSettlement settlement = service.getOrCreateDraft(USER_ID, MONTH);

        assertThat(settlement.getBankAccount()).isNull();

        DriverSettlementResponse response = DriverSettlementResponse.from(settlement);
        assertThat(response.bankName()).isNull();
        assertThat(response.maskedAccount()).isNull();
        assertThat(response.accountHolder()).isNull();
        assertThat(response.branch()).isNull();
    }

    @Test
    void changingTheBankAccountDoesNotRewriteAPaidSettlement() {
        givenDriverExists();

        DriverBankAccount paidInto = account("Bank of Ceylon", "4417");
        DriverSettlement paid = DriverSettlement.builder()
                .id(9L)
                .settlementCode("PO-202610")
                .settlementMonth(MONTH_START)
                .settlementDate(LocalDate.of(2026, 11, 5))
                .grossEarnings(new BigDecimal("102000.00"))
                .feePercent(new BigDecimal("5.00"))
                .feeAmount(new BigDecimal("5100.00"))
                .netAmount(new BigDecimal("96900.00"))
                .paidCount(12)
                .unpaidCount(0)
                .unpaidAmount(BigDecimal.ZERO)
                .status(SettlementStatus.PAID)
                .bankAccount(paidInto)
                .build();

        when(driverSettlementRepository.findByDriverIdAndSettlementMonth(DRIVER_ID, MONTH_START))
                .thenReturn(Optional.of(paid));

        // The driver has since moved to a different bank.
        when(driverBankAccountRepository.findByDriverIdAndIsActiveTrue(DRIVER_ID))
                .thenReturn(Optional.of(account("Sampath Bank", "7890")));

        DriverSettlement afterTheChange = service.getOrCreateDraft(USER_ID, MONTH);

        // The money went to the old account, so that is what this payout keeps.
        assertThat(afterTheChange.getBankAccount()).isSameAs(paidInto);

        DriverSettlementResponse response = DriverSettlementResponse.from(afterTheChange);
        assertThat(response.bankName()).isEqualTo("Bank of Ceylon");
        assertThat(response.maskedAccount()).isEqualTo("Bank of Ceylon ••4417");
        assertThat(response.accountHolder()).isEqualTo("Ruwan Jayasinghe");
        assertThat(response.branch()).isEqualTo("Nugegoda");
        verify(driverSettlementRepository, never()).save(any(DriverSettlement.class));
    }

    @Test
    void aDraftFollowsTheDriversCurrentAccount() {
        givenDriverExists();

        DriverSettlement draft = DriverSettlement.builder()
                .id(9L)
                .settlementCode("PO-202610")
                .driver(DriverEarningsServiceTests.driver())
                .settlementMonth(MONTH_START)
                .settlementDate(LocalDate.of(2026, 11, 5))
                .grossEarnings(new BigDecimal("8500.00"))
                .feePercent(new BigDecimal("5.00"))
                .feeAmount(new BigDecimal("425.00"))
                .netAmount(new BigDecimal("8075.00"))
                .paidCount(1)
                .unpaidCount(1)
                .unpaidAmount(new BigDecimal("7680.00"))
                .status(SettlementStatus.DRAFT)
                .bankAccount(account("Bank of Ceylon", "4417"))
                .build();

        when(driverSettlementRepository.findByDriverIdAndSettlementMonth(DRIVER_ID, MONTH_START))
                .thenReturn(Optional.of(draft));
        givenEarnings("16180.00", "809.00", "15371.00", 2, 0, "0.00");
        givenNoPaidLines();
        givenSettlementSaveReturnsWhateverItIsGiven();

        DriverBankAccount moved = account("Sampath Bank", "7890");
        when(driverBankAccountRepository.findByDriverIdAndIsActiveTrue(DRIVER_ID))
                .thenReturn(Optional.of(moved));

        DriverSettlement refreshed = service.getOrCreateDraft(USER_ID, MONTH);

        // Nothing has been paid out yet, so the preview follows the new account.
        assertThat(refreshed.getBankAccount()).isSameAs(moved);
    }

    // ---------- (h) one reminder only ----------

    @Test
    void aSecondReminderForTheSameInvoiceIsRefused() {
        givenDriverExists();
        PaymentInvoiceLine theLine = line(1L, "Nethmi", "Sunil Silva", "6840.00", InvoiceStatus.PENDING);
        when(paymentInvoiceLineRepository.findById(1L)).thenReturn(Optional.of(theLine));
        when(paymentReminderRepository.existsByInvoiceIdAndSentByDriverId(
                theLine.getInvoice().getId(), DRIVER_ID)).thenReturn(true);

        assertThatThrownBy(() -> service.sendReminder(USER_ID, 1L))
                .isInstanceOf(PaymentException.class)
                .hasMessage("A reminder has already been sent.")
                .extracting(ex -> ((PaymentException) ex).getStatus())
                .isEqualTo(HttpStatus.CONFLICT);

        verify(paymentReminderRepository, never()).save(any(PaymentReminder.class));
    }

    @Test
    void theFirstReminderIsRecorded() {
        givenDriverExists();
        PaymentInvoiceLine theLine = line(1L, "Nethmi", "Sunil Silva", "6840.00", InvoiceStatus.PENDING);
        when(paymentInvoiceLineRepository.findById(1L)).thenReturn(Optional.of(theLine));
        when(paymentReminderRepository.existsByInvoiceIdAndSentByDriverId(
                theLine.getInvoice().getId(), DRIVER_ID)).thenReturn(false);
        when(paymentReminderRepository.save(any(PaymentReminder.class)))
                .thenAnswer(call -> call.getArgument(0));

        PaymentReminder reminder = service.sendReminder(USER_ID, 1L);

        assertThat(reminder.getInvoice()).isSameAs(theLine.getInvoice());
        assertThat(reminder.getSentByDriver().getId()).isEqualTo(DRIVER_ID);
    }

    // ---------- (i) already paid ----------

    @Test
    void thereIsNothingToRemindAParentAboutOnceTheyHavePaid() {
        givenDriverExists();
        when(paymentInvoiceLineRepository.findById(1L)).thenReturn(Optional.of(
                line(1L, "Sanuli", "Amal Perera", "8500.00", InvoiceStatus.PAID)));

        assertThatThrownBy(() -> service.sendReminder(USER_ID, 1L))
                .isInstanceOf(PaymentException.class)
                .hasMessage("This invoice is already paid.")
                .extracting(ex -> ((PaymentException) ex).getStatus())
                .isEqualTo(HttpStatus.CONFLICT);

        verify(paymentReminderRepository, never()).save(any(PaymentReminder.class));
    }

    // ---------- (j) another driver's line ----------

    @Test
    void aDriverCannotRemindAboutAnotherDriversStudent() {
        givenDriverExists();
        PaymentInvoiceLine someoneElses =
                line(1L, "Nethmi", "Sunil Silva", "6840.00", InvoiceStatus.PENDING);
        someoneElses.setDriver(Driver.builder()
                .id(OTHER_DRIVER_ID)
                .user(User.builder().id(99L).fullName("Other Driver").role(Role.DRIVER).build())
                .licenseNumber("OTHER-LICENCE")
                .build());

        when(paymentInvoiceLineRepository.findById(1L)).thenReturn(Optional.of(someoneElses));

        assertThatThrownBy(() -> service.sendReminder(USER_ID, 1L))
                .isInstanceOf(PaymentException.class)
                .hasMessage("Student payment not found.")
                .extracting(ex -> ((PaymentException) ex).getStatus())
                .isEqualTo(HttpStatus.NOT_FOUND);

        verify(paymentReminderRepository, never()).save(any(PaymentReminder.class));
    }

    @Test
    void anInvoiceLineThatDoesNotExistGivesTheSameAnswer() {
        givenDriverExists();
        when(paymentInvoiceLineRepository.findById(1L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.sendReminder(USER_ID, 1L))
                .isInstanceOf(PaymentException.class)
                .hasMessage("Student payment not found.")
                .extracting(ex -> ((PaymentException) ex).getStatus())
                .isEqualTo(HttpStatus.NOT_FOUND);
    }

    // ---------- fixtures ----------

    private void givenDriverExists() {
        when(paymentDriverRepository.findByUserId(USER_ID))
                .thenReturn(Optional.of(DriverEarningsServiceTests.driver()));
    }

    private void givenNoSettlementYet() {
        when(driverSettlementRepository.findByDriverIdAndSettlementMonth(DRIVER_ID, MONTH_START))
                .thenReturn(Optional.empty());
    }

    private void givenNoPaidLines() {
        when(paymentInvoiceLineRepository.findForDriverMonth(DRIVER_ID, MONTH_START)).thenReturn(List.of());
    }

    private void givenEarnings(String gross, String fee, String net,
                               int paidCount, int unpaidCount, String unpaid) {
        when(driverEarningsService.getMonthSummary(USER_ID, MONTH))
                .thenReturn(summary(gross, fee, net, paidCount, unpaidCount, unpaid));
    }

    private void givenSettlementSaveReturnsWhateverItIsGiven() {
        when(driverSettlementRepository.save(any(DriverSettlement.class)))
                .thenAnswer(call -> call.getArgument(0));
    }

    private static DriverBankAccount account(String bankName, String lastFour) {
        return DriverBankAccount.builder()
                .id(31L)
                .driver(DriverEarningsServiceTests.driver())
                .bankName(bankName)
                .accountHolder("Ruwan Jayasinghe")
                .accountLastFour(lastFour)
                .branch("Nugegoda")
                .isActive(true)
                .build();
    }

    private static DriverMonthSummaryResponse summary(String gross, String fee, String net,
                                                      int paidCount, int unpaidCount, String unpaid) {
        return new DriverMonthSummaryResponse(
                MONTH,
                new BigDecimal(gross),
                new BigDecimal("5.00"),
                new BigDecimal(fee),
                new BigDecimal(net),
                paidCount,
                unpaidCount,
                new BigDecimal(unpaid));
    }
}
