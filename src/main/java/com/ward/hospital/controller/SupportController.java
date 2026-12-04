package com.ward.hospital.controller;

import com.ward.hospital.dto.support.SupportAttachmentDownload;
import com.ward.hospital.dto.support.SupportMessageRequest;
import com.ward.hospital.dto.support.SupportFaqEntryRequest;
import com.ward.hospital.dto.support.SupportFaqEntryResponse;
import com.ward.hospital.dto.support.SupportNotificationResponse;
import com.ward.hospital.dto.support.SupportTicketDecisionRequest;
import com.ward.hospital.dto.support.SupportTicketCreateRequest;
import com.ward.hospital.dto.support.SupportTicketResponse;
import com.ward.hospital.dto.support.SupportTicketSummaryResponse;
import com.ward.hospital.security.CurrentUserService;
import com.ward.hospital.service.SupportService;
import com.ward.hospital.service.SupportFaqService;
import com.ward.hospital.service.SupportNotificationService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.CacheControl;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.nio.charset.StandardCharsets;
import java.util.List;

@RestController
@RequestMapping("/api/support")
@PreAuthorize("hasAnyRole('ADMIN', 'DOCTOR', 'RECEPTIONIST', 'PATIENT')")
public class SupportController {

    private final SupportService supportService;
    private final CurrentUserService currentUserService;
    private final SupportFaqService faqService;
    private final SupportNotificationService notificationService;

    public SupportController(SupportService supportService, CurrentUserService currentUserService,
                             SupportFaqService faqService, SupportNotificationService notificationService) {
        this.supportService = supportService;
        this.currentUserService = currentUserService;
        this.faqService = faqService;
        this.notificationService = notificationService;
    }

    @GetMapping("/notifications")
    public List<SupportNotificationResponse> notifications() {
        return notificationService.findUnread(currentUserService.requirePrincipal());
    }

    @PostMapping("/notifications/{id}/read")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void markNotificationRead(@PathVariable Long id) {
        notificationService.markRead(id, currentUserService.requirePrincipal());
    }

    @GetMapping("/faq")
    public List<SupportFaqEntryResponse> faq() {
        return faqService.findAll();
    }

    @PostMapping("/faq")
    @PreAuthorize("hasRole('ADMIN')")
    @ResponseStatus(HttpStatus.CREATED)
    public SupportFaqEntryResponse createFaq(@Valid @RequestBody SupportFaqEntryRequest request) {
        return faqService.create(request);
    }

    @PutMapping("/faq/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public SupportFaqEntryResponse updateFaq(@PathVariable Long id,
                                             @Valid @RequestBody SupportFaqEntryRequest request) {
        return faqService.update(id, request);
    }

    @DeleteMapping("/faq/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteFaq(@PathVariable Long id) {
        faqService.delete(id);
    }

    @GetMapping
    public List<SupportTicketSummaryResponse> list() {
        return supportService.findTickets(currentUserService.requirePrincipal());
    }

    @GetMapping("/{id}")
    public SupportTicketResponse get(@PathVariable Long id) {
        return supportService.findTicket(id, currentUserService.requirePrincipal());
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable Long id) {
        supportService.deleteTicket(id, currentUserService.requirePrincipal());
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public SupportTicketResponse create(@Valid @RequestPart("ticket") SupportTicketCreateRequest request,
                                        @RequestPart(value = "files", required = false) List<MultipartFile> files) {
        return supportService.createTicket(request, files, currentUserService.requirePrincipal());
    }

    @PostMapping("/{id}/messages")
    public SupportTicketResponse addMessage(@PathVariable Long id,
                                            @Valid @RequestBody SupportMessageRequest request) {
        return supportService.addMessage(id, request, currentUserService.requirePrincipal());
    }

    @PostMapping("/{id}/accept")
    @PreAuthorize("hasRole('ADMIN')")
    public SupportTicketResponse accept(@PathVariable Long id) {
        return supportService.accept(id, currentUserService.requirePrincipal());
    }

    @PostMapping("/{id}/reject")
    @PreAuthorize("hasRole('ADMIN')")
    public SupportTicketResponse reject(@PathVariable Long id,
                                        @Valid @RequestBody SupportTicketDecisionRequest request) {
        return supportService.reject(id, request, currentUserService.requirePrincipal());
    }

    @PostMapping("/{id}/resolve")
    @PreAuthorize("hasRole('ADMIN')")
    public SupportTicketResponse resolve(@PathVariable Long id) {
        return supportService.resolve(id, currentUserService.requirePrincipal());
    }

    @GetMapping("/{ticketId}/messages/{messageId}/attachments/{attachmentId}")
    public ResponseEntity<byte[]> attachment(@PathVariable Long ticketId,
                                             @PathVariable Long messageId,
                                             @PathVariable Long attachmentId) {
        SupportAttachmentDownload file = supportService.downloadAttachment(
                ticketId, messageId, attachmentId, currentUserService.requirePrincipal());
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(file.contentType()))
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.inline().filename(file.fileName(), StandardCharsets.UTF_8).build().toString())
                .header("X-Content-Type-Options", "nosniff")
                .cacheControl(CacheControl.noStore())
                .body(file.content());
    }
}
