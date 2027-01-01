package com.novasys.school.payment.repository;

import com.novasys.school.payment.entity.AdminPaymentReminder;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;

/**
 * Admin-sent reminders. Driver-sent ones live in
 * {@link PaymentReminderRepository} — see {@link AdminPaymentReminder} for why
 * the two are separate.
 */
@Repository
public interface AdminPaymentReminderRepository extends JpaRepository<AdminPaymentReminder, Long> {

    /**
     * The in-code guard for "one reminder per invoice per day". The unique
     * constraint on (invoice_id, sent_on) is the final guard behind it.
     */
    boolean existsByInvoiceIdAndSentOn(Long invoiceId, LocalDate sentOn);
}
