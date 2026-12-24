package com.novasys.school.payment.entity.enums;

/** How the parent chose to pay. All methods are simulated; no real money moves. */
public enum PaymentMethod {

    /** "Debit / credit card" in the app. No card details are ever collected or stored. */
    CARD,

    /** "Online banking" in the app. */
    BANK,

    /** "Mobile wallet" in the app. */
    WALLET
}
