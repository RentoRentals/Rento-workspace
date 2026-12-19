package com.rento.platform.dealer.notificationmanagement.controller;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.UUID;

public record PublishNotificationInput(
        @NotNull UUID eventId,
        @NotBlank @Size(max = 255) String recipientSubject,
        @NotBlank @Size(max = 200) String title,
        @NotBlank @Size(max = 2000) String body,
        @Size(max = 80) String relatedEntityType,
        UUID relatedEntityId) {
}
