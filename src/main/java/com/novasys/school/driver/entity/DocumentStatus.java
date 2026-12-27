package com.novasys.school.driver.entity;

/**
 * Review status of a single uploaded driver document. Admins can approve or reject
 * each document independently; the overall {@code Driver.verificationStatus} is derived
 * from the whole set.
 */
public enum DocumentStatus {
    PENDING,
    APPROVED,
    REJECTED
}
