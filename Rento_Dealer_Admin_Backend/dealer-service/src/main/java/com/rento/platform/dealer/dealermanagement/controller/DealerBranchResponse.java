package com.rento.platform.dealer.dealermanagement.controller;

import com.rento.platform.dealer.dealermanagement.domain.DealerBranch;

import java.util.UUID;

public record DealerBranchResponse(UUID id, String name, DealerApplicationInput.AddressInput address,
                                  String phone, String timezone, int version) {
    public static DealerBranchResponse from(DealerBranch branch) {
        DealerApplicationInput.AddressInput address = new DealerApplicationInput.AddressInput(
                branch.addressLine1(), branch.addressLine2(), branch.city(), branch.district(), branch.state(),
                branch.postalCode(), branch.countryCode(), branch.latitude(), branch.longitude());
        return new DealerBranchResponse(branch.id(), branch.name(), address, branch.phone(),
                branch.timezone(), branch.version());
    }
}
