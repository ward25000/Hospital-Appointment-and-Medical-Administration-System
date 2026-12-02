package com.ward.hospital.controller;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ward.hospital.domain.Role;
import com.ward.hospital.domain.Specialization;
import com.ward.hospital.domain.User;
import com.ward.hospital.repository.DoctorRepository;
import com.ward.hospital.repository.SpecializationRepository;
import com.ward.hospital.repository.UserRepository;
import com.ward.hospital.security.UserPrincipal;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
@DisplayName("Account invitation workflow integration tests")
class AccountInvitationIntegrationTest {

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private UserRepository userRepository;
    @Autowired
    private SpecializationRepository specializationRepository;
    @Autowired
    private DoctorRepository doctorRepository;
    @Autowired
    private ObjectMapper objectMapper;

    private User adminUser;
    private User patientUser;
    private Specialization specialization;

    @BeforeEach
    void setUp() {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        adminUser = userRepository.save(new User("invite-admin-" + suffix, "unused",
                "Администратор", Role.ADMIN));
        patientUser = userRepository.save(new User("invite-patient-" + suffix, "unused",
                "Пациент", Role.PATIENT));
        specialization = specializationRepository.save(new Specialization("Invite specialty " + suffix, null));
    }

    @Test
    @DisplayName("Administrator invitation creates a doctor account and linked profile")
    void doctorInvitationCreatesLinkedAccount() throws Exception {
        String inviteResponse = mockMvc.perform(post("/api/auth/invitations")
                        .with(user(principal(adminUser, Role.ADMIN))).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"role":"DOCTOR","firstName":"Анна","lastName":"Иванова",
                                 "specializationId":%d,"email":"anna-%s@example.com",
                                 "phone":"+7 700 000 00 00","office":"201"}
                                """.formatted(specialization.getId(), UUID.randomUUID().toString().substring(0, 8))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.role").value("DOCTOR"))
                .andReturn().getResponse().getContentAsString();
        JsonNode invitation = objectMapper.readTree(inviteResponse);
        String code = invitation.get("code").asText();

        String registrationResponse = mockMvc.perform(post("/api/auth/register/invited").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"role":"DOCTOR","invitationCode":"%s",
                                 "username":"doctor-%s","password":"Doctor123!"}
                                """.formatted(code, UUID.randomUUID().toString().substring(0, 8))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.role").value("DOCTOR"))
                .andExpect(jsonPath("$.doctorId").isNumber())
                .andReturn().getResponse().getContentAsString();

        JsonNode registeredUser = objectMapper.readTree(registrationResponse);
        var doctor = doctorRepository.findByUserId(registeredUser.get("id").asLong()).orElseThrow();
        assertThat(doctor.getFirstName()).isEqualTo("Анна");
        assertThat(doctor.getLastName()).isEqualTo("Иванова");
        assertThat(doctor.getSpecialization().getId()).isEqualTo(specialization.getId());
    }

    @Test
    @DisplayName("Invitations are role-bound and can only be used once")
    void invitationRoleIsBoundAndCodeIsSingleUse() throws Exception {
        String inviteResponse = mockMvc.perform(post("/api/auth/invitations")
                        .with(user(principal(adminUser, Role.ADMIN))).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"role":"RECEPTIONIST","fullName":"Регистратор"}
                                """))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        String code = objectMapper.readTree(inviteResponse).get("code").asText();

        String registration = """
                {"role":"RECEPTIONIST","invitationCode":"%s",
                 "username":"reception-%s","password":"Reception123!"}
                """.formatted(code, UUID.randomUUID().toString().substring(0, 8));
        mockMvc.perform(post("/api/auth/register/invited").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(registration.replace("\"RECEPTIONIST\"", "\"ADMIN\"")))
                .andExpect(status().isUnprocessableEntity());

        mockMvc.perform(post("/api/auth/register/invited").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content(registration))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.role").value("RECEPTIONIST"))
                .andExpect(jsonPath("$.fullName").value("Регистратор"));

        mockMvc.perform(post("/api/auth/register/invited").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON).content(registration))
                .andExpect(status().isUnprocessableEntity());
    }

    @Test
    @DisplayName("An administrator account can only be created with an administrator-issued invitation")
    void adminAccountRequiresInvitation() throws Exception {
        String inviteResponse = mockMvc.perform(post("/api/auth/invitations")
                        .with(user(principal(adminUser, Role.ADMIN))).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"role":"ADMIN","fullName":"Новый администратор"}
                                """))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        String code = objectMapper.readTree(inviteResponse).get("code").asText();

        mockMvc.perform(post("/api/auth/register/invited").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"role":"ADMIN","invitationCode":"%s",
                                 "username":"new-admin-%s","password":"Admin123!"}
                                """.formatted(code, UUID.randomUUID().toString().substring(0, 8))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.role").value("ADMIN"));
    }

    @Test
    @DisplayName("Only administrators can issue invitations")
    void nonAdminCannotIssueInvitation() throws Exception {
        mockMvc.perform(post("/api/auth/invitations")
                        .with(user(principal(patientUser, Role.PATIENT))).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"role":"ADMIN","fullName":"Новый администратор"}
                                """))
                .andExpect(status().isForbidden());
    }

    private UserPrincipal principal(User user, Role role) {
        return new UserPrincipal(user.getId(), user.getUsername(), "unused",
                user.getFullName(), role, null, null, true);
    }
}
