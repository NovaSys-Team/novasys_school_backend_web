package com.novasys.school.payment.service;

import com.novasys.school.entity.Driver;
import com.novasys.school.entity.Student;
import com.novasys.school.entity.User;
import com.novasys.school.entity.enums.Role;
import com.novasys.school.payment.dto.FeeBreakdown;
import com.novasys.school.payment.dto.InvoiceLineResponse;
import com.novasys.school.payment.entity.PaymentInvoice;
import com.novasys.school.payment.entity.PaymentInvoiceLine;
import com.novasys.school.payment.entity.enums.InvoiceStatus;
import com.novasys.school.payment.entity.enums.TripOption;
import com.novasys.school.payment.exception.NoBillableTransportException;
import com.novasys.school.payment.exception.PaymentException;
import com.novasys.school.payment.repository.PaymentInvoiceRepository;
import com.novasys.school.repository.StudentRepository;
import com.novasys.school.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class InvoiceServiceTests {

    /** The worked example in the designs: parent 418, October 2026. */
    private static final Long PARENT_ID = 418L;
    private static final YearMonth BILLING_MONTH = YearMonth.of(2026, 10);
    private static final LocalDate MONTH_START = LocalDate.of(2026, 10, 1);

    private final PaymentInvoiceRepository paymentInvoiceRepository = mock(PaymentInvoiceRepository.class);
    private final StudentRepository studentRepository = mock(StudentRepository.class);
    private final UserRepository userRepository = mock(UserRepository.class);
    private final FeeCalculationService feeCalculationService = mock(FeeCalculationService.class);

    private final InvoiceService service = new InvoiceService(
            paymentInvoiceRepository, studentRepository, userRepository, feeCalculationService);

    // ---------- (a) two children, both with buses ----------

    @Test
    void aParentWithTwoChildrenOnBusesGetsOneInvoiceWithTwoLines() {
        Student sanuli = student(1L, "Sanuli");
        Student kavin = student(2L, "Kavin");
        givenParentExists();
        givenNoInvoiceYet();
        givenChildren(sanuli, kavin);
        givenChildHasTransport(sanuli, "8500.00");
        givenChildHasTransport(kavin, "8500.00");
        givenSaveReturnsWhateverItIsGiven();

        PaymentInvoice invoice = service.createMonthlyInvoice(PARENT_ID, BILLING_MONTH);

        assertThat(invoice.getLines()).hasSize(2);
        assertThat(invoice.getTotalAmount()).isEqualByComparingTo("17000.00");
        assertThat(invoice.getTotalAmount().scale()).isEqualTo(2);
        assertThat(invoice.getLines())
                .extracting(line -> line.getStudent().getFullName())
                .containsExactly("Sanuli", "Kavin");
        assertThat(invoice.getLines())
                .allSatisfy(line -> assertThat(line.getInvoice()).isSameAs(invoice));
        assertThat(invoice.getStatus()).isEqualTo(InvoiceStatus.PENDING);
        assertThat(invoice.getAmountPaid()).isEqualByComparingTo("0");
        assertThat(invoice.getBillingMonth()).isEqualTo(MONTH_START);
        verify(paymentInvoiceRepository).save(any(PaymentInvoice.class));
    }

    // ---------- (b) invoice number format ----------

    @Test
    void theInvoiceNumberIsBuiltFromTheYearMonthAndPaddedParentId() {
        Student sanuli = student(1L, "Sanuli");
        givenParentExists();
        givenNoInvoiceYet();
        givenChildren(sanuli);
        givenChildHasTransport(sanuli, "8500.00");
        givenSaveReturnsWhateverItIsGiven();

        PaymentInvoice invoice = service.createMonthlyInvoice(PARENT_ID, BILLING_MONTH);

        assertThat(invoice.getInvoiceNo()).isEqualTo("INV-2026-10-0418");
    }

    // ---------- (c) due date ----------

    @Test
    void theInvoiceFallsDueOnTheTwentySecondOfTheBillingMonth() {
        Student sanuli = student(1L, "Sanuli");
        givenParentExists();
        givenNoInvoiceYet();
        givenChildren(sanuli);
        givenChildHasTransport(sanuli, "8500.00");
        givenSaveReturnsWhateverItIsGiven();

        PaymentInvoice invoice = service.createMonthlyInvoice(PARENT_ID, BILLING_MONTH);

        assertThat(invoice.getDueDate()).isEqualTo(LocalDate.of(2026, 10, 22));
        assertThat(invoice.getDueDate().getDayOfMonth()).isEqualTo(InvoiceService.DUE_DAY_OF_MONTH);
    }

    // ---------- (d) invoice already exists ----------

    @Test
    void anInvoiceThatAlreadyExistsIsReturnedAndNothingIsSavedAgain() {
        PaymentInvoice alreadyThere = PaymentInvoice.builder()
                .id(99L)
                .invoiceNo("INV-2026-10-0418")
                .billingMonth(MONTH_START)
                .totalAmount(new BigDecimal("17000.00"))
                .dueDate(LocalDate.of(2026, 10, 22))
                .status(InvoiceStatus.PENDING)
                .build();

        givenParentExists();
        when(paymentInvoiceRepository.findByParentIdAndBillingMonth(PARENT_ID, MONTH_START))
                .thenReturn(Optional.of(alreadyThere));

        PaymentInvoice invoice = service.createMonthlyInvoice(PARENT_ID, BILLING_MONTH);

        assertThat(invoice).isSameAs(alreadyThere);
        verify(paymentInvoiceRepository, never()).save(any(PaymentInvoice.class));
        verify(studentRepository, never()).findByParentId(any());
    }

    // ---------- (e) one child has a bus, one does not ----------

    @Test
    void aChildWithoutTransportIsLeftOffAndTheOtherChildIsStillBilled() {
        Student sanuli = student(1L, "Sanuli");
        Student kavin = student(2L, "Kavin");
        givenParentExists();
        givenNoInvoiceYet();
        givenChildren(sanuli, kavin);
        givenChildHasTransport(sanuli, "8500.00");
        givenChildHasNoTransport(kavin);
        givenSaveReturnsWhateverItIsGiven();

        PaymentInvoice invoice = service.createMonthlyInvoice(PARENT_ID, BILLING_MONTH);

        assertThat(invoice.getLines()).hasSize(1);
        assertThat(invoice.getLines().getFirst().getStudent().getFullName()).isEqualTo("Sanuli");
        assertThat(invoice.getTotalAmount()).isEqualByComparingTo("8500.00");
    }

    // ---------- (f) no child has a bus ----------

    @Test
    void aParentWhoseChildrenHaveNoTransportCannotBeInvoiced() {
        Student sanuli = student(1L, "Sanuli");
        givenParentExists();
        givenNoInvoiceYet();
        givenChildren(sanuli);
        givenChildHasNoTransport(sanuli);

        assertThatThrownBy(() -> service.createMonthlyInvoice(PARENT_ID, BILLING_MONTH))
                .isInstanceOf(PaymentException.class)
                .hasMessage("This parent has no children with active transport.")
                .extracting(ex -> ((PaymentException) ex).getStatus())
                .isEqualTo(HttpStatus.UNPROCESSABLE_CONTENT);

        verify(paymentInvoiceRepository, never()).save(any(PaymentInvoice.class));
    }

    @Test
    void aParentWithNoChildrenAtAllCannotBeInvoiced() {
        givenParentExists();
        givenNoInvoiceYet();
        givenChildren();

        assertThatThrownBy(() -> service.createMonthlyInvoice(PARENT_ID, BILLING_MONTH))
                .isInstanceOf(PaymentException.class)
                .hasMessage("This parent has no children with active transport.");
    }

    // ---------- (g) parent does not exist ----------

    @Test
    void anUnknownParentIdIsRefused() {
        when(userRepository.findById(PARENT_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.createMonthlyInvoice(PARENT_ID, BILLING_MONTH))
                .isInstanceOf(PaymentException.class)
                .hasMessage("Parent account not found.")
                .extracting(ex -> ((PaymentException) ex).getStatus())
                .isEqualTo(HttpStatus.NOT_FOUND);

        verify(paymentInvoiceRepository, never()).save(any(PaymentInvoice.class));
    }

    @Test
    void aDriverOrAdminIdIsNotAcceptedAsAParent() {
        when(userRepository.findById(PARENT_ID)).thenReturn(Optional.of(
                User.builder().id(PARENT_ID).email("test.driver@example.com").role(Role.DRIVER).build()));

        assertThatThrownBy(() -> service.createMonthlyInvoice(PARENT_ID, BILLING_MONTH))
                .isInstanceOf(PaymentException.class)
                .hasMessage("Parent account not found.");
    }

    // ---------- (h) children the parent removed (soft delete) ----------

    /**
     * Vishmi's delete is a SOFT delete: the row stays and {@code active} becomes
     * FALSE. Billing must respect that going forward, but must never rewrite the
     * past. These three tests pin down all three halves of that rule.
     */

    @Test
    void aChildTheParentRemovedIsNotBilledOnANewInvoice() {
        Student sanuli = student(1L, "Sanuli");
        Student kavin = removedStudent(2L, "Kavin");
        givenParentExists();
        givenNoInvoiceYet();
        givenChildren(sanuli, kavin);
        givenChildHasTransport(sanuli, "8500.00");
        givenChildHasTransport(kavin, "8500.00");   // still has a bus - but was removed
        givenSaveReturnsWhateverItIsGiven();

        PaymentInvoice invoice = service.createMonthlyInvoice(PARENT_ID, BILLING_MONTH);

        assertThat(invoice.getLines()).hasSize(1);
        assertThat(invoice.getLines().getFirst().getStudent().getFullName()).isEqualTo("Sanuli");
        assertThat(invoice.getTotalAmount()).isEqualByComparingTo("8500.00");

        // The removed child is skipped before any pricing happens, so the fee
        // calculator is never even asked about them.
        verify(feeCalculationService, never()).calculateFor(eq(kavin), any(TripOption.class));
    }

    @Test
    void aParentWhoseOnlyChildWasRemovedCannotBeInvoiced() {
        Student kavin = removedStudent(2L, "Kavin");
        givenParentExists();
        givenNoInvoiceYet();
        givenChildren(kavin);
        givenChildHasTransport(kavin, "8500.00");

        assertThatThrownBy(() -> service.createMonthlyInvoice(PARENT_ID, BILLING_MONTH))
                .isInstanceOf(PaymentException.class)
                .hasMessage("This parent has no children with active transport.");

        verify(paymentInvoiceRepository, never()).save(any(PaymentInvoice.class));
    }

    @Test
    void aChildWhoseActiveColumnIsNullIsStillBilled() {
        // Rows written before the active column existed have NULL. NULL means the
        // child is still on the service - it must NOT be read as "removed".
        Student sanuli = student(1L, "Sanuli");
        sanuli.setActive(null);
        assertThat(sanuli.getActive()).isNull();

        givenParentExists();
        givenNoInvoiceYet();
        givenChildren(sanuli);
        givenChildHasTransport(sanuli, "8500.00");
        givenSaveReturnsWhateverItIsGiven();

        PaymentInvoice invoice = service.createMonthlyInvoice(PARENT_ID, BILLING_MONTH);

        assertThat(invoice.getLines()).hasSize(1);
        assertThat(invoice.getLines().getFirst().getStudent().getFullName()).isEqualTo("Sanuli");
        assertThat(invoice.getTotalAmount()).isEqualByComparingTo("8500.00");
    }

    @Test
    void anExistingInvoiceLineForARemovedChildIsUnchangedAndStillReadable() {
        // An invoice raised in October, for a child the parent removed in November.
        Student kavin = removedStudent(2L, "Kavin");
        Driver ruwan = Driver.builder()
                .id(22L)
                .user(User.builder()
                        .id(6L)
                        .email("test.driver@example.com")
                        .fullName("Ruwan Jayasinghe")
                        .role(Role.DRIVER)
                        .build())
                .licenseNumber("TEST-LICENCE-1")
                .build();

        PaymentInvoiceLine line = PaymentInvoiceLine.builder()
                .id(55L)
                .student(kavin)
                .driver(ruwan)
                .tripOption(TripOption.BOTH_TRIPS)
                .distanceKm(new BigDecimal("6.40"))
                .ratePerKm(new BigDecimal("1200.00"))
                .amount(new BigDecimal("8500.00"))
                .build();

        InvoiceLineResponse response = InvoiceLineResponse.from(line);

        // The child still shows on the old invoice, with the rate copied at the
        // time it was raised. Nothing is hidden and nothing fails to resolve.
        assertThat(response.studentId()).isEqualTo(2L);
        assertThat(response.studentName()).isEqualTo("Kavin");
        assertThat(response.driverName()).isEqualTo("Ruwan Jayasinghe");
        assertThat(response.tripOption()).isEqualTo(TripOption.BOTH_TRIPS);
        assertThat(response.distanceKm()).isEqualByComparingTo("6.40");
        assertThat(response.ratePerKm()).isEqualByComparingTo("1200.00");
        assertThat(response.amount()).isEqualByComparingTo("8500.00");

        // The stored line is untouched by the removal.
        assertThat(line.getStudent().isOnService()).isFalse();
        assertThat(line.getAmount()).isEqualByComparingTo("8500.00");
    }

    // ---------- fixtures ----------

    private void givenParentExists() {
        when(userRepository.findById(PARENT_ID)).thenReturn(Optional.of(User.builder()
                .id(PARENT_ID)
                .email("test.parent@example.com")
                .fullName("Test Parent")
                .role(Role.PARENT)
                .build()));
    }

    private void givenNoInvoiceYet() {
        when(paymentInvoiceRepository.findByParentIdAndBillingMonth(PARENT_ID, MONTH_START))
                .thenReturn(Optional.empty());
    }

    private void givenChildren(Student... children) {
        when(studentRepository.findByParentId(PARENT_ID)).thenReturn(List.of(children));
    }

    private void givenChildHasTransport(Student child, String amount) {
        when(feeCalculationService.calculateFor(eq(child), any(TripOption.class)))
                .thenReturn(new FeeBreakdown(
                        driver(),
                        new BigDecimal("6.40"),
                        new BigDecimal("1200.00"),
                        TripOption.BOTH_TRIPS,
                        new BigDecimal(amount)));
    }

    private void givenChildHasNoTransport(Student child) {
        when(feeCalculationService.calculateFor(eq(child), any(TripOption.class)))
                .thenThrow(new NoBillableTransportException(
                        "This child has no active transport route yet."));
    }

    private void givenSaveReturnsWhateverItIsGiven() {
        when(paymentInvoiceRepository.save(any(PaymentInvoice.class)))
                .thenAnswer(call -> call.getArgument(0));
    }

    private static Student student(Long id, String fullName) {
        return Student.builder()
                .id(id)
                .fullName(fullName)
                .school("Visakha Vidyalaya")
                .grade("6")
                .pickupLatitude(6.9271)
                .pickupLongitude(79.8612)
                .pickupAddress("Test pickup address")
                .dropoffLatitude(6.9846565828)
                .dropoffLongitude(79.8612)
                .dropoffAddress("Test dropoff address")
                .build();
    }

    /** A child the parent removed: same row, {@code active} set to FALSE. */
    private static Student removedStudent(Long id, String fullName) {
        Student child = student(id, fullName);
        child.setActive(false);
        return child;
    }

    private static Driver driver() {
        return Driver.builder()
                .id(22L)
                .user(User.builder().id(6L).email("test.driver@example.com").role(Role.DRIVER).build())
                .licenseNumber("TEST-LICENCE-1")
                .build();
    }
}
