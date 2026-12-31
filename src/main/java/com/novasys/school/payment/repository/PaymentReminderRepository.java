package com.novasys.school.payment.repository;

import com.novasys.school.payment.entity.PaymentReminder;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface PaymentReminderRepository extends JpaRepository<PaymentReminder, Long> {

    /** The driver app allows only one reminder per invoice, per driver. */
    boolean existsByInvoiceIdAndSentByDriverId(Long invoiceId, Long sentByDriverId);

    List<PaymentReminder> findByInvoiceId(Long invoiceId);
}
