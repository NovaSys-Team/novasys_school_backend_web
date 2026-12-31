package com.novasys.school.support.service;

import com.novasys.school.entity.Student;
import com.novasys.school.entity.User;
import com.novasys.school.entity.enums.Role;
import com.novasys.school.repository.StudentRepository;
import com.novasys.school.repository.UserRepository;
import com.novasys.school.support.dto.AddMessageRequest;
import com.novasys.school.support.dto.CreateTicketRequest;
import com.novasys.school.support.dto.TicketMessageResponse;
import com.novasys.school.support.dto.TicketResponse;
import com.novasys.school.support.entity.SupportMessage;
import com.novasys.school.support.entity.SupportTicket;
import com.novasys.school.support.entity.enums.SenderRole;
import com.novasys.school.support.entity.enums.TicketKind;
import com.novasys.school.support.entity.enums.TicketRaiser;
import com.novasys.school.support.entity.enums.TicketStatus;
import com.novasys.school.support.exception.SupportException;
import com.novasys.school.support.exception.TicketNotFoundException;
import com.novasys.school.support.repository.SupportMessageRepository;
import com.novasys.school.support.repository.SupportTicketRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * Tickets raised by a parent or a driver.
 *
 * <p><b>One service for both roles.</b> The parent controller and the driver
 * controller call exactly these methods and differ only in the
 * {@link TicketRaiser} they pass, which comes from the security chain their
 * path sits behind. Nothing about support is duplicated per role.
 *
 * <p><b>The owner always comes from the token.</b> Every method takes the user id
 * that the JWT filter put on the request. A ticket that belongs to somebody else
 * is reported as not found, never as forbidden: a 403 would confirm the id is
 * real and let ids be probed one by one.
 */
@Service
public class SupportTicketService {

    /** The opening line both apps already show, so the timeline is never empty. */
    static final String OPENING_MESSAGE = "Submitted successfully. Awaiting admin review.";

    static final String ACCOUNT_NOT_FOUND = "Your account no longer exists. Please log in again.";
    static final String CHILD_NOT_FOUND = "That child was not found.";

    private final SupportTicketRepository supportTicketRepository;
    private final SupportMessageRepository supportMessageRepository;
    private final UserRepository userRepository;
    private final StudentRepository studentRepository;

    public SupportTicketService(SupportTicketRepository supportTicketRepository,
                                SupportMessageRepository supportMessageRepository,
                                UserRepository userRepository,
                                StudentRepository studentRepository) {
        this.supportTicketRepository = supportTicketRepository;
        this.supportMessageRepository = supportMessageRepository;
        this.userRepository = userRepository;
        this.studentRepository = studentRepository;
    }

    /** This person's own tickets, newest first, each with its whole timeline. */
    @Transactional(readOnly = true)
    public List<TicketResponse> list(Long userId) {
        return supportTicketRepository.findByRaisedByIdOrderByCreatedAtDescIdDesc(userId).stream()
                .map(this::toResponse)
                .toList();
    }

    /** One of this person's own tickets. Anybody else's is a 404. */
    @Transactional(readOnly = true)
    public TicketResponse get(Long userId, Long ticketId) {
        return toResponse(loadOwn(userId, ticketId));
    }

    /**
     * Opens a ticket and writes its opening SYSTEM message.
     *
     * <p>The ticket number is built from the row's own id, so it is unique
     * without a counter that two requests could read at the same time.
     */
    @Transactional
    public TicketResponse open(Long userId, TicketRaiser raisedByRole, CreateTicketRequest request) {
        User raisedBy = loadUser(userId, raisedByRole);
        checkFieldsBelongToRole(raisedByRole, request);

        SupportTicket ticket = SupportTicket.builder()
                .ticketNo(SupportTicket.newTicketNo())
                .raisedBy(raisedBy)
                .raisedByRole(raisedByRole)
                .kind(request.kind())
                .category(request.category())
                .topic(request.topic())
                .student(loadChild(userId, raisedByRole, request.studentId()))
                .serviceType(request.serviceType())
                .reason(request.reason())
                .subject(request.subject())
                .description(request.description())
                .reference(request.reference())
                .attachmentName(request.attachmentName())
                .status(TicketStatus.PENDING)
                .build();

        // The number is built from the row's own id, and the id only exists once
        // the row is inserted. So: insert it with the placeholder number it was
        // built with, then replace that with the real number. Both statements run
        // in this one transaction, so no reader ever sees the placeholder.
        SupportTicket saved = supportTicketRepository.saveAndFlush(ticket);
        saved.setTicketNo(buildTicketNo(raisedByRole, saved.getId()));

        saved.addMessage(SupportMessage.builder()
                .ticket(saved)
                .senderRole(SenderRole.SYSTEM)
                .senderUser(null)
                .text(OPENING_MESSAGE)
                .status(TicketStatus.PENDING)
                .build());

        return toResponse(supportTicketRepository.saveAndFlush(saved));
    }

    /** Adds one message to a ticket this person owns. Anybody else's is a 404. */
    @Transactional
    public TicketMessageResponse addMessage(Long userId, TicketRaiser raisedByRole, Long ticketId,
                                            AddMessageRequest request) {
        SupportTicket ticket = loadOwn(userId, ticketId);

        SupportMessage message = SupportMessage.builder()
                .ticket(ticket)
                .senderRole(senderRoleOf(raisedByRole))
                .senderUser(ticket.getRaisedBy())
                .text(request.text())
                .status(null)   // an ordinary reply changes nothing
                .build();

        return TicketMessageResponse.from(supportMessageRepository.saveAndFlush(message));
    }

    // ---------- helpers ----------

    /** {@code T-0042} for a parent, {@code DS-0042} for a driver. */
    static String buildTicketNo(TicketRaiser raisedByRole, Long id) {
        String prefix = raisedByRole == TicketRaiser.DRIVER ? "DS" : "T";
        return String.format("%s-%04d", prefix, id);
    }

    private static SenderRole senderRoleOf(TicketRaiser raisedByRole) {
        return raisedByRole == TicketRaiser.DRIVER ? SenderRole.DRIVER : SenderRole.PARENT;
    }

    /** One ticket of this person's, or 404 whether it is missing or somebody else's. */
    private SupportTicket loadOwn(Long userId, Long ticketId) {
        return supportTicketRepository.findByIdAndRaisedById(ticketId, userId)
                .orElseThrow(TicketNotFoundException::new);
    }

    /**
     * The account itself. The token proves the role, but the account can have
     * been deleted or changed since the token was issued, so it is checked again.
     */
    private User loadUser(Long userId, TicketRaiser raisedByRole) {
        Role expected = raisedByRole == TicketRaiser.DRIVER ? Role.DRIVER : Role.PARENT;
        return userRepository.findById(userId)
                .filter(user -> user.getRole() == expected)
                .orElseThrow(() -> new SupportException(ACCOUNT_NOT_FOUND, HttpStatus.UNAUTHORIZED));
    }

    /**
     * The child a parent attached, which must be their own and still on the
     * service. Another parent's child is reported as not found, exactly as the
     * parent/student API reports it.
     */
    private Student loadChild(Long userId, TicketRaiser raisedByRole, Long studentId) {
        if (studentId == null) {
            return null;
        }
        if (raisedByRole != TicketRaiser.PARENT) {
            throw new SupportException("Only a parent ticket can be about a child.",
                    HttpStatus.BAD_REQUEST);
        }
        return studentRepository.findByIdAndParentId(studentId, userId)
                .filter(Student::isOnService)
                .orElseThrow(() -> new SupportException(CHILD_NOT_FOUND, HttpStatus.NOT_FOUND));
    }

    /**
     * Refuses a field that belongs to the other role, rather than silently
     * dropping it.
     *
     * <p>Only three fields are role-scoped: a parent ticket is described by a
     * {@code category}, a driver ticket by a {@code topic}, and only a parent
     * ticket can be about a child. {@code reference}, {@code attachmentName},
     * {@code serviceType} and {@code reason} are open to both roles on purpose -
     * a driver can reasonably cite an invoice or ask for a route change, even
     * though today's driver app has no form for it.
     *
     * <p>The one kind that is refused is a parent raising a PAYOUT_ISSUE: a
     * payout is money NovaSys pays a driver, so a parent cannot have one. A
     * driver may raise a PAYMENT_ISSUE, because the driver app's own
     * {@code DriverTicketKind} offers it.
     */
    private static void checkFieldsBelongToRole(TicketRaiser raisedByRole, CreateTicketRequest request) {
        if (raisedByRole == TicketRaiser.PARENT) {
            reject(request.category() == null, "Category is required on a parent ticket.");
            reject(request.topic() != null, "Topic belongs to a driver ticket.");
            reject(request.kind() == TicketKind.PAYOUT_ISSUE,
                    "A parent cannot raise a payout issue.");
        } else {
            reject(request.topic() == null, "Topic is required on a driver ticket.");
            reject(request.category() != null, "Category belongs to a parent ticket.");
            reject(request.studentId() != null, "A driver ticket cannot be about a child.");
        }

        // The Dart forms ask for a reason as soon as a service change is chosen,
        // and have nowhere to put a reason without one.
        reject(request.serviceType() != null && request.reason() == null,
                "A reason is required when a service change is requested.");
        reject(request.serviceType() == null && request.reason() != null,
                "A reason only belongs to a service change request.");
    }

    private static void reject(boolean broken, String message) {
        if (broken) {
            throw new SupportException(message, HttpStatus.BAD_REQUEST);
        }
    }

    /** Maps a ticket and its timeline. Called inside the transaction: the links are lazy. */
    private TicketResponse toResponse(SupportTicket ticket) {
        List<TicketMessageResponse> updates =
                supportMessageRepository.findByTicketIdOrderBySentAtAscIdAsc(ticket.getId()).stream()
                        .map(TicketMessageResponse::from)
                        .toList();
        return TicketResponse.from(ticket, updates);
    }
}
