package com.novasys.school.payment.service;

import com.novasys.school.payment.dto.AdminPaymentOverview;
import com.novasys.school.payment.dto.AdminPayments.Invoice;
import com.novasys.school.payment.dto.AdminPayments.Settlement;
import com.novasys.school.payment.entity.DriverSettlement;
import com.novasys.school.payment.entity.PaymentInvoice;
import com.novasys.school.payment.entity.enums.InvoiceStatus;
import com.novasys.school.payment.entity.enums.SettlementStatus;
import com.novasys.school.payment.exception.PaymentException;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.YearMonth;
import java.util.List;
import java.util.Locale;
import java.util.stream.Collectors;

@Service
@Transactional(readOnly = true)
public class AdminPaymentService {
    private final EntityManager db;
    private final SettlementService settlements;

    public AdminPaymentService(EntityManager db, SettlementService settlements) {
        this.db = db;
        this.settlements = settlements;
    }

    public AdminPaymentOverview getOverview(YearMonth month) {
        // Aggregate invoices separately so a family with two children is counted once.
        Object[] totals = db.createQuery("""
                select sum(i.totalAmount), count(i), sum(i.amountPaid),
                       sum(case when i.status = :overdue then i.totalAmount - i.amountPaid else 0 end),
                       count(case when i.status = :overdue then 1 end)
                from PaymentInvoice i where i.billingMonth = :month
                """, Object[].class)
                .setParameter("overdue", InvoiceStatus.OVERDUE)
                .setParameter("month", month.atDay(1)).getSingleResult();
        Object[] payouts = db.createQuery("""
                select sum(s.netAmount), count(s) from DriverSettlement s where s.settlementMonth = :month
                """, Object[].class).setParameter("month", month.atDay(1)).getSingleResult();

        BigDecimal invoiced = amount(totals[0]);
        BigDecimal collected = amount(totals[2]);
        BigDecimal percent = invoiced.signum() == 0 ? BigDecimal.ZERO
                : collected.movePointRight(2).divide(invoiced, 0, RoundingMode.HALF_UP);
        return new AdminPaymentOverview(invoiced, (Long) totals[1], collected, percent,
                amount(totals[3]), (Long) totals[4], amount(payouts[0]), (Long) payouts[1],
                month.plusMonths(1).atDay(DriverEarningsService.SETTLEMENT_DAY));
    }

    private static BigDecimal amount(Object sum) {
        return sum == null ? BigDecimal.ZERO : (BigDecimal) sum;
    }

    public List<Invoice> listInvoices(YearMonth month, InvoiceStatus status, String query) {
        String search = query == null ? "" : query.strip().toLowerCase(Locale.ROOT);
        return db.createQuery("""
                select distinct i from PaymentInvoice i
                join fetch i.parent p
                left join fetch i.lines l
                left join fetch l.student
                left join fetch l.driver d
                left join fetch d.user
                where i.billingMonth = :month and (:status is null or i.status = :status)
                  and (locate(:search, lower(p.fullName)) > 0 or locate(:search, lower(i.invoiceNo)) > 0)
                order by i.invoiceNo
                """, PaymentInvoice.class)
                .setParameter("month", month.atDay(1)).setParameter("status", status)
                .setParameter("search", search).getResultList().stream()
                .map(i -> new Invoice(i.getId(), i.getInvoiceNo(), i.getParent().getFullName(),
                        i.getLines().stream().map(l -> l.getStudent().getFullName()).collect(Collectors.joining(", ")),
                        i.getLines().stream().map(l -> l.getDriver().getUser().getFullName())
                                .distinct().collect(Collectors.joining(", ")),
                        i.getTotalAmount(), i.getDueDate(), i.getStatus()))
                .toList();
    }

    // Drafts can be created here. Never rebuild a settlement that has left DRAFT.
    @Transactional
    public List<Settlement> listSettlements(YearMonth month) {
        var drivers = db.createQuery("""
                select d.user.id, count(case when i.status = :paid then 1 end)
                from PaymentInvoiceLine l join l.invoice i join l.driver d
                where i.billingMonth = :month group by d.user.id order by d.user.id
                """, Object[].class).setParameter("paid", InvoiceStatus.PAID)
                .setParameter("month", month.atDay(1)).getResultList();
        var existing = db.createQuery("""
                select s from DriverSettlement s join fetch s.driver d join fetch d.user
                where s.settlementMonth = :month
                """, DriverSettlement.class).setParameter("month", month.atDay(1)).getResultList();
        var byUser = existing.stream().collect(Collectors.toMap(s -> s.getDriver().getUser().getId(), s -> s));
        for (Object[] row : drivers) {
            Long userId = (Long) row[0];
            DriverSettlement draft = byUser.get(userId);
            // A late payment changes the preview, even if the admin visited earlier.
            if (draft == null || (draft.getStatus() == SettlementStatus.DRAFT && draft.getPaidCount() != (Long) row[1])) {
                byUser.put(userId, settlements.getOrCreateDraft(userId, month));
            }
        }
        return byUser.values().stream()
                .map(s -> new Settlement(s.getDriver().getUser().getFullName(), s.getSettlementCode(),
                        s.getSettlementMonth(), s.getGrossEarnings(), s.getFeePercent(), s.getFeeAmount(),
                        s.getNetAmount(), s.getStatus()))
                .sorted(java.util.Comparator.comparing(Settlement::driverName).thenComparing(Settlement::settlementCode))
                .toList();
    }

    @Transactional
    public void approveSettlement(String settlementCode) {
        DriverSettlement settlement = db.createQuery("""
                select s from DriverSettlement s where s.settlementCode = :code
                """, DriverSettlement.class).setParameter("code", settlementCode)
                .setLockMode(LockModeType.PESSIMISTIC_WRITE).getSingleResultOrNull();
        if (settlement == null) {
            throw new PaymentException("Settlement not found.", HttpStatus.NOT_FOUND);
        }
        if (settlement.getStatus() != SettlementStatus.DRAFT) {
            throw new PaymentException("Only a draft settlement can be approved.", HttpStatus.CONFLICT);
        }
        settlement.setStatus(SettlementStatus.SCHEDULED);
    }
}
