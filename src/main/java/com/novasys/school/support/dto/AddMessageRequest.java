package com.novasys.school.support.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Body of POST /api/parent/support/tickets/{id}/messages and the driver
 * equivalent: one more line for a ticket this person already owns.
 *
 * <p>No sender field. Who wrote it comes from the token, and which ticket it
 * belongs to comes from the path.
 */
public record AddMessageRequest(

        @NotBlank(message = "Message is required")
        @Size(max = 2000, message = "Message must be at most 2000 characters")
        String text
) {

    public AddMessageRequest {
        text = text == null ? null : text.trim();
    }
}
