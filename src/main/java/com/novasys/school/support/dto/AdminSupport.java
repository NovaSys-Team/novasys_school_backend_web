package com.novasys.school.support.dto;

import com.novasys.school.support.entity.SupportTicket;
import com.novasys.school.support.entity.enums.TicketKind;
import com.novasys.school.support.entity.enums.TicketRaiser;
import com.novasys.school.support.entity.enums.TicketStatus;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;

/**
 * Everything the admin support list page renders, in one object.
 *
 * <p>Built the same way as {@code AdminPayments}: a record with the rows plus
 * the small formatting helpers the Thymeleaf template calls, so the template has
 * no logic of its own.
 */
public record AdminSupport(TicketStatus status, TicketRaiser role, List<Row> tickets, long openCount) {

    /** One line of the table. */
    public record Row(Long id, String ticketNo, TicketRaiser raisedByRole, String raisedByName,
                      TicketKind kind, String about, String subject, TicketStatus status,
                      LocalDateTime createdAt) {

        public static Row from(SupportTicket ticket) {
            return new Row(ticket.getId(), ticket.getTicketNo(), ticket.getRaisedByRole(),
                    ticket.getRaisedBy().getFullName(), ticket.getKind(), AdminSupport.about(ticket),
                    ticket.getSubject(), ticket.getStatus(), ticket.getCreatedAt());
        }

        public String tone() {
            return AdminSupport.tone(status);
        }
    }

    /**
     * What the ticket is about: the parent's category or the driver's topic,
     * whichever one this ticket uses.
     */
    public static String about(SupportTicket ticket) {
        if (ticket.getCategory() != null) {
            return ticket.getCategory().name();
        }
        return ticket.getTopic() == null ? "" : ticket.getTopic().name();
    }

    /** The colour class in admin-shell.css that matches a status. */
    public static String tone(TicketStatus status) {
        return switch (status) {
            case PENDING -> "warning";
            case IN_PROGRESS -> "teal";
            case RESOLVED, APPROVED -> "success";
            case REJECTED -> "danger";
        };
    }

    public String date(LocalDateTime at) {
        return at.format(DateTimeFormatter.ofPattern("d MMM HH:mm", Locale.ENGLISH));
    }

    public TicketStatus[] statuses() {
        return TicketStatus.values();
    }

    public TicketRaiser[] roles() {
        return TicketRaiser.values();
    }
}
