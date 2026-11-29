package com.kahvi.salon.controller;

import com.kahvi.salon.dto.*;
import com.kahvi.salon.entity.*;
import com.kahvi.salon.service.*;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/admin")
@Tag(name = "Admin: messages & SMS log")
public class AdminInboxController {

    private final ContactService contact;
    private final SmsLogService smsLogs;

    public AdminInboxController(ContactService contact, SmsLogService smsLogs) {
        this.contact = contact;
        this.smsLogs = smsLogs;
    }


    @GetMapping("/contact-messages")
    public List<ContactMessageResponse> messages() { return contact.list(); }

    @PutMapping("/contact-messages/{id}/handled")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void handled(@PathVariable UUID id) { contact.markHandled(id); }

    @GetMapping("/sms-logs")
    @Operation(summary = "SMS delivery log (recipient, type, status, provider reference, errors)")
    public PageResponse<SmsLogResponse> smsLogs(@RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "50") int size) {
        return smsLogs.list(page, size);
    }
}
