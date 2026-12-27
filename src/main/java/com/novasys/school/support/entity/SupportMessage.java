package com.novasys.school.support.entity;

import com.novasys.school.entity.User;
import com.novasys.school.support.entity.enums.SenderRole;
import com.novasys.school.support.entity.enums.TicketStatus;
import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;

import java.time.LocalDateTime;

/**
 * One line in a ticket's timeline.
 *
 * <p>Every ticket starts with one SYSTEM message carrying status PENDING, so the
 * timeline is never empty and the Flutter model's {@code updates.last.status}
 * always has something to read. After that a message is written by the parent or
 * driver who owns the ticket, or by an admin replying from the console.
 */
@Entity
@Table(
    name = "support_messages",
    indexes = {
        @Index(name = "idx_support_messages_ticket_sent", columnList = "ticket_id, sent_at")
    }
)
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class SupportMessage {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "ticket_id", nullable = false)
    private SupportTicket ticket;

    @Enumerated(EnumType.STRING)
    @Column(name = "sender_role", nullable = false, length = 16)
    private SenderRole senderRole;

    /**
     * The account that wrote it. Null for a SYSTEM message, because nobody did.
     * That is the only reason this is nullable.
     */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "sender_user_id")
    private User senderUser;

    @Column(nullable = false, length = 2000)
    private String text;

    /**
     * Filled in only when this message is also what changed the ticket's status.
     * Null on an ordinary reply. The ticket's own column stays the source of
     * truth; this is the history of how it got there.
     */
    @Enumerated(EnumType.STRING)
    @Column(length = 16)
    private TicketStatus status;

    @CreationTimestamp
    @Column(name = "sent_at", nullable = false, updatable = false)
    private LocalDateTime sentAt;
}
