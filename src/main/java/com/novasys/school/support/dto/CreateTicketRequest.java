package com.novasys.school.support.dto;

import com.novasys.school.support.entity.enums.ServiceType;
import com.novasys.school.support.entity.enums.TicketCategory;
import com.novasys.school.support.entity.enums.TicketKind;
import com.novasys.school.support.entity.enums.TicketTopic;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * Body of POST /api/parent/support/tickets and POST /api/driver/support/tickets.
 *
 * <p>One shape serves both apps. The fields that belong to only one role are
 * optional here and are checked in the service: a parent may send
 * {@code category}, {@code studentId}, {@code serviceType} and {@code reason};
 * a driver may send {@code topic}. A field sent by the wrong role is refused
 * rather than quietly ignored.
 *
 * <p>There is deliberately no field for who raised the ticket. That always comes
 * from the caller's token.
 *
 * <p>The limits match the Flutter forms exactly: subject 3-120, description
 * 10-2000, reason at least 5. The compact constructor trims first, so " ab "
 * is three characters of whitespace padding and not a valid subject - the same
 * thing the Dart forms do with {@code value.trim().length}.
 */
public record CreateTicketRequest(

        @NotNull(message = "Ticket kind is required")
        TicketKind kind,

        /** Parent only. What the ticket is about. */
        TicketCategory category,

        /** Driver only. What the ticket is about. */
        TicketTopic topic,

        /** Parent only. The child this is about, and only ever their own child. */
        Long studentId,

        /** Set on a SERVICE_REQUEST. When it is set, a reason is required too. */
        ServiceType serviceType,

        @Size(min = 5, max = 1000, message = "Reason must be 5 to 1000 characters")
        String reason,

        @NotBlank(message = "Subject is required")
        @Size(min = 3, max = 120, message = "Subject must be 3 to 120 characters")
        String subject,

        @NotBlank(message = "Description is required")
        @Size(min = 10, max = 2000, message = "Description must be 10 to 2000 characters")
        String description,

        @Size(max = 100, message = "Reference must be at most 100 characters")
        String reference,

        @Size(max = 255, message = "Attachment name must be at most 255 characters")
        String attachmentName
) {

    public CreateTicketRequest {
        reason = trimToNull(reason);
        subject = trim(subject);
        description = trim(description);
        reference = trimToNull(reference);
        attachmentName = trimToNull(attachmentName);
    }

    /** Keeps null as null so {@code @NotBlank} still reports a missing field. */
    private static String trim(String value) {
        return value == null ? null : value.trim();
    }

    /** Blank optional text means "not given", so it is stored as null. */
    private static String trimToNull(String value) {
        String trimmed = trim(value);
        return trimmed == null || trimmed.isEmpty() ? null : trimmed;
    }
}
