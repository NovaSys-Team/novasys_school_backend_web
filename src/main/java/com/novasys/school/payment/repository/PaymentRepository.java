package com.novasys.school.payment.repository;

import com.novasys.school.payment.entity.Payment;
import com.novasys.school.payment.entity.enums.PaymentStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface PaymentRepository extends JpaRepository<Payment, Long> {

    Optional<Payment> findByReference(String reference);

    /** Guards against paying the same invoice twice. */
    boolean existsByInvoiceIdAndStatus(Long invoiceId, PaymentStatus status);

    /** A parent's payment history, newest first. */
    List<Payment> findByParentIdAndStatusOrderByPaidAtDesc(Long parentId, PaymentStatus status);

    List<Payment> findByInvoiceIdOrderByCreatedAtDesc(Long invoiceId);
}
