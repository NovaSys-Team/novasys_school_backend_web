package com.novasys.school.support.entity;

import com.novasys.school.entity.Student;
import com.novasys.school.entity.User;
import com.novasys.school.support.entity.enums.ServiceType;
import com.novasys.school.support.entity.enums.TicketCategory;
import com.novasys.school.support.entity.enums.TicketKind;
import com.novasys.school.support.entity.enums.TicketRaiser;
import com.novasys.school.support.entity.enums.TicketStatus;
import com.novasys.school.support.entity.enums.TicketTopic;
import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * One support ticket: a complaint, a service request or a money problem raised
 * by a parent or by a driver.
 *
 * <p><b>One table for both roles.</b> The parent app and the driver app ask for
 * slightly different things, so the fields they do not share are nullable:
 * {@code category} and {@code student} are parent-only, {@code topic} and
 * {@code reference} are driver-only. {@code raisedByRole} says which app the
 * ticket came from, and the service layer refuses a field that does not belong
 * to that role.
 *
 * <p><b>Status lives in two places on purpose.</b> This column is the source of
 * truth; a {@link SupportMessage} also records the status whenever a message is
 * what changed it, so the timeline keeps the history. The Flutter model reads
 * the current status as {@code updates.last.status}, which stays correct because
 * every status change writes a message.
 */
@Entity
@Table(
    name = "support_tickets",
    indexes = {
        @Index(name = "idx_support_tickets_raised_by", columnList = "raised_by_id, created_at"),
        @Index(name = "idx_support_tickets_status", columnList = "status, created_at")
    }
)
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class SupportTicket {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /**
     * The number both apps display: {@code T-0042} for a parent ticket,
     * {@code DS-0042} for a driver one. Always generated on the server, from the
     * row's own id, so two tickets can never share a number.
     *
     * <p>The id only exists once the row is inserted, so
     * {@code SupportTicketService.open} inserts the row with the placeholder from
     * {@link #newTicketNo()} and then writes the real number in the same
     * transaction. The placeholder is unique, which is what the constraint on
     * this column needs, and it never leaves that transaction.
     */
    @Column(name = "ticket_no", nullable = false, unique = true, length = 16)
    private String ticketNo;

    /** The parent or driver who opened it. Always taken from the caller's token. */
    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "raised_by_id", nullable = false)
    private User raisedBy;

    @Enumerated(EnumType.STRING)
    @Column(name = "raised_by_role", nullable = false, length = 16)
    private TicketRaiser raisedByRole;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 24)
    private TicketKind kind;

    /** Parent tickets only. Null on a driver ticket. */
    @Enumerated(EnumType.STRING)
    @Column(length = 24)
    private TicketCategory category;

    /** Driver tickets only. Null on a parent ticket. */
    @Enumerated(EnumType.STRING)
    @Column(length = 32)
    private TicketTopic topic;

    /**
     * The child the ticket is about. Parent tickets only, and optional even
     * there: a question about an account mentions no child.
     */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "student_id")
    private Student student;

    /** Set only on a SERVICE_REQUEST: which change is being asked for. */
    @Enumerated(EnumType.STRING)
    @Column(name = "service_type", length = 16)
    private ServiceType serviceType;

    /** Why the change is wanted. Required when {@link #serviceType} is set. */
    @Column(length = 1000)
    private String reason;

    @Column(nullable = false, length = 120)
    private String subject;

    @Column(nullable = false, length = 2000)
    private String description;

    /**
     * Free text that points at something else in the system: an invoice number,
     * a payout code, a vehicle id. Not a foreign key - the apps let the person
     * type whatever they have.
     */
    @Column(length = 100)
    private String reference;

    /**
     * The file name the person picked, and nothing else. There is no upload in
     * step 1, so no bytes are stored and this is only shown back to them.
     */
    @Column(name = "attachment_name", length = 255)
    private String attachmentName;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    @Builder.Default
    private TicketStatus status = TicketStatus.PENDING;

    @OneToMany(mappedBy = "ticket", cascade = CascadeType.ALL, orphanRemoval = true)
    @OrderBy("sentAt ASC, id ASC")
    @Builder.Default
    private List<SupportMessage> messages = new ArrayList<>();

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    /**
     * The placeholder number a brand-new row is inserted with, before its real
     * number is written. Unique, and short enough for the column: 4 characters
     * plus 12 of a random UUID is exactly 16.
     */
    public static String newTicketNo() {
        return "NEW-" + UUID.randomUUID().toString().substring(0, 12);
    }

    /** Adds a message and keeps both sides of the relationship in step. */
    public void addMessage(SupportMessage message) {
        messages.add(message);
        message.setTicket(this);
    }
}
