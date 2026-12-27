package com.novasys.school.support.service;

import com.novasys.school.entity.User;
import com.novasys.school.entity.enums.Role;
import com.novasys.school.repository.UserRepository;
import com.novasys.school.support.dto.AdminSupport;
import com.novasys.school.support.dto.AdminTicket;
import com.novasys.school.support.entity.SupportMessage;
import com.novasys.school.support.entity.SupportTicket;
import com.novasys.school.support.entity.enums.SenderRole;
import com.novasys.school.support.entity.enums.TicketRaiser;
import com.novasys.school.support.entity.enums.TicketStatus;
import com.novasys.school.support.exception.TicketNotFoundException;
import com.novasys.school.support.repository.SupportMessageRepository;
import com.novasys.school.support.repository.SupportTicketRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Arrays;
import java.util.List;

/**
 * The admin console's side of support: read every ticket, reply to one, and move
 * it along.
 *
 * <p>Admin requests arrive from the signed-in /admin pages, which
 * {@code AdminSecurityConfig} already restricts to ADMIN accounts, so there is no
 * per-row ownership check here - an admin may see every ticket. A ticket id that
 * does not exist is still a 404.
 */
@Service
public class AdminSupportService {

    /** Statuses that still need somebody to do something. Used for the sidebar badge. */
    static final List<TicketStatus> OPEN_STATUSES =
            Arrays.stream(TicketStatus.values()).filter(status -> !status.isClosed()).toList();

    private final SupportTicketRepository supportTicketRepository;
    private final SupportMessageRepository supportMessageRepository;
    private final UserRepository userRepository;

    public AdminSupportService(SupportTicketRepository supportTicketRepository,
                               SupportMessageRepository supportMessageRepository,
                               UserRepository userRepository) {
        this.supportTicketRepository = supportTicketRepository;
        this.supportMessageRepository = supportMessageRepository;
        this.userRepository = userRepository;
    }

    /** Every ticket, newest first, filtered by status and by who raised it. Nulls mean "any". */
    @Transactional(readOnly = true)
    public AdminSupport list(TicketStatus status, TicketRaiser role) {
        List<AdminSupport.Row> rows = supportTicketRepository.findForAdmin(status, role).stream()
                .map(AdminSupport.Row::from)
                .toList();
        return new AdminSupport(status, role, rows, countOpen());
    }

    /** One ticket with its whole timeline. */
    @Transactional(readOnly = true)
    public AdminTicket get(Long ticketId) {
        SupportTicket ticket = load(ticketId);
        return AdminTicket.from(ticket,
                supportMessageRepository.findByTicketIdOrderBySentAtAscIdAsc(ticketId));
    }

    /**
     * Adds an admin reply to the timeline. The status is left alone: a reply on
     * its own is not a decision, so the message carries no status.
     */
    @Transactional
    public void reply(Long ticketId, String adminEmail, String text) {
        SupportTicket ticket = load(ticketId);
        supportMessageRepository.save(SupportMessage.builder()
                .ticket(ticket)
                .senderRole(SenderRole.ADMIN)
                .senderUser(findAdmin(adminEmail))
                .text(text.trim())
                .status(null)
                .build());
    }

    /**
     * Moves the ticket to a new status and records that as a message, so the
     * timeline shows who changed it and when. The ticket's own column stays the
     * source of truth; the message is the history.
     */
    @Transactional
    public void changeStatus(Long ticketId, TicketStatus status, String adminEmail, String note) {
        SupportTicket ticket = load(ticketId);
        ticket.setStatus(status);

        String text = note == null || note.isBlank()
                ? "Status changed to " + status.name() + "."
                : note.trim();

        supportMessageRepository.save(SupportMessage.builder()
                .ticket(ticket)
                .senderRole(SenderRole.ADMIN)
                .senderUser(findAdmin(adminEmail))
                .text(text)
                .status(status)
                .build());

        supportTicketRepository.save(ticket);
    }

    /** How many tickets are not RESOLVED, APPROVED or REJECTED. Drives the sidebar badge. */
    @Transactional(readOnly = true)
    public long countOpen() {
        return supportTicketRepository.countByStatusIn(OPEN_STATUSES);
    }

    private SupportTicket load(Long ticketId) {
        return supportTicketRepository.findById(ticketId)
                .orElseThrow(TicketNotFoundException::new);
    }

    /**
     * The admin account behind the signed-in session, so the reply has a name on
     * it. Null when the session's username is not an admin row in the database -
     * the reply is still recorded, just without a name.
     */
    private User findAdmin(String adminEmail) {
        if (adminEmail == null || adminEmail.isBlank()) {
            return null;
        }
        return userRepository.findByEmailIgnoreCaseAndRole(adminEmail.trim(), Role.ADMIN)
                .orElse(null);
    }
}
