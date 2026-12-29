package com.growthos.ads.api;

import com.growthos.ads.internal.AdsDtos;
import com.growthos.ads.internal.SocialPostService;
import com.growthos.identity.api.AuthenticatedUser;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Organic social publishing endpoints (kept strictly separate from paid advertising spend).
 */
@RestController
@RequestMapping("/api/v1/tenants/{tenantId}/social/posts")
public class SocialPostController {

    private final SocialPostService service;

    public SocialPostController(SocialPostService service) {
        this.service = service;
    }

    @GetMapping
    public List<AdsDtos.SocialPostResponse> list(Authentication auth, @PathVariable UUID tenantId) {
        return service.list((AuthenticatedUser) auth.getPrincipal(), tenantId);
    }

    @PostMapping
    public ResponseEntity<AdsDtos.SocialPostResponse> createDraft(
            Authentication auth, @PathVariable UUID tenantId, @Valid @RequestBody CreatePostRequest req
    ) {
        return ResponseEntity.status(HttpStatus.CREATED).body(service.createDraft(
                (AuthenticatedUser) auth.getPrincipal(), tenantId,
                req.platform(), req.caption(), req.mediaUrl(), req.scheduledAt()
        ));
    }

    public record CreatePostRequest(
            @NotBlank String platform,
            @NotBlank @Size(max = 2200) String caption,
            @Size(max = 500) String mediaUrl,
            Instant scheduledAt
    ) {}
}
