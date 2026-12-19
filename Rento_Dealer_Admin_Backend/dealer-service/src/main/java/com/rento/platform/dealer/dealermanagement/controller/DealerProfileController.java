package com.rento.platform.dealer.dealermanagement.controller;

import com.rento.platform.dealer.dealermanagement.service.DealerProfileService;
import jakarta.validation.Valid;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/dealers/me")
public class DealerProfileController {
    private final DealerProfileService service;

    public DealerProfileController(DealerProfileService service) {
        this.service = service;
    }

    @GetMapping
    ResponseEntity<DealerProfileResponse> getMine(Authentication authentication) {
        var profile = service.getMine(authentication.getName());
        return ResponseEntity.ok().header(HttpHeaders.ETAG, VersionHeader.etag(profile.version()))
                .body(DealerProfileResponse.from(profile));
    }

    @PatchMapping(consumes = "application/merge-patch+json")
    ResponseEntity<DealerProfileResponse> patchMine(
            Authentication authentication,
            @RequestHeader(value = HttpHeaders.IF_MATCH, required = false) String ifMatch,
            @Valid @RequestBody DealerProfilePatchInput input) {
        var profile = service.updateMine(authentication.getName(), input, VersionHeader.parse(ifMatch));
        return ResponseEntity.ok().header(HttpHeaders.ETAG, VersionHeader.etag(profile.version()))
                .body(DealerProfileResponse.from(profile));
    }

    @GetMapping("/branch")
    ResponseEntity<DealerBranchResponse> getBranch(Authentication authentication) {
        var branch = service.getBranch(authentication.getName());
        return ResponseEntity.ok().header(HttpHeaders.ETAG, VersionHeader.etag(branch.version()))
                .body(DealerBranchResponse.from(branch));
    }

    @PutMapping(value = "/branch", consumes = "application/json")
    ResponseEntity<DealerBranchResponse> putBranch(
            Authentication authentication,
            @RequestHeader(value = HttpHeaders.IF_MATCH, required = false) String ifMatch,
            @Valid @RequestBody DealerBranchInput input) {
        var result = service.putBranch(authentication.getName(), input, VersionHeader.parse(ifMatch));
        HttpStatus status = result.created() ? HttpStatus.CREATED : HttpStatus.OK;
        return ResponseEntity.status(status).header(HttpHeaders.ETAG, VersionHeader.etag(result.branch().version()))
                .body(DealerBranchResponse.from(result.branch()));
    }
}
