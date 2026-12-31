package com.novasys.school.support.dto;

import com.novasys.school.entity.User;
import com.novasys.school.support.entity.SupportMessage;
import com.novasys.school.support.entity.enums.SenderRole;
import com.novasys.school.support.entity.enums.TicketStatus;

import java.time.LocalDateTime;

/**
 * One line of a ticket's timeline, as the apps show it.
 *
 * <p>{@code status} is filled in only when this message is what changed the
 * ticket's status, which is how the Flutter model's {@code updates} list works.
 */
public record TicketMessageResponse(
        Long id,
        SenderRole senderRole,
        String senderName,
        String text,
        TicketStatus status,
        LocalDateTime sentAt
) {

    public static TicketMessageResponse from(SupportMessage message) {
        User sender = message.getSenderUser();
        return new TicketMessageResponse(
                message.getId(),
                message.getSenderRole(),
                sender == null ? null : sender.getFullName(),
                message.getText(),
                message.getStatus(),
                message.getSentAt());
    }
}
