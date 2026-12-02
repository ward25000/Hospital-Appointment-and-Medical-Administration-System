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
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockMultipartHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.UUID;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
@DisplayName("Technical support workflow integration tests")
class SupportControllerIntegrationTest {

    private static final byte[] PNG_IMAGE = Base64.getDecoder().decode(
            "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mP8/x8AAwMCAO+jC9sAAAAASUVORK5CYII=");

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
    @DisplayName("Ticket owner and administrator can exchange messages and access attachments")
    void ownerAndAdminShareTicketConversationAndAttachment() throws Exception {
        MockMultipartFile ticketPart = new MockMultipartFile(
                "ticket", "", "application/json",
                """
                        {"subject":"Не открывается история","message":"После входа вижу пустую страницу"}
                        """.getBytes(StandardCharsets.UTF_8));
        MockMultipartFile imagePart = new MockMultipartFile(
                "files", "screenshot.png", "image/png", PNG_IMAGE);
        MockMultipartFile jpegPart = new MockMultipartFile(
                "files", "photo.jpeg", "image/jpeg", new byte[]{(byte) 0xff, (byte) 0xd8, (byte) 0xff, (byte) 0xd9});
        String response = mockMvc.perform(multipart("/api/support")
                        .file(ticketPart)
                        .file(imagePart)
                        .file(jpegPart)
                        .with(user(patient)).with(csrf())
                )
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.messages[0].content").value("После входа вижу пустую страницу"))
                .andExpect(jsonPath("$.messages[0].attachments[0].fileName").value("screenshot.png"))
                .andExpect(jsonPath("$.messages[0].attachments[0].contentType").value("image/png"))
                .andExpect(jsonPath("$.messages[0].attachments[1].contentType").value("image/jpeg"))
                .andReturn().getResponse().getContentAsString();
        JsonNode ticket = objectMapper.readTree(response);
        long ticketId = ticket.get("id").asLong();
        long messageId = ticket.get("messages").get(0).get("id").asLong();
        long attachmentId = ticket.get("messages").get(0).get("attachments").get(0).get("id").asLong();
        String attachmentPath = "/api/support/" + ticketId + "/messages/" + messageId
                + "/attachments/" + attachmentId;

        mockMvc.perform(get("/api/support").with(user(admin)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].ownerName").value("Пациент"));
        mockMvc.perform(get("/api/support").with(user(doctor)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isEmpty());
        mockMvc.perform(get("/api/support/" + ticketId).with(user(doctor)))
                .andExpect(status().isForbidden());
        mockMvc.perform(get(attachmentPath).with(user(doctor)))
                .andExpect(status().isForbidden());
        mockMvc.perform(get(attachmentPath).with(user(patient)))
                .andExpect(status().isOk())
                .andExpect(content().bytes(PNG_IMAGE));
        mockMvc.perform(get(attachmentPath).with(user(admin)))
                .andExpect(status().isOk())
                .andExpect(content().contentTypeCompatibleWith(MediaType.parseMediaType("image/png")))
                .andExpect(header().string("X-Content-Type-Options", "nosniff"))
                .andExpect(content().bytes(PNG_IMAGE));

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
    @DisplayName("Non-image files are rejected")
    void rejectsNonImageAttachment() throws Exception {
        MockMultipartFile ticketPart = new MockMultipartFile(
                "ticket", "", "application/json",
                """
                        {"subject":"Проверка","message":"Текст обращения"}
                        """.getBytes(StandardCharsets.UTF_8));
        MockMultipartFile filePart = new MockMultipartFile(
                "files", "document.txt", "text/plain", "not an image".getBytes(StandardCharsets.UTF_8));

        mockMvc.perform(multipart("/api/support")
                        .file(ticketPart)
                        .file(filePart)
                        .with(user(patient)).with(csrf()))
                .andExpect(status().isUnprocessableEntity());
    }

    @Test
    @DisplayName("Administrators cannot create complaints")
    void adminCannotCreateTicket() throws Exception {
        MockMultipartFile ticketPart = new MockMultipartFile(
                "ticket", "", "application/json",
                """
                        {"subject":"Проверка","message":"Текст обращения"}
                        """.getBytes(StandardCharsets.UTF_8));
        mockMvc.perform(multipart("/api/support")
                        .file(ticketPart)
                        .with(user(admin)).with(csrf()))
                .andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("Ticket owner and administrator can delete tickets with their messages and attachments")
    void ownerAndAdminCanDeleteTicketsButOtherUsersCannot() throws Exception {
        JsonNode ownerTicket = createTicket(patient, true);
        long ownerTicketId = ownerTicket.get("id").asLong();
        long messageId = ownerTicket.get("messages").get(0).get("id").asLong();
        long attachmentId = ownerTicket.get("messages").get(0).get("attachments").get(0).get("id").asLong();
        String attachmentPath = "/api/support/" + ownerTicketId + "/messages/" + messageId
                + "/attachments/" + attachmentId;

        mockMvc.perform(delete("/api/support/" + ownerTicketId).with(user(doctor)).with(csrf()))
                .andExpect(status().isForbidden());
        mockMvc.perform(delete("/api/support/" + ownerTicketId).with(user(patient)).with(csrf()))
                .andExpect(status().isNoContent());
        mockMvc.perform(get("/api/support/" + ownerTicketId).with(user(patient)))
                .andExpect(status().isNotFound());
        mockMvc.perform(get(attachmentPath).with(user(patient)))
                .andExpect(status().isNotFound());

        JsonNode adminTicket = createTicket(doctor, false);
        long adminTicketId = adminTicket.get("id").asLong();
        mockMvc.perform(delete("/api/support/" + adminTicketId).with(user(admin)).with(csrf()))
                .andExpect(status().isNoContent());
        mockMvc.perform(get("/api/support/" + adminTicketId).with(user(admin)))
                .andExpect(status().isNotFound());
    }

    private JsonNode createTicket(UserPrincipal owner, boolean withAttachment) throws Exception {
        MockMultipartFile ticketPart = new MockMultipartFile(
                "ticket", "", "application/json",
                """
                        {"subject":"Удаляемое обращение","message":"Описание проблемы"}
                        """.getBytes(StandardCharsets.UTF_8));
        MockMultipartHttpServletRequestBuilder request = multipart("/api/support").file(ticketPart);
        if (withAttachment) {
            request.file(new MockMultipartFile("files", "screenshot.png", "image/png", PNG_IMAGE));
        }
        String response = mockMvc.perform(request.with(user(owner)).with(csrf()))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        return objectMapper.readTree(response);
    }

    private UserPrincipal principal(User user, Role role) {
        return new UserPrincipal(user.getId(), user.getUsername(), "unused",
                user.getFullName(), role, null, null, true);
    }
}
