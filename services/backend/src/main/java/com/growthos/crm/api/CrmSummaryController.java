package com.growthos.crm.api;

import com.growthos.crm.internal.CrmDtos;
import com.growthos.crm.internal.CrmSummaryService;
import com.growthos.identity.api.AuthenticatedUser;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/v1/tenants/{tenantId}/crm/summary")
public class CrmSummaryController {

    private final CrmSummaryService summaryService;

    public CrmSummaryController(CrmSummaryService summaryService) {
        this.summaryService = summaryService;
    }

    @GetMapping
    public CrmDtos.CrmSummaryResponse summarize(Authentication auth, @PathVariable UUID tenantId) {
        return summaryService.summarize((AuthenticatedUser) auth.getPrincipal(), tenantId);
    }
}
