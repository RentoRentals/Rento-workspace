package com.rento.platform.dealer.dealermanagement.controller;

import jakarta.validation.constraints.Size;

public record DealerApplicationDecisionInput(@Size(max = 2000) String reason) {
}
