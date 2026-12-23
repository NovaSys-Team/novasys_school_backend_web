package com.novasys.school.payment.repository;

import com.novasys.school.payment.entity.PaymentInvoiceLine;
import com.novasys.school.payment.entity.enums.InvoiceStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.List;

@Repository
public interface PaymentInvoiceLineRepository extends JpaRepository<PaymentInvoiceLine, Long> {

    List<PaymentInvoiceLine> findByInvoiceId(Long invoiceId);

    /** Stops the same child being billed twice on one invoice. */
    boolean existsByInvoiceIdAndStudentId(Long invoiceId, Long studentId);

    /**
     * Every line a driver earns from in one billing month, whatever the invoice
     * status. The driver screen needs the paid ones and the unpaid ones.
     */
    @Query("""
           select l from PaymentInvoiceLine l
           where l.driver.id = :driverId
             and l.invoice.billingMonth = :billingMonth
           """)
    List<PaymentInvoiceLine> findForDriverMonth(@Param("driverId") Long driverId,
                                                @Param("billingMonth") LocalDate billingMonth);

    /** The same list narrowed to one invoice status, e.g. only the PAID ones. */
    @Query("""
           select l from PaymentInvoiceLine l
           where l.driver.id = :driverId
             and l.invoice.billingMonth = :billingMonth
             and l.invoice.status = :status
           """)
    List<PaymentInvoiceLine> findForDriverMonthByStatus(@Param("driverId") Long driverId,
                                                        @Param("billingMonth") LocalDate billingMonth,
                                                        @Param("status") InvoiceStatus status);
}
