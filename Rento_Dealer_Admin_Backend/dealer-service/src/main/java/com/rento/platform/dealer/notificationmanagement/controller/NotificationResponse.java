package com.rento.platform.dealer.notificationmanagement.controller;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

public record NotificationResponse(UUID id, String title, String body, String relatedEntityType,
        UUID relatedEntityId, Instant createdAt, boolean read, List<ChannelStatus> channelStatus) {
    public record ChannelStatus(String channel, String status) { }
}
