package com.ward.hospital.controller;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.ward.hospital.domain.Role;
import com.ward.hospital.domain.User;
import com.ward.hospital.repository.UserRepository;
import com.ward.hospital.security.UserPrincipal;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
@DisplayName("Technical support workflow integration tests")
class SupportControllerIntegrationTest {

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private UserRepository userRepository;
    @Autowired
    private ObjectMapper objectMapper;

    private UserPrincipal admin;
    private UserPrincipal patient;
    private UserPrincipal doctor;

    @BeforeEach
    void setUp() {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        User adminUser = userRepository.save(new User("support-admin-" + suffix, "unused",
                "Администратор", Role.ADMIN));
        User patientUser = userRepository.save(new User("support-patient-" + suffix, "unused",
                "Пациент", Role.PATIENT));
        User doctorUser = userRepository.save(new User("support-doctor-" + suffix, "unused",
                "Врач", Role.DOCTOR));

        admin = principal(adminUser, Role.ADMIN);
        patient = principal(patientUser, Role.PATIENT);
        doctor = principal(doctorUser, Role.DOCTOR);
    }

    @Test
    @DisplayName("Ticket owner and administrator can exchange messages; other users cannot read it")
    void ownerAndAdminShareTicketConversation() throws Exception {
        String response = mockMvc.perform(post("/api/support")
                        .with(user(patient)).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"subject":"Не открывается история","message":"После входа вижу пустую страницу"}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.messages[0].content").value("После входа вижу пустую страницу"))
                .andReturn().getResponse().getContentAsString();
        JsonNode ticket = objectMapper.readTree(response);
        long ticketId = ticket.get("id").asLong();

        mockMvc.perform(get("/api/support").with(user(admin)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].ownerName").value("Пациент"));
        mockMvc.perform(get("/api/support").with(user(doctor)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isEmpty());
        mockMvc.perform(get("/api/support/" + ticketId).with(user(doctor)))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/support/" + ticketId + "/messages")
                        .with(user(admin)).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"message":"Проверили обращение, попробуйте обновить страницу"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.messages.length()").value(2))
                .andExpect(jsonPath("$.messages[1].senderRole").value("Администратор"));

        mockMvc.perform(get("/api/support/" + ticketId).with(user(patient)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.messages.length()").value(2))
                .andExpect(jsonPath("$.messages[1].content").value("Проверили обращение, попробуйте обновить страницу"));
    }

    @Test
    @DisplayName("Administrators cannot create complaints")
    void adminCannotCreateTicket() throws Exception {
        mockMvc.perform(post("/api/support")
                        .with(user(admin)).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"subject":"Проверка","message":"Текст обращения"}
                                """))
                .andExpect(status().isForbidden());
    }

    private UserPrincipal principal(User user, Role role) {
        return new UserPrincipal(user.getId(), user.getUsername(), "unused",
                user.getFullName(), role, null, null, true);
    }
}
