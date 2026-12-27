package com.novasys.school.payment.entity.enums;

/**
 * State of one monthly payout to a driver.
 *
 * <p>A settlement starts as {@code DRAFT}. An admin approves it to
 * {@code SCHEDULED}, then it moves to {@code PROCESSING} and finally to
 * {@code PAID} or {@code FAILED}. A driver is not paid until the bank
 * confirms it.
 */
public enum SettlementStatus {

    /** Worked out by the system, not yet approved by an admin. */
    DRAFT,

    /** An admin approved it. Waiting to be sent to the bank. */
    SCHEDULED,

    /** Sent to the bank, waiting for confirmation. */
    PROCESSING,

    /** The bank confirmed it. Only now is the driver actually paid. */
    PAID,

    /** The bank rejected it. Nothing was paid. */
    FAILED
}
