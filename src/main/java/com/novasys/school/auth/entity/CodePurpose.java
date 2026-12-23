package com.novasys.school.auth.entity;

/**
 * What an emailed 6-digit code is for. A code only works for its own purpose: a password reset
 * code cannot verify an email for registration, and a registration code cannot reset a password.
 */
public enum CodePurpose {
    /** POST /api/auth/send-code and /verify-code, before POST /api/auth/register. */
    REGISTRATION,
    /** POST /api/auth/forgot-password and /reset-password. */
    PASSWORD_RESET
}
