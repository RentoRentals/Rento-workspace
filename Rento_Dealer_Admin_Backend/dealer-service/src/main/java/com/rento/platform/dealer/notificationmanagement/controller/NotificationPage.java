package com.rento.platform.dealer.notificationmanagement.controller;

import java.util.List;

public record NotificationPage(int page, int size, long totalItems, int totalPages, List<NotificationResponse> items) { }
