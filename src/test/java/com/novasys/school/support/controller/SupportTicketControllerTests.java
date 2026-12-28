package com.novasys.school.support.controller;

import com.novasys.school.auth.service.JwtService;
import com.novasys.school.entity.Student;
import com.novasys.school.entity.User;
import com.novasys.school.entity.enums.Role;
import com.novasys.school.repository.StudentRepository;
import com.novasys.school.repository.UserRepository;
import com.novasys.school.support.dto.CreateTicketRequest;
import com.novasys.school.support.dto.TicketResponse;
import com.novasys.school.support.entity.enums.TicketKind;
import com.novasys.school.support.entity.enums.TicketRaiser;
import com.novasys.school.support.service.SupportTicketService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.notNullValue;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * The parent and driver support APIs over real HTTP: who may call them, what the
 * validation refuses, and that one person can never read or write another
 * person's ticket.
 *
 * <p>Set up like {@code ParentPaymentControllerTests}: a full Spring context with
 * a made-up signing secret, MockMvc over the web application context with Spring
 * Security applied, and real rows saved through the repositories.
 */
@SpringBootTest(properties = "novasys.jwt.secret=" + SupportTicketControllerTests.TEST_SECRET)
@Transactional
class SupportTicketControllerTests {

    static final String TEST_SECRET = "made-up-test-secret-0123456789-abcdefghij";

    private static final String PASSWORD = "made-up-pass-1";
    private static final String PARENT_TICKETS = "/api/parent/support/tickets";
    private static final String DRIVER_TICKETS = "/api/driver/support/tickets";

    /** A complaint from a parent, with nothing optional filled in. */
    private static final String PARENT_BODY = """
            {"kind":"COMPLAINT","category":"DRIVER","subject":"Bus was late",
             "description":"The van did not arrive this morning at all."}
            """;

    /** A payout problem from a driver. */
    private static final String DRIVER_BODY = """
            {"kind":"PAYOUT_ISSUE","topic":"PAYOUTS","subject":"Payout missing",
             "description":"My October payout has not reached my account yet.",
             "reference":"PO-2026-10-07"}
            """;

    @Autowired private WebApplicationContext context;
    @Autowired private UserRepository userRepository;
    @Autowired private StudentRepository studentRepository;
    @Autowired private SupportTicketService supportTicketService;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private JwtService jwtService;

    private MockMvc mockMvc;
    private User parent;
    private User driver;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        parent = saveUser("support.parent@example.com", Role.PARENT);
        driver = saveUser("support.driver@example.com", Role.DRIVER);
    }

    // ---------- 1. the security chains ----------

    @Test
    void theParentSupportApiNeedsATokenAtAll() throws Exception {
        mockMvc.perform(get(PARENT_TICKETS))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.success", is(false)));
    }

    @Test
    void aDriverTokenCannotReachTheParentSupportApi() throws Exception {
        mockMvc.perform(get(PARENT_TICKETS).header(HttpHeaders.AUTHORIZATION, bearer(driver)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message", is("This endpoint is only for parent accounts.")));
    }

    @Test
    void aParentTokenCannotReachTheDriverSupportApi() throws Exception {
        mockMvc.perform(get(DRIVER_TICKETS).header(HttpHeaders.AUTHORIZATION, bearer(parent)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message", is("This endpoint is only for driver accounts.")));
    }

    // ---------- 2. opening a ticket ----------

    @Test
    void aParentCanOpenATicketAndItStartsWithOneSystemMessage() throws Exception {
        mockMvc.perform(post(PARENT_TICKETS)
                        .header(HttpHeaders.AUTHORIZATION, bearer(parent))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(PARENT_BODY))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success", is(true)))
                .andExpect(jsonPath("$.data.ticketNo", containsString("T-")))
                .andExpect(jsonPath("$.data.raisedByRole", is("PARENT")))
                .andExpect(jsonPath("$.data.kind", is("COMPLAINT")))
                .andExpect(jsonPath("$.data.category", is("DRIVER")))
                .andExpect(jsonPath("$.data.topic").doesNotExist())
                .andExpect(jsonPath("$.data.status", is("PENDING")))
                .andExpect(jsonPath("$.data.createdAt", notNullValue()))
                .andExpect(jsonPath("$.data.updates.length()", is(1)))
                .andExpect(jsonPath("$.data.updates[0].senderRole", is("SYSTEM")))
                .andExpect(jsonPath("$.data.updates[0].senderName").doesNotExist())
                .andExpect(jsonPath("$.data.updates[0].status", is("PENDING")))
                .andExpect(jsonPath("$.data.updates[0].text",
                        is("Submitted successfully. Awaiting admin review.")));
    }

    @Test
    void aDriverCanOpenATicketAndItsNumberUsesTheDriverPrefix() throws Exception {
        mockMvc.perform(post(DRIVER_TICKETS)
                        .header(HttpHeaders.AUTHORIZATION, bearer(driver))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(DRIVER_BODY))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.ticketNo", containsString("DS-")))
                .andExpect(jsonPath("$.data.raisedByRole", is("DRIVER")))
                .andExpect(jsonPath("$.data.topic", is("PAYOUTS")))
                .andExpect(jsonPath("$.data.category").doesNotExist())
                .andExpect(jsonPath("$.data.reference", is("PO-2026-10-07")))
                .andExpect(jsonPath("$.data.updates.length()", is(1)));
    }

    /** Ticket numbers come from the row's own id, so they cannot repeat. */
    @Test
    void everyTicketGetsItsOwnNumber() {
        String first = open(parent, TicketRaiser.PARENT, parentRequest()).ticketNo();
        String second = open(parent, TicketRaiser.PARENT, parentRequest()).ticketNo();
        String third = open(driver, TicketRaiser.DRIVER, driverRequest()).ticketNo();

        assertThat(first).matches("T-\\d{4,}");
        assertThat(second).matches("T-\\d{4,}");
        assertThat(third).matches("DS-\\d{4,}");
        assertThat(java.util.Set.of(first, second, third)).hasSize(3);
    }

    // ---------- 3. listing only my own ----------

    @Test
    void aParentOnlySeesTheirOwnTickets() throws Exception {
        User otherParent = saveUser("other.parent@example.com", Role.PARENT);
        TicketResponse mine = open(parent, TicketRaiser.PARENT, parentRequest());
        open(otherParent, TicketRaiser.PARENT, parentRequest());
        open(driver, TicketRaiser.DRIVER, driverRequest());

        mockMvc.perform(get(PARENT_TICKETS).header(HttpHeaders.AUTHORIZATION, bearer(parent)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()", is(1)))
                .andExpect(jsonPath("$.data[0].ticketNo", is(mine.ticketNo())));
    }

    @Test
    void aDriverOnlySeesTheirOwnTickets() throws Exception {
        TicketResponse mine = open(driver, TicketRaiser.DRIVER, driverRequest());
        open(parent, TicketRaiser.PARENT, parentRequest());

        mockMvc.perform(get(DRIVER_TICKETS).header(HttpHeaders.AUTHORIZATION, bearer(driver)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()", is(1)))
                .andExpect(jsonPath("$.data[0].ticketNo", is(mine.ticketNo())));
    }

    /** Newest first, so the app shows the latest ticket at the top. */
    @Test
    void theListIsNewestFirst() throws Exception {
        open(parent, TicketRaiser.PARENT, parentRequest());
        TicketResponse newest = open(parent, TicketRaiser.PARENT, parentRequest());

        mockMvc.perform(get(PARENT_TICKETS).header(HttpHeaders.AUTHORIZATION, bearer(parent)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()", is(2)))
                .andExpect(jsonPath("$.data[0].ticketNo", is(newest.ticketNo())));
    }

    // ---------- 4. somebody else's ticket is a 404, never a 403 ----------

    @Test
    void readingAnotherParentsTicketLooksLikeAMissingTicket() throws Exception {
        User otherParent = saveUser("other.parent@example.com", Role.PARENT);
        TicketResponse theirs = open(otherParent, TicketRaiser.PARENT, parentRequest());

        mockMvc.perform(get(PARENT_TICKETS + "/" + theirs.id())
                        .header(HttpHeaders.AUTHORIZATION, bearer(parent)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.success", is(false)))
                .andExpect(jsonPath("$.message", is("That ticket was not found.")));
    }

    @Test
    void aDriverCannotReadAParentsTicketThroughTheDriverApi() throws Exception {
        TicketResponse parentTicket = open(parent, TicketRaiser.PARENT, parentRequest());

        mockMvc.perform(get(DRIVER_TICKETS + "/" + parentTicket.id())
                        .header(HttpHeaders.AUTHORIZATION, bearer(driver)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message", is("That ticket was not found.")));
    }

    @Test
    void aTicketThatDoesNotExistIsTheSameNotFoundAnswer() throws Exception {
        mockMvc.perform(get(PARENT_TICKETS + "/999999")
                        .header(HttpHeaders.AUTHORIZATION, bearer(parent)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message", is("That ticket was not found.")));
    }

    // ---------- 5. messages ----------

    @Test
    void aParentCanAddAMessageToTheirOwnTicket() throws Exception {
        TicketResponse mine = open(parent, TicketRaiser.PARENT, parentRequest());

        mockMvc.perform(post(PARENT_TICKETS + "/" + mine.id() + "/messages")
                        .header(HttpHeaders.AUTHORIZATION, bearer(parent))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"text\":\"  Any news on this please?  \"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.senderRole", is("PARENT")))
                .andExpect(jsonPath("$.data.senderName", is("Test PARENT")))
                .andExpect(jsonPath("$.data.text", is("Any news on this please?")))
                .andExpect(jsonPath("$.data.status").doesNotExist());

        // It is now on the timeline, after the opening SYSTEM line.
        mockMvc.perform(get(PARENT_TICKETS + "/" + mine.id())
                        .header(HttpHeaders.AUTHORIZATION, bearer(parent)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.updates.length()", is(2)))
                .andExpect(jsonPath("$.data.updates[1].senderRole", is("PARENT")))
                .andExpect(jsonPath("$.data.updates[1].text", is("Any news on this please?")))
                // The ticket's own status is untouched by an ordinary message.
                .andExpect(jsonPath("$.data.status", is("PENDING")));
    }

    @Test
    void aParentCannotAddAMessageToSomebodyElsesTicket() throws Exception {
        User otherParent = saveUser("other.parent@example.com", Role.PARENT);
        TicketResponse theirs = open(otherParent, TicketRaiser.PARENT, parentRequest());

        mockMvc.perform(post(PARENT_TICKETS + "/" + theirs.id() + "/messages")
                        .header(HttpHeaders.AUTHORIZATION, bearer(parent))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"text\":\"Let me in\"}"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message", is("That ticket was not found.")));

        // And nothing was written to their ticket.
        mockMvc.perform(get(PARENT_TICKETS + "/" + theirs.id())
                        .header(HttpHeaders.AUTHORIZATION, bearer(otherParent)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.updates.length()", is(1)));
    }

    @Test
    void anEmptyMessageIsRefused() throws Exception {
        TicketResponse mine = open(parent, TicketRaiser.PARENT, parentRequest());

        mockMvc.perform(post(PARENT_TICKETS + "/" + mine.id() + "/messages")
                        .header(HttpHeaders.AUTHORIZATION, bearer(parent))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"text\":\"   \"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message", is("text: Message is required")));
    }

    // ---------- 6. validation ----------

    @Test
    void aShortSubjectIsRefused() throws Exception {
        mockMvc.perform(post(PARENT_TICKETS)
                        .header(HttpHeaders.AUTHORIZATION, bearer(parent))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"kind":"COMPLAINT","category":"DRIVER","subject":"ab",
                                 "description":"The van did not arrive this morning at all."}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success", is(false)))
                .andExpect(jsonPath("$.message", is("subject: Subject must be 3 to 120 characters")));
    }

    /** Whitespace padding does not count, exactly as the Dart form's trim() does. */
    @Test
    void aSubjectThatIsOnlyPaddingIsRefused() throws Exception {
        mockMvc.perform(post(PARENT_TICKETS)
                        .header(HttpHeaders.AUTHORIZATION, bearer(parent))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"kind":"COMPLAINT","category":"DRIVER","subject":"  a  ",
                                 "description":"The van did not arrive this morning at all."}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message", is("subject: Subject must be 3 to 120 characters")));
    }

    @Test
    void aShortDescriptionIsRefused() throws Exception {
        mockMvc.perform(post(PARENT_TICKETS)
                        .header(HttpHeaders.AUTHORIZATION, bearer(parent))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"kind":"COMPLAINT","category":"DRIVER","subject":"Bus was late",
                                 "description":"too short"}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message",
                        is("description: Description must be 10 to 2000 characters")));
    }

    @Test
    void aServiceRequestWithoutAReasonIsRefused() throws Exception {
        mockMvc.perform(post(PARENT_TICKETS)
                        .header(HttpHeaders.AUTHORIZATION, bearer(parent))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"kind":"SERVICE_REQUEST","category":"PICKUP","serviceType":"TIME",
                                 "subject":"Later pickup","description":"Please move the pickup later."}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message",
                        is("A reason is required when a service change is requested.")));
    }

    @Test
    void aShortReasonIsRefused() throws Exception {
        mockMvc.perform(post(PARENT_TICKETS)
                        .header(HttpHeaders.AUTHORIZATION, bearer(parent))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"kind":"SERVICE_REQUEST","category":"PICKUP","serviceType":"TIME",
                                 "reason":"why","subject":"Later pickup",
                                 "description":"Please move the pickup later."}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message", is("reason: Reason must be 5 to 1000 characters")));
    }

    @Test
    void aFieldThatBelongsToTheOtherRoleIsRefused() throws Exception {
        // A parent sending a driver's topic.
        mockMvc.perform(post(PARENT_TICKETS)
                        .header(HttpHeaders.AUTHORIZATION, bearer(parent))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"kind":"COMPLAINT","category":"DRIVER","topic":"PAYOUTS",
                                 "subject":"Bus was late",
                                 "description":"The van did not arrive this morning at all."}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message", is("Topic belongs to a driver ticket.")));

        // A driver sending a parent's category.
        mockMvc.perform(post(DRIVER_TICKETS)
                        .header(HttpHeaders.AUTHORIZATION, bearer(driver))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"kind":"PAYOUT_ISSUE","topic":"PAYOUTS","category":"PAYMENT",
                                 "subject":"Payout missing",
                                 "description":"My October payout has not arrived yet."}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message", is("Category belongs to a parent ticket.")));
    }

    /**
     * Only category, topic and the child are role-scoped. A parent citing an
     * invoice, and a driver reporting a payment problem, are both allowed -
     * the driver app's own kind list offers PAYMENT_ISSUE.
     */
    @Test
    void theFieldsThatAreNotRoleScopedAreAcceptedFromEitherRole() throws Exception {
        mockMvc.perform(post(PARENT_TICKETS)
                        .header(HttpHeaders.AUTHORIZATION, bearer(parent))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"kind":"PAYMENT_ISSUE","category":"PAYMENT",
                                 "reference":"INV-2026-10-0418","attachmentName":"receipt.png",
                                 "subject":"Charged twice",
                                 "description":"October was taken from my card two times."}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.reference", is("INV-2026-10-0418")))
                .andExpect(jsonPath("$.data.attachmentName", is("receipt.png")));

        mockMvc.perform(post(DRIVER_TICKETS)
                        .header(HttpHeaders.AUTHORIZATION, bearer(driver))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"kind":"PAYMENT_ISSUE","topic":"PAYMENTS",
                                 "subject":"Parent has not paid",
                                 "description":"One family has not paid for two months now."}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.kind", is("PAYMENT_ISSUE")));
    }

    /** A parent has no payout, so that kind is refused from the parent app. */
    @Test
    void aParentCannotRaiseAPayoutIssue() throws Exception {
        mockMvc.perform(post(PARENT_TICKETS)
                        .header(HttpHeaders.AUTHORIZATION, bearer(parent))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"kind":"PAYOUT_ISSUE","category":"PAYMENT","subject":"My payout",
                                 "description":"Where is my monthly payout from NovaSys?"}
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message", is("A parent cannot raise a payout issue.")));
    }

    // ---------- 7. a parent may only attach their own child ----------

    @Test
    void aParentCanAttachTheirOwnChild() throws Exception {
        Student mine = saveChild(parent, "Sanuli", true);

        mockMvc.perform(post(PARENT_TICKETS)
                        .header(HttpHeaders.AUTHORIZATION, bearer(parent))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(withChild(mine.getId())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.studentId", is(mine.getId().intValue())))
                .andExpect(jsonPath("$.data.studentName", is("Sanuli")));
    }

    @Test
    void aParentCannotAttachAnotherParentsChild() throws Exception {
        User otherParent = saveUser("other.parent@example.com", Role.PARENT);
        Student theirs = saveChild(otherParent, "Kavin", true);

        mockMvc.perform(post(PARENT_TICKETS)
                        .header(HttpHeaders.AUTHORIZATION, bearer(parent))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(withChild(theirs.getId())))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.success", is(false)))
                .andExpect(jsonPath("$.message", is("That child was not found.")));
    }

    @Test
    void aParentCannotAttachAChildTheyHaveRemoved() throws Exception {
        Student removed = saveChild(parent, "Sanuli", false);

        mockMvc.perform(post(PARENT_TICKETS)
                        .header(HttpHeaders.AUTHORIZATION, bearer(parent))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(withChild(removed.getId())))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message", is("That child was not found.")));
    }

    @Test
    void aDriverCannotAttachAChildAtAll() throws Exception {
        Student child = saveChild(parent, "Sanuli", true);

        mockMvc.perform(post(DRIVER_TICKETS)
                        .header(HttpHeaders.AUTHORIZATION, bearer(driver))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"kind":"PAYOUT_ISSUE","topic":"PAYOUTS","studentId":%d,
                                 "subject":"Payout missing",
                                 "description":"My October payout has not arrived yet."}
                                """.formatted(child.getId())))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message", is("A driver ticket cannot be about a child.")));
    }

    // ---------- seeding ----------

    private static String withChild(Long studentId) {
        return """
               {"kind":"COMPLAINT","category":"PICKUP","studentId":%d,"subject":"Missed pickup",
                "description":"My child was not picked up this morning at all."}
               """.formatted(studentId);
    }

    private static CreateTicketRequest parentRequest() {
        return new CreateTicketRequest(TicketKind.COMPLAINT,
                com.novasys.school.support.entity.enums.TicketCategory.DRIVER, null, null, null, null,
                "Bus was late", "The van did not arrive this morning at all.", null, null);
    }

    private static CreateTicketRequest driverRequest() {
        return new CreateTicketRequest(TicketKind.PAYOUT_ISSUE, null,
                com.novasys.school.support.entity.enums.TicketTopic.PAYOUTS, null, null, null,
                "Payout missing", "My October payout has not reached my account yet.",
                "PO-2026-10-07", null);
    }

    private TicketResponse open(User who, TicketRaiser role, CreateTicketRequest request) {
        return supportTicketService.open(who.getId(), role, request);
    }

    private Student saveChild(User owner, String name, boolean onService) {
        return studentRepository.saveAndFlush(Student.builder()
                .fullName(name)
                .school("Visakha Vidyalaya")
                .grade("6")
                .pickupLatitude(6.9271)
                .pickupLongitude(79.8612)
                .pickupAddress("Test pickup address")
                .dropoffLatitude(6.9846)
                .dropoffLongitude(79.8612)
                .dropoffAddress("Visakha Vidyalaya")
                .parent(owner)
                .active(onService)
                .build());
    }

    private String bearer(User user) {
        return "Bearer " + jwtService.createToken(user).token();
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
