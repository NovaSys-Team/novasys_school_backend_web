package com.novasys.school.payment.dto;

import java.time.YearMonth;

/**
 * What one run of "generate invoices for a month" did.
 *
 * <p>Every parent with at least one child still on the service is counted in
 * exactly one of the three buckets, so {@code created + skipped +
 * noBillableTransport} is the number of parents considered.
 *
 * @param month              the billing month the run was for
 * @param created            invoices that did not exist and were created
 * @param skipped            parents who already had an invoice for that month
 * @param noBillableTransport parents with no child on an active route, or whose
 *                           driver has set no price per km yet
 */
public record InvoiceGenerationResult(YearMonth month, int created, int skipped, int noBillableTransport) {

    /** The one-line summary the admin page shows after a run. */
    public String summary() {
        return "%d created, %d skipped (already invoiced), %d with no billable transport."
                .formatted(created, skipped, noBillableTransport);
    }
}
