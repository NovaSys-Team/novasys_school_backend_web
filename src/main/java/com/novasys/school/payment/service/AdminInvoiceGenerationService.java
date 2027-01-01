package com.novasys.school.payment.service;

import com.novasys.school.entity.enums.Role;
import com.novasys.school.payment.dto.InvoiceGenerationResult;
import com.novasys.school.payment.exception.NoBillableTransportException;
import com.novasys.school.payment.exception.PaymentException;
import jakarta.persistence.EntityManager;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.time.YearMonth;
import java.util.List;

/**
 * Generates a whole month of parent invoices from the admin payments page.
 *
 * <p>Until now an invoice only appeared when a parent happened to open the
 * Payments screen ({@code ParentPaymentQueryService.ensureInvoiceForThisMonth}).
 * That path still works and is untouched — this is simply the proper way to do
 * it, run deliberately by an admin for a chosen month.
 *
 * <p><b>Why this class has no {@code @Transactional} on the run itself.</b>
 * {@link InvoiceService#createMonthlyInvoice} is transactional, and it is
 * called here through the injected proxy, so <em>each parent gets its own
 * transaction</em>. That matters: if the unique constraint on
 * {@code (parent_id, billing_month)} rejects one parent, only that parent's
 * transaction is rolled back and the run carries on. Wrapping the loop in one
 * transaction would mark the whole thing rollback-only on the first such
 * clash and silently lose every parent after it.
 */
@Service
public class AdminInvoiceGenerationService {

    /**
     * How far ahead a billing month may be. One month, so next month can be
     * prepared in advance but a year-away month cannot be billed by mistake.
     */
    static final int MAX_MONTHS_AHEAD = 1;

    static final String MONTH_REQUIRED = "Choose a billing month.";
    static final String MONTH_TOO_FAR_AHEAD =
            "That billing month is too far in the future. The latest allowed is ";

    private final EntityManager db;
    private final InvoiceService invoiceService;

    public AdminInvoiceGenerationService(EntityManager db, InvoiceService invoiceService) {
        this.db = db;
        this.invoiceService = invoiceService;
    }

    /**
     * Creates the invoice for every parent who has at least one child still on
     * the service, for one billing month.
     *
     * <p>Safe to run twice: a parent who already has an invoice for the month is
     * skipped in code, and the unique constraint on
     * {@code (parent_id, billing_month)} is the final guard behind that.
     *
     * @throws PaymentException if the month is missing or too far in the future
     */
    public InvoiceGenerationResult generateForMonth(YearMonth month) {
        validate(month);

        int created = 0;
        int skipped = 0;
        int noBillableTransport = 0;

        for (Long parentId : parentsWithAChildOnService()) {
            // Skip in code first, so the normal path never relies on an
            // exception. The constraint below only catches a true race.
            if (hasInvoiceAlready(parentId, month)) {
                skipped++;
                continue;
            }

            try {
                invoiceService.createMonthlyInvoice(parentId, month);
                created++;
            } catch (NoBillableTransportException nothingToBill) {
                // No child on an active route, or their driver has set no price
                // per km yet. Not an error - this family is still setting up.
                noBillableTransport++;
            } catch (DataIntegrityViolationException lostTheRace) {
                // A parent opened the Payments screen at the same moment and
                // their on-demand invoice won. The invoice exists either way.
                skipped++;
            }
        }

        return new InvoiceGenerationResult(month, created, skipped, noBillableTransport);
    }

    private static void validate(YearMonth month) {
        if (month == null) {
            throw new PaymentException(MONTH_REQUIRED, HttpStatus.BAD_REQUEST);
        }

        YearMonth latestAllowed = YearMonth.now().plusMonths(MAX_MONTHS_AHEAD);
        if (month.isAfter(latestAllowed)) {
            throw new PaymentException(MONTH_TOO_FAR_AHEAD + latestAllowed + ".",
                    HttpStatus.BAD_REQUEST);
        }
    }

    /**
     * Every parent with at least one child still on the service.
     *
     * <p>A removed child is a soft delete, so {@code active = FALSE} is left out
     * while NULL (written before that column existed) still counts as on the
     * service — the same rule as {@code Student.isOnService()}, which
     * {@link InvoiceService} applies again per child when it builds the lines.
     *
     * <p>Deliberately not transactional: the shared EntityManager runs a lone
     * query in its own short-lived transaction, which is what is wanted here. An
     * outer transaction is exactly what must not happen - see the class note.
     */
    private List<Long> parentsWithAChildOnService() {
        return db.createQuery("""
                select distinct s.parent.id from Student s
                where s.parent.role = :role and (s.active is null or s.active = true)
                order by s.parent.id
                """, Long.class)
                .setParameter("role", Role.PARENT)
                .getResultList();
    }

    /** Same reasoning as above: one query, no surrounding transaction. */
    private boolean hasInvoiceAlready(Long parentId, YearMonth month) {
        return db.createQuery("""
                select count(i) from PaymentInvoice i
                where i.parent.id = :parentId and i.billingMonth = :month
                """, Long.class)
                .setParameter("parentId", parentId)
                .setParameter("month", month.atDay(1))
                .getSingleResult() > 0;
    }
}
