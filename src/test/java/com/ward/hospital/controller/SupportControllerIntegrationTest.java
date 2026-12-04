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
import java.util.stream.StreamSupport;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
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
                .andExpect(jsonPath("$.status").value("PENDING"))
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
                                {"message":"Ответ до принятия"}
                                """))
                .andExpect(status().isUnprocessableEntity());

        mockMvc.perform(post("/api/support/" + ticketId + "/accept")
                        .with(user(admin)).with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ACCEPTED"))
                .andExpect(jsonPath("$.messages[1].type").value("SYSTEM"))
                .andExpect(jsonPath("$.messages[1].content").value("Заявка принята"));
        mockMvc.perform(get("/api/support/notifications").with(user(patient)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].type").value("SUPPORT_TICKET_ACCEPTED"))
                .andExpect(jsonPath("$[0].ticketId").value(ticketId));

        mockMvc.perform(post("/api/support/" + ticketId + "/messages")
                        .with(user(admin)).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"message":"Проверили обращение, попробуйте обновить страницу"}
                                """))
                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.messages.length()").value(3))
                                .andExpect(jsonPath("$.messages[2].senderRole").value("Администратор"));

        String patientNotifications = mockMvc.perform(get("/api/support/notifications").with(user(patient)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertNotificationReceived(patientNotifications, "SUPPORT_NEW_MESSAGE", "Администратор");

        mockMvc.perform(post("/api/support/" + ticketId + "/messages")
                        .with(user(patient)).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"message":"Спасибо, теперь работает"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.messages.length()").value(4));
        String adminNotifications = mockMvc.perform(get("/api/support/notifications").with(user(admin)))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        assertNotificationReceived(adminNotifications, "SUPPORT_NEW_MESSAGE", "Пациент");

        mockMvc.perform(get("/api/support/" + ticketId).with(user(patient)))
                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.messages.length()").value(4))
                                .andExpect(jsonPath("$.messages[3].content").value("Спасибо, теперь работает"));

        mockMvc.perform(post("/api/support/" + ticketId + "/resolve")
                                        .with(user(admin)).with(csrf()))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.status").value("RESOLVED"))
                                        .andExpect(jsonPath("$.messages[4].content").value("Рассмотрено"));
    }

    @Test
    @DisplayName("Rejection records a system message and a required administrator reason")
    void rejectedTicketIncludesAdministratorReasonAndCannotContinue() throws Exception {
        JsonNode ticket = createTicket(patient, false);
        long ticketId = ticket.get("id").asLong();

        mockMvc.perform(post("/api/support/" + ticketId + "/accept")
                        .with(user(patient)).with(csrf()))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/support/" + ticketId + "/reject")
                                        .with(user(admin)).with(csrf())
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content("""
                                                {"reason":"Недостаточно данных"}
                                                """))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.status").value("REJECTED"))
                                .andExpect(jsonPath("$.messages[1].type").value("SYSTEM"))
                                .andExpect(jsonPath("$.messages[1].content").value("Заявка отклонена"))
                                .andExpect(jsonPath("$.messages[2].content").value("Недостаточно данных"))
                                .andExpect(jsonPath("$.messages[2].senderRole").value("Администратор"));
        mockMvc.perform(get("/api/support/notifications").with(user(patient)))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$[0].type").value("SUPPORT_TICKET_REJECTED"));

        mockMvc.perform(post("/api/support/" + ticketId + "/messages")
                                        .with(user(patient)).with(csrf())
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content("""
                                                {"message":"Продолжение"}
                                                """))
                                .andExpect(status().isUnprocessableEntity());
    }

    @Test
    @DisplayName("FAQ can be managed by administrators and read by other support users")
    void faqIsReadableByAllAndEditableOnlyByAdmin() throws Exception {
        String created = mockMvc.perform(post("/api/support/faq")
                                        .with(user(admin)).with(csrf())
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content("""
                                                {"question":"Как сбросить пароль?","answer":"Откройте настройки профиля."}
                                                """))
                                .andExpect(status().isCreated())
                                .andExpect(jsonPath("$.question").value("Как сбросить пароль?"))
                                .andReturn().getResponse().getContentAsString();
        long faqId = objectMapper.readTree(created).get("id").asLong();

        mockMvc.perform(get("/api/support/faq").with(user(patient)))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$[0].answer").value("Откройте настройки профиля."));
        mockMvc.perform(put("/api/support/faq/" + faqId)
                                        .with(user(doctor)).with(csrf())
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content("""
                                                {"question":"Обновлённый вопрос","answer":"Новая инструкция"}
                                                """))
                                .andExpect(status().isForbidden());

        mockMvc.perform(put("/api/support/faq/" + faqId)
                                        .with(user(admin)).with(csrf())
                                        .contentType(MediaType.APPLICATION_JSON)
                                        .content("""
                                                {"question":"Обновлённый вопрос","answer":"Новая инструкция"}
                                                """))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$.question").value("Обновлённый вопрос"));

        mockMvc.perform(delete("/api/support/faq/" + faqId).with(user(doctor)).with(csrf()))
                                .andExpect(status().isForbidden());
        mockMvc.perform(delete("/api/support/faq/" + faqId).with(user(admin)).with(csrf()))
                                .andExpect(status().isNoContent());
    }

    @Test
    @DisplayName("New support requests notify administrators until the notification is read")
    void supportNotificationsAreStoredForTheirRecipients() throws Exception {
        JsonNode ticket = createTicket(patient, false);
        long ticketId = ticket.get("id").asLong();

        String notificationList = mockMvc.perform(get("/api/support/notifications").with(user(admin)))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$[0].type").value("NEW_SUPPORT_TICKET"))
                                .andExpect(jsonPath("$[0].ticketId").value(ticketId))
                                .andReturn().getResponse().getContentAsString();
        long notificationId = objectMapper.readTree(notificationList).get(0).get("id").asLong();

        mockMvc.perform(get("/api/support/notifications").with(user(patient)))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$").isEmpty());
        mockMvc.perform(post("/api/support/notifications/" + notificationId + "/read")
                                        .with(user(patient)).with(csrf()))
                                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/support/notifications/" + notificationId + "/read")
                                        .with(user(admin)).with(csrf()))
                                .andExpect(status().isNoContent());
        mockMvc.perform(get("/api/support/notifications").with(user(admin)))
                                .andExpect(status().isOk())
                                .andExpect(jsonPath("$").isEmpty());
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

    private void assertNotificationReceived(String response, String type, String senderName) throws Exception {
        JsonNode notifications = objectMapper.readTree(response);
        boolean found = StreamSupport.stream(notifications.spliterator(), false)
                .anyMatch(notification -> type.equals(notification.path("type").asText())
                        && senderName.equals(notification.path("senderName").asText()));
        assertTrue(found, () -> "Expected notification " + type + " from " + senderName + " in " + notifications);
    }

    private UserPrincipal principal(User user, Role role) {
        return new UserPrincipal(user.getId(), user.getUsername(), "unused",
                user.getFullName(), role, null, null, true);
    }
}
