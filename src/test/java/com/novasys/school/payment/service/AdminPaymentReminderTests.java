package com.novasys.school.payment.service;

import com.novasys.school.entity.Driver;
import com.novasys.school.entity.Student;
import com.novasys.school.entity.User;
import com.novasys.school.entity.enums.Role;
import com.novasys.school.payment.entity.AdminPaymentReminder;
import com.novasys.school.payment.entity.PaymentInvoice;
import com.novasys.school.payment.entity.PaymentInvoiceLine;
import com.novasys.school.payment.entity.PaymentReminder;
import com.novasys.school.payment.entity.enums.InvoiceStatus;
import com.novasys.school.payment.entity.enums.TripOption;
import com.novasys.school.payment.exception.PaymentException;
import jakarta.persistence.EntityManager;
import org.hibernate.exception.ConstraintViolationException;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Feature 2: an admin records a reminder against an unpaid invoice. */
@SpringBootTest
@Transactional
class AdminPaymentReminderTests {

    private static final YearMonth MONTH = YearMonth.of(2026, 10);
    private static final String ADMIN = "admin@novasys.lk";

    @Autowired private AdminPaymentService service;
    @Autowired private EntityManager db;

    /** invoice_no is CHARACTER VARYING(32), so fixture names stay short. */
    private final AtomicInteger unique = new AtomicInteger();

    @Test
    void aPendingInvoiceCanBeRemindedAboutAndTheRecordSaysWhoAndWhen() {
        PaymentInvoice invoice = invoice("Perera", InvoiceStatus.PENDING);
        db.flush();

        AdminPaymentReminder reminder = service.sendReminder(invoice.getId(), ADMIN);

        assertThat(reminder.getInvoice().getId()).isEqualTo(invoice.getId());
        assertThat(reminder.getSentByAdmin()).isEqualTo(ADMIN);
        assertThat(reminder.getSentOn()).isEqualTo(LocalDate.now());
        assertThat(reminder.getSentAt()).isNotNull();
    }

    @Test
    void anOverdueInvoiceCanBeRemindedAbout() {
        PaymentInvoice invoice = invoice("Silva", InvoiceStatus.OVERDUE);
        db.flush();

        assertThat(service.sendReminder(invoice.getId(), ADMIN).getId()).isNotNull();
    }

    @Test
    void aPaidInvoiceCannotBeRemindedAbout() {
        PaymentInvoice invoice = invoice("Perera", InvoiceStatus.PAID);
        db.flush();

        assertThatThrownBy(() -> service.sendReminder(invoice.getId(), ADMIN))
                .isInstanceOfSatisfying(PaymentException.class,
                        error -> assertThat(error.getStatus()).isEqualTo(HttpStatus.CONFLICT))
                .hasMessage(AdminPaymentService.ALREADY_PAID);

        assertThat(reminderCount(invoice)).isZero();
    }

    @Test
    void aPartialOrFailedInvoiceIsNotRemindedAboutEither() {
        for (InvoiceStatus status : new InvoiceStatus[]{InvoiceStatus.PARTIAL, InvoiceStatus.FAILED}) {
            PaymentInvoice invoice = invoice("Silva-" + status, status);
            db.flush();
            assertThatThrownBy(() -> service.sendReminder(invoice.getId(), ADMIN))
                    .isInstanceOf(PaymentException.class)
                    .hasMessage(AdminPaymentService.NOT_REMINDABLE);
        }
    }

    @Test
    void theSameInvoiceCannotBeRemindedTwiceOnOneDay() {
        PaymentInvoice invoice = invoice("Perera", InvoiceStatus.OVERDUE);
        db.flush();
        service.sendReminder(invoice.getId(), ADMIN);

        assertThatThrownBy(() -> service.sendReminder(invoice.getId(), ADMIN))
                .isInstanceOfSatisfying(PaymentException.class,
                        error -> assertThat(error.getStatus()).isEqualTo(HttpStatus.CONFLICT))
                .hasMessage(AdminPaymentService.ALREADY_REMINDED_TODAY);

        // A second admin is refused for the same reason: the rule is per invoice
        // per day, not per admin.
        assertThatThrownBy(() -> service.sendReminder(invoice.getId(), "other.admin@novasys.lk"))
                .isInstanceOf(PaymentException.class)
                .hasMessage(AdminPaymentService.ALREADY_REMINDED_TODAY);

        assertThat(reminderCount(invoice)).isOne();
    }

    @Test
    void theUniqueConstraintIsTheFinalGuardBehindTheInCodeCheck() {
        PaymentInvoice invoice = invoice("Perera", InvoiceStatus.OVERDUE);
        db.flush();
        service.sendReminder(invoice.getId(), ADMIN);
        db.flush();

        // Writing a duplicate straight past the service check must still fail. The
        // id is IDENTITY-generated, so the insert happens on persist, not on flush.
        AdminPaymentReminder duplicate = AdminPaymentReminder.builder().invoice(invoice)
                .sentByAdmin(ADMIN).sentOn(LocalDate.now()).build();

        assertThatThrownBy(() -> db.persist(duplicate))
                .isInstanceOf(ConstraintViolationException.class);
    }

    @Test
    void anUnknownInvoiceIsNotFound() {
        assertThatThrownBy(() -> service.sendReminder(-1L, ADMIN))
                .isInstanceOfSatisfying(PaymentException.class,
                        error -> assertThat(error.getStatus()).isEqualTo(HttpStatus.NOT_FOUND))
                .hasMessage(AdminPaymentService.INVOICE_NOT_FOUND);
    }

    // ---------- what the page shows ----------

    @Test
    void theOverdueCardCountsRemindersAndTheRowSaysWhenItWasSent() {
        PaymentInvoice reminded = invoice("Perera", InvoiceStatus.OVERDUE);
        line(reminded, "Sanuli", "Ruwan");
        PaymentInvoice quiet = invoice("Silva", InvoiceStatus.PENDING);
        line(quiet, "Nimal", "Kamal");
        db.flush();
        assertThat(service.getOverview(MONTH).remindersSent()).isZero();

        service.sendReminder(reminded.getId(), ADMIN);
        db.flush();

        assertThat(service.getOverview(MONTH).remindersSent()).isOne();
        assertThat(service.listInvoices(MONTH, null, null))
                .filteredOn(row -> row.invoiceId().equals(reminded.getId()))
                .singleElement().satisfies(row -> {
                    assertThat(row.reminderSentAt()).isNotNull();
                    assertThat(row.remindedToday()).isTrue();
                    assertThat(row.canRemind()).isFalse();
                });
        assertThat(service.listInvoices(MONTH, null, null))
                .filteredOn(row -> row.invoiceId().equals(quiet.getId()))
                .singleElement().satisfies(row -> {
                    assertThat(row.reminderSentAt()).isNull();
                    assertThat(row.remindedToday()).isFalse();
                    assertThat(row.canRemind()).isTrue();
                });
    }

    @Test
    void theCountIncludesDriverSentRemindersToo() {
        PaymentInvoice invoice = invoice("Perera", InvoiceStatus.OVERDUE);
        Driver ruwan = line(invoice, "Sanuli", "Ruwan");
        db.flush();

        // payment_reminders is the driver's table and is left exactly as it was.
        db.persist(PaymentReminder.builder().invoice(invoice).sentByDriver(ruwan).build());
        db.flush();
        assertThat(service.getOverview(MONTH).remindersSent()).isOne();

        // An admin may still add their own: the two tables have separate rules.
        service.sendReminder(invoice.getId(), ADMIN);
        db.flush();
        assertThat(service.getOverview(MONTH).remindersSent()).isEqualTo(2);
        assertThat(service.listInvoices(MONTH, null, null))
                .filteredOn(row -> row.invoiceId().equals(invoice.getId()))
                .singleElement().satisfies(row -> assertThat(row.remindedToday()).isTrue());
    }

    @Test
    void aRemindedInvoiceFromAnotherMonthIsNotCountedInThisOne() {
        PaymentInvoice invoice = invoice("Perera", InvoiceStatus.OVERDUE);
        line(invoice, "Sanuli", "Ruwan");
        db.flush();
        service.sendReminder(invoice.getId(), ADMIN);
        db.flush();

        assertThat(service.getOverview(MONTH.plusMonths(1)).remindersSent()).isZero();
    }

    @Test
    void aPaidInvoiceIsNeverOfferedAReminderOnThePage() {
        PaymentInvoice paid = invoice("Perera", InvoiceStatus.PAID);
        line(paid, "Sanuli", "Ruwan");
        db.flush();

        assertThat(service.listInvoices(MONTH, null, null))
                .filteredOn(row -> row.invoiceId().equals(paid.getId()))
                .singleElement().satisfies(row -> assertThat(row.canRemind()).isFalse());
    }

    // ---------- fixtures ----------

    private long reminderCount(PaymentInvoice invoice) {
        db.flush();
        return db.createQuery("""
                select count(r) from AdminPaymentReminder r where r.invoice.id = :invoiceId
                """, Long.class).setParameter("invoiceId", invoice.getId()).getSingleResult();
    }

    private PaymentInvoice invoice(String name, InvoiceStatus status) {
        BigDecimal amount = new BigDecimal("1000.00");
        PaymentInvoice invoice = PaymentInvoice.builder().parent(user(name, Role.PARENT))
                .invoiceNo("INV-R-" + unique.incrementAndGet()).billingMonth(MONTH.atDay(1))
                .dueDate(MONTH.atDay(22)).totalAmount(amount).status(status)
                .amountPaid(status == InvoiceStatus.PAID ? amount : BigDecimal.ZERO).build();
        db.persist(invoice);
        return invoice;
    }

    private Driver line(PaymentInvoice invoice, String child, String driverName) {
        Driver driver = Driver.builder().user(user(driverName, Role.DRIVER))
                .licenseNumber("REM-LIC-" + unique.incrementAndGet()).build();
        db.persist(driver);
        Student student = Student.builder().parent(invoice.getParent()).fullName(child)
                .grade("6").school("School").pickupAddress("Home")
                .pickupLatitude(6.9).pickupLongitude(79.8)
                .dropoffAddress("School").dropoffLatitude(6.91).dropoffLongitude(79.8).build();
        db.persist(student);
        invoice.addLine(PaymentInvoiceLine.builder().driver(driver).student(student)
                .tripOption(TripOption.BOTH_TRIPS).distanceKm(BigDecimal.ONE)
                .ratePerKm(BigDecimal.valueOf(1000)).amount(new BigDecimal("1000.00")).build());
        return driver;
    }

    private User user(String name, Role role) {
        User user = User.builder().fullName(name).role(role)
                .email("rem." + name.toLowerCase() + "." + unique.incrementAndGet() + "@example.com")
                .password("not-a-real-password").build();
        db.persist(user);
        return user;
    }
}
