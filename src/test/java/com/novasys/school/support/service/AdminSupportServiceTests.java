package com.novasys.school.support.service;

import com.novasys.school.entity.User;
import com.novasys.school.entity.enums.Role;
import com.novasys.school.repository.UserRepository;
import com.novasys.school.support.dto.AdminSupport;
import com.novasys.school.support.dto.AdminTicket;
import com.novasys.school.support.dto.CreateTicketRequest;
import com.novasys.school.support.dto.TicketResponse;
import com.novasys.school.support.entity.enums.SenderRole;
import com.novasys.school.support.entity.enums.TicketCategory;
import com.novasys.school.support.entity.enums.TicketKind;
import com.novasys.school.support.entity.enums.TicketRaiser;
import com.novasys.school.support.entity.enums.TicketStatus;
import com.novasys.school.support.entity.enums.TicketTopic;
import com.novasys.school.support.exception.TicketNotFoundException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.annotation.Transactional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * What the admin console does to a ticket: reply to it, move it along, and count
 * what is still open for the sidebar badge.
 */
@SpringBootTest
@Transactional
class AdminSupportServiceTests {

    private static final String PASSWORD = "made-up-pass-1";
    private static final String ADMIN_EMAIL = "support.admin@example.com";

    @Autowired private SupportTicketService supportTicketService;
    @Autowired private AdminSupportService adminSupportService;
    @Autowired private UserRepository userRepository;
    @Autowired private PasswordEncoder passwordEncoder;

    private User parent;
    private User driver;

    @BeforeEach
    void setUp() {
        parent = saveUser("admin.support.parent@example.com", Role.PARENT);
        driver = saveUser("admin.support.driver@example.com", Role.DRIVER);
        saveUser(ADMIN_EMAIL, Role.ADMIN);
    }

    @Test
    void anAdminReplyAppearsInTheTimelineAndChangesNoStatus() {
        TicketResponse ticket = openParentTicket();

        adminSupportService.reply(ticket.id(), ADMIN_EMAIL, "  We are checking with the driver now.  ");

        AdminTicket seen = adminSupportService.get(ticket.id());
        assertThat(seen.messages()).hasSize(2);

        AdminTicket.Message reply = seen.messages().get(1);
        assertThat(reply.senderRole()).isEqualTo(SenderRole.ADMIN);
        assertThat(reply.senderName()).isEqualTo("Test ADMIN");
        assertThat(reply.text()).isEqualTo("We are checking with the driver now.");
        // A reply on its own is not a decision, so it carries no status...
        assertThat(reply.status()).isNull();
        // ...and the ticket has not moved.
        assertThat(seen.status()).isEqualTo(TicketStatus.PENDING);
    }

    @Test
    void aStatusChangeIsRecordedAsAMessageThatCarriesTheNewStatus() {
        TicketResponse ticket = openParentTicket();

        adminSupportService.changeStatus(ticket.id(), TicketStatus.IN_PROGRESS, ADMIN_EMAIL,
                "Picked this up, talking to the driver.");

        AdminTicket seen = adminSupportService.get(ticket.id());
        assertThat(seen.status()).isEqualTo(TicketStatus.IN_PROGRESS);
        assertThat(seen.messages()).hasSize(2);
        assertThat(seen.messages().get(1).status()).isEqualTo(TicketStatus.IN_PROGRESS);
        assertThat(seen.messages().get(1).text()).isEqualTo("Picked this up, talking to the driver.");

        // The ticket column and the last status-carrying message always agree,
        // which is what lets the Flutter model read updates.last.status.
        assertThat(seen.messages().get(seen.messages().size() - 1).status()).isEqualTo(seen.status());
    }

    @Test
    void aStatusChangeWithNoNoteStillWritesALineOfItsOwn() {
        TicketResponse ticket = openParentTicket();

        adminSupportService.changeStatus(ticket.id(), TicketStatus.RESOLVED, ADMIN_EMAIL, "   ");

        AdminTicket seen = adminSupportService.get(ticket.id());
        assertThat(seen.messages()).hasSize(2);
        assertThat(seen.messages().get(1).text()).isEqualTo("Status changed to RESOLVED.");
        assertThat(seen.messages().get(1).status()).isEqualTo(TicketStatus.RESOLVED);
    }

    @Test
    void theAdminListShowsBothRolesAndFiltersByStatusAndRole() {
        TicketResponse parentTicket = openParentTicket();
        TicketResponse driverTicket = openDriverTicket();
        adminSupportService.changeStatus(driverTicket.id(), TicketStatus.RESOLVED, ADMIN_EMAIL, null);

        assertThat(adminSupportService.list(null, null).tickets())
                .extracting(AdminSupport.Row::ticketNo)
                .containsExactlyInAnyOrder(parentTicket.ticketNo(), driverTicket.ticketNo());

        assertThat(adminSupportService.list(TicketStatus.RESOLVED, null).tickets())
                .extracting(AdminSupport.Row::ticketNo)
                .containsExactly(driverTicket.ticketNo());

        assertThat(adminSupportService.list(null, TicketRaiser.PARENT).tickets())
                .extracting(AdminSupport.Row::ticketNo)
                .containsExactly(parentTicket.ticketNo());

        assertThat(adminSupportService.list(TicketStatus.PENDING, TicketRaiser.DRIVER).tickets())
                .isEmpty();
    }

    @Test
    void theOpenCountIgnoresResolvedApprovedAndRejected() {
        long before = adminSupportService.countOpen();

        TicketResponse first = openParentTicket();
        TicketResponse second = openDriverTicket();
        assertThat(adminSupportService.countOpen()).isEqualTo(before + 2);

        adminSupportService.changeStatus(first.id(), TicketStatus.IN_PROGRESS, ADMIN_EMAIL, null);
        assertThat(adminSupportService.countOpen()).isEqualTo(before + 2);

        adminSupportService.changeStatus(first.id(), TicketStatus.RESOLVED, ADMIN_EMAIL, null);
        adminSupportService.changeStatus(second.id(), TicketStatus.REJECTED, ADMIN_EMAIL, null);
        assertThat(adminSupportService.countOpen()).isEqualTo(before);
    }

    @Test
    void aTicketThatDoesNotExistIsNotFound() {
        assertThatThrownBy(() -> adminSupportService.get(999_999L))
                .isInstanceOf(TicketNotFoundException.class);
    }

    // ---------- seeding ----------

    private TicketResponse openParentTicket() {
        return supportTicketService.open(parent.getId(), TicketRaiser.PARENT,
                new CreateTicketRequest(TicketKind.COMPLAINT, TicketCategory.DRIVER, null, null, null,
                        null, "Bus was late", "The van did not arrive this morning at all.",
                        null, null));
    }

    private TicketResponse openDriverTicket() {
        return supportTicketService.open(driver.getId(), TicketRaiser.DRIVER,
                new CreateTicketRequest(TicketKind.PAYOUT_ISSUE, null, TicketTopic.PAYOUTS, null, null,
                        null, "Payout missing", "My October payout has not reached my account yet.",
                        "PO-2026-10-07", null));
    }

    private User saveUser(String email, Role role) {
        return userRepository.saveAndFlush(User.builder()
                .email(email)
                .password(passwordEncoder.encode(PASSWORD))
                .fullName("Test " + role)
                .phone("+94770000000")
                .role(role)
                .build());
    }
}
