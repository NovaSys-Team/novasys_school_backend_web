package com.novasys.school.payment.service;

import com.novasys.school.entity.Driver;
import com.novasys.school.entity.Student;
import com.novasys.school.entity.User;
import com.novasys.school.entity.enums.Role;
import com.novasys.school.payment.dto.AdminPayments;
import com.novasys.school.payment.entity.PaymentInvoice;
import com.novasys.school.payment.entity.PaymentInvoiceLine;
import com.novasys.school.payment.entity.enums.InvoiceStatus;
import com.novasys.school.payment.entity.enums.SettlementStatus;
import com.novasys.school.payment.entity.enums.TripOption;
import com.novasys.school.payment.exception.PaymentException;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.YearMonth;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@Transactional
class AdminPaymentServiceTests {
    private static final YearMonth MONTH = YearMonth.of(2026, 10);
    @Autowired private AdminPaymentService service;
    @Autowired private EntityManager db;

    @Test
    void overviewCountsInvoicesOnceAndIncludesOnlyPaidLinesInPayouts() {
        var paid = invoice("Perera", InvoiceStatus.PAID, 2000);
        line(paid, "Sanuli", "Ruwan");
        line(paid, "Kavin", "Kamal");
        invoice("Fernando", InvoiceStatus.PENDING, 1000);
        invoice("Silva", InvoiceStatus.OVERDUE, 1000);
        db.flush();
        db.clear();

        var rows = service.listSettlements(MONTH);
        assertThat(rows).hasSize(2).extracting(AdminPayments.Settlement::settlementCode).doesNotHaveDuplicates();
        assertThat(service.listSettlements(MONTH)).isEqualTo(rows);
        var overview = service.getOverview(MONTH);
        assertThat(overview.invoicedCount()).isEqualTo(3);
        assertThat(overview.invoicedTotal()).isEqualByComparingTo("4000");
        assertThat(overview.collectedTotal()).isEqualByComparingTo("2000");
        assertThat(overview.collectedPercent()).isEqualByComparingTo("50");
        assertThat(overview.overdueCount()).isOne();
        assertThat(overview.overdueTotal()).isEqualByComparingTo("1000");
        assertThat(overview.toSettleTotal()).isEqualByComparingTo("1900");
        assertThat(overview.settleDriverCount()).isEqualTo(2);
        assertThat(overview.settlementDate()).isEqualTo("2026-11-05");
    }

    @Test
    void emptyMonthHasZeroCollectedPercent() {
        assertThat(service.getOverview(MONTH).collectedPercent()).isZero();
    }

    @Test
    void filtersByStatusParentOrInvoiceNumber() {
        var paid = invoice("Perera", InvoiceStatus.PAID, 1000);
        line(paid, "Sanuli", "Ruwan");
        invoice("Silva", InvoiceStatus.PENDING, 1000);
        db.flush();
        db.clear();
        assertThat(service.listInvoices(MONTH, InvoiceStatus.PENDING, null))
                .extracting(AdminPayments.Invoice::parentName).containsExactly("Silva");
        assertThat(service.listInvoices(MONTH, null, "pErE")).singleElement().satisfies(row -> {
            assertThat(row.studentNames()).isEqualTo("Sanuli");
            assertThat(row.driverNames()).isEqualTo("Ruwan");
        });
        assertThat(service.listInvoices(MONTH, null, "inv-silva")).hasSize(1);
        assertThat(service.listInvoices(MONTH, InvoiceStatus.PAID, "Silva")).isEmpty();
        assertThat(service.listInvoices(MONTH.plusMonths(1), null, null)).isEmpty();
    }

    @Test
    void approvalSchedulesOnlyADraft() {
        String code = draft();
        service.approveSettlement(code);
        db.flush();
        db.clear();
        assertThat(service.listSettlements(MONTH).getFirst().status()).isEqualTo(SettlementStatus.SCHEDULED);
    }

    @Test
    void approvingAgainIsAConflict() {
        String code = draft();
        service.approveSettlement(code);
        assertThatThrownBy(() -> service.approveSettlement(code))
                .isInstanceOfSatisfying(PaymentException.class,
                        error -> assertThat(error.getStatus()).isEqualTo(HttpStatus.CONFLICT))
                .hasMessage("Only a draft settlement can be approved.");
    }

    private String draft() {
        line(invoice("Perera", InvoiceStatus.PAID, 1000), "Sanuli", "Ruwan");
        return service.listSettlements(MONTH).getFirst().settlementCode();
    }

    private PaymentInvoice invoice(String name, InvoiceStatus status, int amount) {
        PaymentInvoice invoice = PaymentInvoice.builder().parent(user(name, Role.PARENT))
                .invoiceNo("INV-" + name).billingMonth(MONTH.atDay(1)).dueDate(MONTH.atDay(22))
                .totalAmount(BigDecimal.valueOf(amount)).status(status)
                .amountPaid(status == InvoiceStatus.PAID ? BigDecimal.valueOf(amount) : BigDecimal.ZERO).build();
        db.persist(invoice);
        return invoice;
    }

    private void line(PaymentInvoice invoice, String child, String driverName) {
        Driver driver = Driver.builder().user(user(driverName, Role.DRIVER)).licenseNumber(driverName).build();
        db.persist(driver);
        Student student = Student.builder().parent(invoice.getParent()).fullName(child).grade("6").school("School")
                .pickupAddress("Home").pickupLatitude(6.9).pickupLongitude(79.8)
                .dropoffAddress("School").dropoffLatitude(6.91).dropoffLongitude(79.8).build();
        db.persist(student);
        invoice.addLine(PaymentInvoiceLine.builder().driver(driver).student(student).tripOption(TripOption.BOTH_TRIPS)
                .distanceKm(BigDecimal.ONE).ratePerKm(BigDecimal.valueOf(1000)).amount(BigDecimal.valueOf(1000)).build());
    }

    private User user(String name, Role role) {
        User user = User.builder().email(name + "@example.com").role(role).fullName(name)
                .password(UUID.randomUUID().toString()).build();
        db.persist(user);
        return user;
    }
}
