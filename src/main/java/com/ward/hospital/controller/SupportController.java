package com.ward.hospital.controller;

import com.ward.hospital.dto.support.SupportMessageRequest;
import com.ward.hospital.dto.support.SupportTicketCreateRequest;
import com.ward.hospital.dto.support.SupportTicketResponse;
import com.ward.hospital.dto.support.SupportTicketSummaryResponse;
import com.ward.hospital.security.CurrentUserService;
import com.ward.hospital.service.SupportService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/support")
@PreAuthorize("hasAnyRole('ADMIN', 'DOCTOR', 'RECEPTIONIST', 'PATIENT')")
public class SupportController {

    private final SupportService supportService;
    private final CurrentUserService currentUserService;

    public SupportController(SupportService supportService, CurrentUserService currentUserService) {
        this.supportService = supportService;
        this.currentUserService = currentUserService;
    }

    @GetMapping
    public List<SupportTicketSummaryResponse> list() {
        return supportService.findTickets(currentUserService.requirePrincipal());
    }

    @GetMapping("/{id}")
    public SupportTicketResponse get(@PathVariable Long id) {
        return supportService.findTicket(id, currentUserService.requirePrincipal());
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public SupportTicketResponse create(@Valid @RequestBody SupportTicketCreateRequest request) {
        return supportService.createTicket(request, currentUserService.requirePrincipal());
    }

    @PostMapping("/{id}/messages")
    public SupportTicketResponse addMessage(@PathVariable Long id,
                                            @Valid @RequestBody SupportMessageRequest request) {
        return supportService.addMessage(id, request, currentUserService.requirePrincipal());
    }
}
