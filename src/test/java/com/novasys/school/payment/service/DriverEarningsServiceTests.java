package com.novasys.school.payment.service;

import com.novasys.school.entity.Driver;
import com.novasys.school.entity.Student;
import com.novasys.school.entity.User;
import com.novasys.school.entity.enums.Role;
import com.novasys.school.payment.dto.DriverMonthSummaryResponse;
import com.novasys.school.payment.dto.DriverStudentPaymentResponse;
import com.novasys.school.payment.entity.PaymentInvoice;
import com.novasys.school.payment.entity.PaymentInvoiceLine;
import com.novasys.school.payment.entity.enums.InvoiceStatus;
import com.novasys.school.payment.entity.enums.StudentPaymentFilter;
import com.novasys.school.payment.entity.enums.TripOption;
import com.novasys.school.payment.exception.PaymentException;
import com.novasys.school.payment.repository.PaymentDriverRepository;
import com.novasys.school.payment.repository.PaymentInvoiceLineRepository;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class DriverEarningsServiceTests {

    private static final Long USER_ID = 6L;
    private static final Long DRIVER_ID = 22L;
    private static final YearMonth MONTH = YearMonth.of(2026, 10);
    private static final LocalDate MONTH_START = LocalDate.of(2026, 10, 1);

    private final PaymentInvoiceLineRepository paymentInvoiceLineRepository =
            mock(PaymentInvoiceLineRepository.class);
    private final PaymentDriverRepository paymentDriverRepository = mock(PaymentDriverRepository.class);

    private final DriverEarningsService service =
            new DriverEarningsService(paymentInvoiceLineRepository, paymentDriverRepository);

    // ---------- (a) the worked example ----------

    @Test
    void twoPaidLinesAndOneUnpaidGiveTheRightGrossFeeAndNet() {
        givenDriverExists();
        givenMonthLines(
                line(1L, "Sanuli", "Amal Perera", "8500.00", InvoiceStatus.PAID),
                line(2L, "Kavin", "Amal Perera", "7680.00", InvoiceStatus.PAID),
                line(3L, "Nethmi", "Sunil Silva", "6840.00", InvoiceStatus.PENDING));

        DriverMonthSummaryResponse summary = service.getMonthSummary(USER_ID, MONTH);

        assertThat(summary.month()).isEqualTo(MONTH);
        assertThat(summary.grossEarnings()).isEqualByComparingTo("16180.00");
        assertThat(summary.feePercent()).isEqualByComparingTo("5.00");
        assertThat(summary.feeAmount()).isEqualByComparingTo("809.00");
        assertThat(summary.netAmount()).isEqualByComparingTo("15371.00");
        assertThat(summary.paidCount()).isEqualTo(2);
        assertThat(summary.unpaidCount()).isEqualTo(1);
        assertThat(summary.unpaidAmount()).isEqualByComparingTo("6840.00");
    }

    // ---------- (b) unpaid money is never earnings ----------

    @Test
    void anUnpaidInvoiceNeverAddsToGrossEarnings() {
        givenDriverExists();
        givenMonthLines(
                line(1L, "Sanuli", "Amal Perera", "8500.00", InvoiceStatus.PENDING),
                line(2L, "Kavin", "Amal Perera", "7680.00", InvoiceStatus.OVERDUE),
                line(3L, "Nethmi", "Sunil Silva", "6840.00", InvoiceStatus.FAILED),
                line(4L, "Dinuka", "Sunil Silva", "5000.00", InvoiceStatus.PARTIAL));

        DriverMonthSummaryResponse summary = service.getMonthSummary(USER_ID, MONTH);

        assertThat(summary.grossEarnings()).isEqualByComparingTo("0.00");
        assertThat(summary.feeAmount()).isEqualByComparingTo("0.00");
        assertThat(summary.netAmount()).isEqualByComparingTo("0.00");
        assertThat(summary.paidCount()).isZero();
        assertThat(summary.unpaidCount()).isEqualTo(4);

        // Every one of those four statuses counts as still owed.
        assertThat(summary.unpaidAmount()).isEqualByComparingTo("28020.00");
    }

    // ---------- (c) search ----------

    @Test
    void searchingByParentNameFindsTheRow() {
        givenDriverExists();
        givenMonthLinesWithDetails(
                line(1L, "Sanuli", "Amal Perera", "8500.00", InvoiceStatus.PAID),
                line(2L, "Nethmi", "Sunil Silva", "6840.00", InvoiceStatus.PENDING));

        List<DriverStudentPaymentResponse> rows =
                service.getStudents(USER_ID, MONTH, "sunil", null);

        assertThat(rows).hasSize(1);
        assertThat(rows.getFirst().studentName()).isEqualTo("Nethmi");
        assertThat(rows.getFirst().parentName()).isEqualTo("Sunil Silva");
    }

    @Test
    void searchingByChildNameAlsoWorksAndIgnoresCase() {
        givenDriverExists();
        givenMonthLinesWithDetails(
                line(1L, "Sanuli", "Amal Perera", "8500.00", InvoiceStatus.PAID),
                line(2L, "Nethmi", "Sunil Silva", "6840.00", InvoiceStatus.PENDING));

        assertThat(service.getStudents(USER_ID, MONTH, "SANULI", null))
                .singleElement()
                .satisfies(row -> assertThat(row.studentName()).isEqualTo("Sanuli"));

        // A blank search returns everything.
        assertThat(service.getStudents(USER_ID, MONTH, "   ", null)).hasSize(2);
        assertThat(service.getStudents(USER_ID, MONTH, null, null)).hasSize(2);
    }

    // ---------- (d) status filter ----------

    @Test
    void filteringByOverdueReturnsOnlyOverdueRows() {
        givenDriverExists();
        givenMonthLinesWithDetails(
                line(1L, "Sanuli", "Amal Perera", "8500.00", InvoiceStatus.PAID),
                line(2L, "Kavin", "Amal Perera", "7680.00", InvoiceStatus.OVERDUE),
                line(3L, "Nethmi", "Sunil Silva", "6840.00", InvoiceStatus.PENDING));

        List<DriverStudentPaymentResponse> overdue =
                service.getStudents(USER_ID, MONTH, null, StudentPaymentFilter.OVERDUE);

        assertThat(overdue).hasSize(1);
        assertThat(overdue.getFirst().studentName()).isEqualTo("Kavin");
        assertThat(overdue.getFirst().status()).isEqualTo(StudentPaymentFilter.OVERDUE);
    }

    @Test
    void everyInvoiceStatusMapsToTheRightRowStatus() {
        givenDriverExists();
        givenMonthLinesWithDetails(
                line(1L, "Paid", "Amal Perera", "100.00", InvoiceStatus.PAID),
                line(2L, "Overdue", "Amal Perera", "100.00", InvoiceStatus.OVERDUE),
                line(3L, "Pending", "Amal Perera", "100.00", InvoiceStatus.PENDING),
                line(4L, "Partial", "Amal Perera", "100.00", InvoiceStatus.PARTIAL),
                line(5L, "Failed", "Amal Perera", "100.00", InvoiceStatus.FAILED));

        assertThat(service.getStudents(USER_ID, MONTH, null, null))
                .extracting(DriverStudentPaymentResponse::status)
                .containsExactly(
                        StudentPaymentFilter.PAID,
                        StudentPaymentFilter.OVERDUE,
                        StudentPaymentFilter.DUE,
                        StudentPaymentFilter.DUE,
                        StudentPaymentFilter.DUE);
    }

    // ---------- not a driver ----------

    @Test
    void aUserWithNoDriverProfileIsRefused() {
        when(paymentDriverRepository.findByUserId(USER_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.getMonthSummary(USER_ID, MONTH))
                .isInstanceOf(PaymentException.class)
                .hasMessage("Driver profile not found.")
                .extracting(ex -> ((PaymentException) ex).getStatus())
                .isEqualTo(HttpStatus.NOT_FOUND);

        assertThatThrownBy(() -> service.getStudents(USER_ID, MONTH, null, null))
                .isInstanceOf(PaymentException.class)
                .hasMessage("Driver profile not found.");
    }

    // ---------- fixtures ----------

    private void givenDriverExists() {
        when(paymentDriverRepository.findByUserId(USER_ID)).thenReturn(Optional.of(driver()));
    }

    private void givenMonthLines(PaymentInvoiceLine... lines) {
        when(paymentInvoiceLineRepository.findForDriverMonth(DRIVER_ID, MONTH_START))
                .thenReturn(List.of(lines));
    }

    private void givenMonthLinesWithDetails(PaymentInvoiceLine... lines) {
        when(paymentInvoiceLineRepository.findForDriverMonthWithDetails(DRIVER_ID, MONTH_START))
                .thenReturn(List.of(lines));
    }

    static PaymentInvoiceLine line(Long id, String studentName, String parentName,
                                   String amount, InvoiceStatus invoiceStatus) {
        PaymentInvoice invoice = PaymentInvoice.builder()
                .id(100L + id)
                .invoiceNo("INV-2026-10-" + String.format("%04d", id))
                .parent(User.builder().id(400L + id).fullName(parentName).role(Role.PARENT).build())
                .billingMonth(MONTH_START)
                .totalAmount(new BigDecimal(amount))
                .amountPaid(invoiceStatus == InvoiceStatus.PAID ? new BigDecimal(amount) : BigDecimal.ZERO)
                .dueDate(LocalDate.of(2026, 10, 22))
                .status(invoiceStatus)
                .build();

        return PaymentInvoiceLine.builder()
                .id(id)
                .invoice(invoice)
                .student(Student.builder().id(200L + id).fullName(studentName).build())
                .driver(driver())
                .tripOption(TripOption.BOTH_TRIPS)
                .distanceKm(new BigDecimal("6.40"))
                .ratePerKm(new BigDecimal("1200.00"))
                .amount(new BigDecimal(amount))
                .build();
    }

    static Driver driver() {
        return Driver.builder()
                .id(DRIVER_ID)
                .user(User.builder().id(USER_ID).fullName("Ruwan Jayasinghe").role(Role.DRIVER).build())
                .licenseNumber("TEST-LICENCE-1")
                .build();
    }
}
