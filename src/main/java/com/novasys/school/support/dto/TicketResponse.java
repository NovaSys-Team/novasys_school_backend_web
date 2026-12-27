package com.novasys.school.support.dto;

import com.novasys.school.entity.Student;
import com.novasys.school.support.entity.SupportTicket;
import com.novasys.school.support.entity.enums.ServiceType;
import com.novasys.school.support.entity.enums.TicketCategory;
import com.novasys.school.support.entity.enums.TicketKind;
import com.novasys.school.support.entity.enums.TicketRaiser;
import com.novasys.school.support.entity.enums.TicketStatus;
import com.novasys.school.support.entity.enums.TicketTopic;

import java.time.LocalDateTime;
import java.util.List;

/**
 * One ticket with its whole timeline, for the parent app and the driver app.
 *
 * <p>The role-specific fields are simply null for the other role, so both apps
 * read the same JSON shape. {@code status} is the ticket's own column, which is
 * the source of truth, and it always agrees with the last message that carries
 * a status.
 */
public record TicketResponse(
        Long id,
        String ticketNo,
        TicketRaiser raisedByRole,
        TicketKind kind,
        TicketCategory category,
        TicketTopic topic,
        Long studentId,
        String studentName,
        ServiceType serviceType,
        String reason,
        String subject,
        String description,
        String reference,
        String attachmentName,
        TicketStatus status,
        LocalDateTime createdAt,
        LocalDateTime updatedAt,
        List<TicketMessageResponse> updates
) {

    /**
     * Maps the entity. Must be called inside the transaction that loaded the
     * ticket: the student and the messages are lazy.
     */
    public static TicketResponse from(SupportTicket ticket, List<TicketMessageResponse> updates) {
        Student student = ticket.getStudent();
        return new TicketResponse(
                ticket.getId(),
                ticket.getTicketNo(),
                ticket.getRaisedByRole(),
                ticket.getKind(),
                ticket.getCategory(),
                ticket.getTopic(),
                student == null ? null : student.getId(),
                student == null ? null : student.getFullName(),
                ticket.getServiceType(),
                ticket.getReason(),
                ticket.getSubject(),
                ticket.getDescription(),
                ticket.getReference(),
                ticket.getAttachmentName(),
                ticket.getStatus(),
                ticket.getCreatedAt(),
                ticket.getUpdatedAt(),
                updates);
    }
}
