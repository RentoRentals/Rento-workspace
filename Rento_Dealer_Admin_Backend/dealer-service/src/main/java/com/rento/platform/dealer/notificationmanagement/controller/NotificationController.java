package com.rento.platform.dealer.notificationmanagement.controller;

import com.rento.platform.dealer.notificationmanagement.service.NotificationService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@Validated
public class NotificationController {
    private final NotificationService service;
    public NotificationController(NotificationService service){this.service=service;}

    @PostMapping("/internal/v1/notifications")
    ResponseEntity<NotificationResponse> publish(Authentication auth,@RequestHeader("Idempotency-Key") String key,
            @Valid @RequestBody PublishNotificationInput input){
        return ResponseEntity.status(HttpStatus.CREATED).body(service.publish(auth.getName(),key,input));
    }

    @GetMapping("/api/v1/dealer/notifications")
    NotificationPage list(Authentication auth,@RequestParam(defaultValue="0") @Min(0) int page,
            @RequestParam(defaultValue="20") @Min(1) @Max(100) int size,
            @RequestParam(defaultValue="false") boolean unreadOnly){
        var data=service.list(auth.getName(),unreadOnly,page,size);
        return new NotificationPage(page,size,data.totalItems(),data.totalPages(),data.items());
    }

    @PostMapping("/api/v1/dealer/notifications/{notificationId}/read")
    ResponseEntity<Void> markRead(Authentication auth,@PathVariable UUID notificationId){
        service.markRead(auth.getName(),notificationId);
        return ResponseEntity.noContent().build();
    }
}
