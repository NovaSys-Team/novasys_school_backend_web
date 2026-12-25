package com.novasys.school.parent.controller;

import com.novasys.school.auth.service.JwtService;
import com.novasys.school.entity.Student;
import com.novasys.school.entity.User;
import com.novasys.school.entity.enums.Role;
import com.novasys.school.repository.StudentRepository;
import com.novasys.school.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * /api/parent/students: a parent manages their own children and nobody else's.
 *
 * <p>The signing secret is set here so a real token can be built for each role.
 */
@SpringBootTest(properties = "novasys.jwt.secret=" + ParentStudentControllerTests.TEST_SECRET)
@Transactional
class ParentStudentControllerTests {

    static final String TEST_SECRET = "made-up-test-secret-0123456789-abcdefghij";

    private static final String PASSWORD = "made-up-pass-1";
    private static final String URL = "/api/parent/students";

    @Autowired private WebApplicationContext context;
    @Autowired private UserRepository userRepository;
    @Autowired private StudentRepository studentRepository;
    @Autowired private PasswordEncoder passwordEncoder;
    @Autowired private JwtService jwtService;

    private MockMvc mockMvc;
    private User parent;
    private String parentToken;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        parent = saveUser("first.parent@example.com", Role.PARENT);
        parentToken = jwtService.createToken(parent).token();
    }

    // --- create ---

    @Test
    void aParentCanAddAChild() throws Exception {
        mockMvc.perform(post(URL)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + parentToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body("Sanuli Perera", 5, "Peanut allergy")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.success", is(true)))
                .andExpect(jsonPath("$.message", is("Child added.")))
                .andExpect(jsonPath("$.data.id").exists())
                .andExpect(jsonPath("$.data.fullName", is("Sanuli Perera")))
                .andExpect(jsonPath("$.data.school", is("Visakha")))
                .andExpect(jsonPath("$.data.grade", is(5)))
                .andExpect(jsonPath("$.data.pickupAddress", is("42 Lake Drive")))
                .andExpect(jsonPath("$.data.pickupLatitude", is(6.90616)))
                .andExpect(jsonPath("$.data.pickupLongitude", is(79.90425)))
                .andExpect(jsonPath("$.data.dropoffAddress", is("Visakha main gate")))
                .andExpect(jsonPath("$.data.healthNote", is("Peanut allergy")))
                .andExpect(jsonPath("$.data.active", is(true)));
    }

    @Test
    void theGradeIsStoredAsBareDigits() throws Exception {
        long id = createChild("Sanuli Perera", 5);

        assertThat(studentRepository.findById(id).orElseThrow().getGrade()).isEqualTo("5");
    }

    @Test
    void theChildIsOwnedByTheParentInTheTokenNotTheRequestBody() throws Exception {
        User otherParent = saveUser("other.parent@example.com", Role.PARENT);

        // The body carries another parent's id. It must be ignored.
        mockMvc.perform(post(URL)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + parentToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"fullName":"Sanuli Perera","school":"Visakha","grade":5,
                                 "pickupAddress":"42 Lake Drive","pickupLatitude":6.90616,"pickupLongitude":79.90425,
                                 "dropoffAddress":"Visakha main gate","dropoffLatitude":6.89535,"dropoffLongitude":79.85631,
                                 "parentId":%d,"parent":{"id":%d}}
                                """.formatted(otherParent.getId(), otherParent.getId())))
                .andExpect(status().isCreated());

        assertThat(studentRepository.findByParentId(otherParent.getId())).isEmpty();
        assertThat(studentRepository.findByParentId(parent.getId())).hasSize(1);
    }

    @Test
    void aBlankHealthNoteIsStoredAsNothing() throws Exception {
        mockMvc.perform(post(URL)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + parentToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body("Sanuli Perera", 5, "   ")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.healthNote", is(nullValue())));
    }

    // --- list ---

    @Test
    void theListReturnsOnlyMyChildren() throws Exception {
        createChild("Sanuli Perera", 5);
        createChild("Kavin Perera", 2);
        childOf(saveUser("other.parent@example.com", Role.PARENT), "Someone Else");

        mockMvc.perform(get(URL).header(HttpHeaders.AUTHORIZATION, "Bearer " + parentToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success", is(true)))
                .andExpect(jsonPath("$.data", hasSize(2)))
                .andExpect(jsonPath("$.data[0].fullName", is("Sanuli Perera")))
                .andExpect(jsonPath("$.data[1].fullName", is("Kavin Perera")));
    }

    @Test
    void aParentWithNoChildrenGetsAnEmptyList() throws Exception {
        mockMvc.perform(get(URL).header(HttpHeaders.AUTHORIZATION, "Bearer " + parentToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data", hasSize(0)));
    }

    // --- read one ---

    @Test
    void aParentCanReadOneOfTheirOwnChildren() throws Exception {
        long id = createChild("Sanuli Perera", 5);

        mockMvc.perform(get(URL + "/" + id).header(HttpHeaders.AUTHORIZATION, "Bearer " + parentToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.id", is((int) id)))
                .andExpect(jsonPath("$.data.fullName", is("Sanuli Perera")));
    }

    @Test
    void anotherParentsChildIsNotFoundNotForbidden() throws Exception {
        Student theirs = childOf(saveUser("other.parent@example.com", Role.PARENT), "Someone Else");

        mockMvc.perform(get(URL + "/" + theirs.getId())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + parentToken))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.success", is(false)))
                .andExpect(jsonPath("$.message", is("That child was not found.")));
    }

    @Test
    void aChildIdThatDoesNotExistIsAlsoNotFound() throws Exception {
        mockMvc.perform(get(URL + "/999999").header(HttpHeaders.AUTHORIZATION, "Bearer " + parentToken))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.message", is("That child was not found.")));
    }

    // --- update ---

    @Test
    void aParentCanEditTheirOwnChild() throws Exception {
        long id = createChild("Sanuli Perera", 5);

        mockMvc.perform(put(URL + "/" + id)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + parentToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body("Sanuli Perera Jr", 6, "Asthma, carries inhaler")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.message", is("Child updated.")))
                .andExpect(jsonPath("$.data.id", is((int) id)))
                .andExpect(jsonPath("$.data.fullName", is("Sanuli Perera Jr")))
                .andExpect(jsonPath("$.data.grade", is(6)))
                .andExpect(jsonPath("$.data.healthNote", is("Asthma, carries inhaler")));

        Student saved = studentRepository.findById(id).orElseThrow();
        assertThat(saved.getFullName()).isEqualTo("Sanuli Perera Jr");
        assertThat(saved.getGrade()).isEqualTo("6");
        assertThat(saved.getHealthNote()).isEqualTo("Asthma, carries inhaler");
    }

    @Test
    void anotherParentsChildCannotBeEdited() throws Exception {
        Student theirs = childOf(saveUser("other.parent@example.com", Role.PARENT), "Someone Else");

        mockMvc.perform(put(URL + "/" + theirs.getId())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + parentToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body("Renamed", 7, null)))
                .andExpect(status().isNotFound());

        assertThat(studentRepository.findById(theirs.getId()).orElseThrow().getFullName())
                .isEqualTo("Someone Else");
    }

    // --- delete ---

    @Test
    void deleteMakesTheChildInactiveButKeepsTheRow() throws Exception {
        long id = createChild("Sanuli Perera", 5);

        mockMvc.perform(delete(URL + "/" + id).header(HttpHeaders.AUTHORIZATION, "Bearer " + parentToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success", is(true)))
                .andExpect(jsonPath("$.message", is("Child removed.")));

        // The row is still there, so route stops and invoice lines still read.
        Optional<Student> row = studentRepository.findById(id);
        assertThat(row).isPresent();
        assertThat(row.orElseThrow().getActive()).isFalse();
        assertThat(row.orElseThrow().isOnService()).isFalse();

        // But the parent no longer sees it.
        mockMvc.perform(get(URL).header(HttpHeaders.AUTHORIZATION, "Bearer " + parentToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data", hasSize(0)));

        mockMvc.perform(get(URL + "/" + id).header(HttpHeaders.AUTHORIZATION, "Bearer " + parentToken))
                .andExpect(status().isNotFound());
    }

    @Test
    void aRemovedChildCannotBeDeletedOrEditedAgain() throws Exception {
        long id = createChild("Sanuli Perera", 5);
        mockMvc.perform(delete(URL + "/" + id).header(HttpHeaders.AUTHORIZATION, "Bearer " + parentToken))
                .andExpect(status().isOk());

        mockMvc.perform(delete(URL + "/" + id).header(HttpHeaders.AUTHORIZATION, "Bearer " + parentToken))
                .andExpect(status().isNotFound());
        mockMvc.perform(put(URL + "/" + id)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + parentToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body("Back again", 5, null)))
                .andExpect(status().isNotFound());
    }

    @Test
    void anotherParentsChildCannotBeDeleted() throws Exception {
        Student theirs = childOf(saveUser("other.parent@example.com", Role.PARENT), "Someone Else");

        mockMvc.perform(delete(URL + "/" + theirs.getId())
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + parentToken))
                .andExpect(status().isNotFound());

        assertThat(studentRepository.findById(theirs.getId()).orElseThrow().isOnService()).isTrue();
    }

    // --- validation ---

    @Test
    void gradeZeroIsRejected() throws Exception {
        postExpectingBadRequest(body("Sanuli Perera", 0, null))
                .andExpect(jsonPath("$.message", containsString("Grade must be between 1 and 13")));
    }

    @Test
    void gradeFourteenIsRejected() throws Exception {
        postExpectingBadRequest(body("Sanuli Perera", 14, null))
                .andExpect(jsonPath("$.message", containsString("Grade must be between 1 and 13")));
    }

    @Test
    void aGradeLabelInsteadOfANumberIsRejected() throws Exception {
        postExpectingBadRequest("""
                {"fullName":"Sanuli Perera","school":"Visakha","grade":"Grade 5",
                 "pickupAddress":"42 Lake Drive","pickupLatitude":6.90616,"pickupLongitude":79.90425,
                 "dropoffAddress":"Visakha main gate","dropoffLatitude":6.89535,"dropoffLongitude":79.85631}
                """)
                .andExpect(jsonPath("$.success", is(false)));
    }

    @Test
    void missingFieldsAreRejectedWithAMessagePerField() throws Exception {
        postExpectingBadRequest("{}")
                .andExpect(jsonPath("$.message", containsString("Full name is required")))
                .andExpect(jsonPath("$.message", containsString("School is required")))
                .andExpect(jsonPath("$.message", containsString("Grade is required")))
                .andExpect(jsonPath("$.message", containsString("Pickup address is required")))
                .andExpect(jsonPath("$.message", containsString("Pickup latitude is required")))
                .andExpect(jsonPath("$.message", containsString("Pickup longitude is required")))
                .andExpect(jsonPath("$.message", containsString("Drop-off address is required")))
                .andExpect(jsonPath("$.message", containsString("Drop-off latitude is required")))
                .andExpect(jsonPath("$.message", containsString("Drop-off longitude is required")));
    }

    @Test
    void aBlankNameIsRejected() throws Exception {
        postExpectingBadRequest(body("   ", 5, null))
                .andExpect(jsonPath("$.message", containsString("Full name is required")));
    }

    @Test
    void aNameLongerThanTheColumnIsRejected() throws Exception {
        postExpectingBadRequest(body("N".repeat(161), 5, null))
                .andExpect(jsonPath("$.message", containsString("Full name must be at most 160 characters")));
    }

    @Test
    void aHealthNoteLongerThanTheColumnIsRejected() throws Exception {
        postExpectingBadRequest(body("Sanuli Perera", 5, "H".repeat(501)))
                .andExpect(jsonPath("$.message", containsString("Health note must be at most 500 characters")));
    }

    @Test
    void aHealthNoteExactlyAtTheLimitIsAccepted() throws Exception {
        mockMvc.perform(post(URL)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + parentToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body("Sanuli Perera", 5, "H".repeat(500))))
                .andExpect(status().isCreated());
    }

    @Test
    void anImpossibleLatitudeIsRejected() throws Exception {
        postExpectingBadRequest("""
                {"fullName":"Sanuli Perera","school":"Visakha","grade":5,
                 "pickupAddress":"42 Lake Drive","pickupLatitude":91.0,"pickupLongitude":79.90425,
                 "dropoffAddress":"Visakha main gate","dropoffLatitude":6.89535,"dropoffLongitude":79.85631}
                """)
                .andExpect(jsonPath("$.message", containsString("Pickup latitude must be between -90 and 90")));
    }

    @Test
    void anEmptyBodyIsRejected() throws Exception {
        mockMvc.perform(post(URL)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + parentToken)
                        .contentType(MediaType.APPLICATION_JSON))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success", is(false)))
                .andExpect(jsonPath("$.message", containsString("Request body is missing")));
    }

    @Test
    void aFailedCreateSavesNothing() throws Exception {
        postExpectingBadRequest(body("Sanuli Perera", 99, null));

        assertThat(studentRepository.findByParentId(parent.getId())).isEmpty();
    }

    // --- security ---

    @Test
    void noTokenIsA401OnEveryEndpoint() throws Exception {
        mockMvc.perform(get(URL)).andExpect(status().isUnauthorized());
        mockMvc.perform(get(URL + "/1")).andExpect(status().isUnauthorized());
        mockMvc.perform(post(URL).contentType(MediaType.APPLICATION_JSON).content(body("A", 5, null)))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(put(URL + "/1").contentType(MediaType.APPLICATION_JSON).content(body("A", 5, null)))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(delete(URL + "/1")).andExpect(status().isUnauthorized());
    }

    @Test
    void aDriverTokenIsA403OnEveryEndpoint() throws Exception {
        String driverToken = jwtService.createToken(saveUser("a.driver@example.com", Role.DRIVER)).token();

        mockMvc.perform(get(URL).header(HttpHeaders.AUTHORIZATION, "Bearer " + driverToken))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.message", is("This endpoint is only for parent accounts.")));
        mockMvc.perform(get(URL + "/1").header(HttpHeaders.AUTHORIZATION, "Bearer " + driverToken))
                .andExpect(status().isForbidden());
        mockMvc.perform(post(URL)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + driverToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body("Sanuli Perera", 5, null)))
                .andExpect(status().isForbidden());
        mockMvc.perform(put(URL + "/1")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + driverToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body("Sanuli Perera", 5, null)))
                .andExpect(status().isForbidden());
        mockMvc.perform(delete(URL + "/1").header(HttpHeaders.AUTHORIZATION, "Bearer " + driverToken))
                .andExpect(status().isForbidden());
    }

    @Test
    void aDriverTokenCannotReachAnotherPersonsChild() throws Exception {
        long id = createChild("Sanuli Perera", 5);
        String driverToken = jwtService.createToken(saveUser("a.driver@example.com", Role.DRIVER)).token();

        mockMvc.perform(get(URL + "/" + id).header(HttpHeaders.AUTHORIZATION, "Bearer " + driverToken))
                .andExpect(status().isForbidden());
    }

    // --- helpers ---

    private ResultActions postExpectingBadRequest(String json) throws Exception {
        return mockMvc.perform(post(URL)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + parentToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(json))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success", is(false)));
    }

    /** Adds a child through the API and returns its id. */
    private long createChild(String name, int grade) throws Exception {
        mockMvc.perform(post(URL)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + parentToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body(name, grade, null)))
                .andExpect(status().isCreated());

        List<Student> mine = studentRepository.findByParentId(parent.getId());
        return mine.stream()
                .filter(s -> name.equals(s.getFullName()))
                .findFirst()
                .orElseThrow()
                .getId();
    }

    /** Writes a child straight to the database for another parent. */
    private Student childOf(User owner, String name) {
        return studentRepository.saveAndFlush(Student.builder()
                .parent(owner)
                .fullName(name)
                .school("Royal")
                .grade("3")
                .pickupAddress("18 Nawala Road")
                .pickupLatitude(6.89542)
                .pickupLongitude(79.88764)
                .dropoffAddress("Royal main gate")
                .dropoffLatitude(6.90573)
                .dropoffLongitude(79.86198)
                .active(true)
                .build());
    }

    private static String body(String fullName, int grade, String healthNote) {
        String note = healthNote == null ? "" : ",\"healthNote\":\"" + healthNote + "\"";
        return """
                {"fullName":"%s","school":"Visakha","grade":%d,
                 "pickupAddress":"42 Lake Drive","pickupLatitude":6.90616,"pickupLongitude":79.90425,
                 "dropoffAddress":"Visakha main gate","dropoffLatitude":6.89535,"dropoffLongitude":79.85631%s}
                """.formatted(fullName, grade, note);
    }

    private User saveUser(String email, Role role) {
        return userRepository.saveAndFlush(User.builder()
                .email(email)
                .password(passwordEncoder.encode(PASSWORD))
                .fullName("Test " + role)
                .phone("+94770000001")
                .role(role)
                .build());
    }
}
