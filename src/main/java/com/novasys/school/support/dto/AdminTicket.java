package com.novasys.school.support.dto;

import com.novasys.school.entity.Student;
import com.novasys.school.support.entity.SupportMessage;
import com.novasys.school.support.entity.SupportTicket;
import com.novasys.school.support.entity.enums.SenderRole;
import com.novasys.school.support.entity.enums.ServiceType;
import com.novasys.school.support.entity.enums.TicketKind;
import com.novasys.school.support.entity.enums.TicketRaiser;
import com.novasys.school.support.entity.enums.TicketStatus;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;

/** One ticket and its whole timeline, for the admin detail page. */
public record AdminTicket(Long id, String ticketNo, TicketRaiser raisedByRole, String raisedByName,
                          String raisedByEmail, TicketKind kind, String about, String studentName,
                          ServiceType serviceType, String reason, String subject, String description,
                          String reference, String attachmentName, TicketStatus status,
                          LocalDateTime createdAt, List<Message> messages) {

    /** One line of the timeline. */
    public record Message(SenderRole senderRole, String senderName, String text,
                          TicketStatus status, LocalDateTime sentAt) {

        public static Message from(SupportMessage message) {
            return new Message(message.getSenderRole(),
                    message.getSenderUser() == null ? "NovaSys" : message.getSenderUser().getFullName(),
                    message.getText(), message.getStatus(), message.getSentAt());
        }

        public String tone() {
            return status == null ? "muted" : AdminSupport.tone(status);
        }
    }

    /** Must be called inside the transaction that loaded the ticket: the links are lazy. */
    public static AdminTicket from(SupportTicket ticket, List<SupportMessage> messages) {
        Student student = ticket.getStudent();
        return new AdminTicket(ticket.getId(), ticket.getTicketNo(), ticket.getRaisedByRole(),
                ticket.getRaisedBy().getFullName(), ticket.getRaisedBy().getEmail(), ticket.getKind(),
                AdminSupport.about(ticket), student == null ? null : student.getFullName(),
                ticket.getServiceType(), ticket.getReason(), ticket.getSubject(), ticket.getDescription(),
                ticket.getReference(), ticket.getAttachmentName(), ticket.getStatus(),
                ticket.getCreatedAt(), messages.stream().map(Message::from).toList());
    }

    public String tone() {
        return AdminSupport.tone(status);
    }

    public String date(LocalDateTime at) {
        return at.format(DateTimeFormatter.ofPattern("d MMM yyyy HH:mm", Locale.ENGLISH));
    }

    public TicketStatus[] statuses() {
        return TicketStatus.values();
    }
}
