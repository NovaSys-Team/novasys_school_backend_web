package com.novasys.school.payment.repository;

import com.novasys.school.payment.entity.PaymentInvoice;
import com.novasys.school.payment.entity.enums.InvoiceStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

@Repository
public interface PaymentInvoiceRepository extends JpaRepository<PaymentInvoice, Long> {

    /** The one invoice a parent has for a given month, if it exists. */
    Optional<PaymentInvoice> findByParentIdAndBillingMonth(Long parentId, LocalDate billingMonth);

    /** Stops a second invoice being created for the same parent and month. */
    boolean existsByParentIdAndBillingMonth(Long parentId, LocalDate billingMonth);

    /** Every invoice of one parent, newest month first. */
    List<PaymentInvoice> findByParentIdOrderByBillingMonthDesc(Long parentId);

    /** A parent's unpaid invoices, used for the outstanding total. */
    List<PaymentInvoice> findByParentIdAndStatusInOrderByDueDateAsc(
            Long parentId, List<InvoiceStatus> statuses);

    Optional<PaymentInvoice> findByInvoiceNo(String invoiceNo);

    /**
     * Loads one invoice and holds a write lock on its row until the surrounding
     * transaction ends. Two payments for the same invoice cannot then run at the
     * same time: the second waits for the first to finish.
     */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select i from PaymentInvoice i where i.id = :id")
    Optional<PaymentInvoice> findByIdForUpdate(@Param("id") Long id);
}
