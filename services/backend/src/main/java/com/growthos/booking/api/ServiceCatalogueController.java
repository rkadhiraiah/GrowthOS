package com.growthos.booking.api;

import com.growthos.booking.internal.BookingDtos;
import com.growthos.booking.internal.ServiceCatalogueService;
import com.growthos.identity.api.AuthenticatedUser;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/tenants/{tenantId}")
public class ServiceCatalogueController {

    private final ServiceCatalogueService catalogueService;

    public ServiceCatalogueController(ServiceCatalogueService catalogueService) {
        this.catalogueService = catalogueService;
    }

    @GetMapping("/service-categories")
    public List<BookingDtos.ServiceCategoryResponse> listCategories(
            Authentication auth,
            @PathVariable UUID tenantId,
            @RequestParam(defaultValue = "false") boolean includeArchived
    ) {
        return catalogueService.listCategories(currentUser(auth), tenantId, includeArchived);
    }

    @PostMapping("/service-categories")
    public ResponseEntity<BookingDtos.ServiceCategoryResponse> createCategory(
            Authentication auth,
            @PathVariable UUID tenantId,
            @Valid @RequestBody CategoryRequest request
    ) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(catalogueService.createCategory(currentUser(auth), tenantId, request.name(), request.description(), request.sortOrder()));
    }

    @PostMapping("/service-categories/{categoryId}/archive")
    public BookingDtos.ServiceCategoryResponse archiveCategory(
            Authentication auth,
            @PathVariable UUID tenantId,
            @PathVariable UUID categoryId
    ) {
        return catalogueService.archiveCategory(currentUser(auth), tenantId, categoryId);
    }

    @GetMapping("/services")
    public List<BookingDtos.ServiceResponse> listServices(
            Authentication auth,
            @PathVariable UUID tenantId,
            @RequestParam(required = false) String q,
            @RequestParam(required = false) UUID categoryId,
            @RequestParam(required = false) UUID branchId,
            @RequestParam(defaultValue = "false") boolean includeArchived
    ) {
        return catalogueService.listServices(currentUser(auth), tenantId, q, categoryId, branchId, includeArchived);
    }

    @PostMapping("/services")
    public ResponseEntity<BookingDtos.ServiceResponse> createService(
            Authentication auth,
            @PathVariable UUID tenantId,
            @Valid @RequestBody ServiceRequest request
    ) {
        BookingDtos.ServiceResponse created = catalogueService.createService(
                currentUser(auth), tenantId, request.categoryId(), request.name(), request.description(),
                request.durationMinutes(), request.bufferMinutes(), request.priceMinorUnits(),
                request.currency(), request.branchIds()
        );
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    @PatchMapping("/services/{serviceId}")
    public BookingDtos.ServiceResponse updateService(
            Authentication auth,
            @PathVariable UUID tenantId,
            @PathVariable UUID serviceId,
            @Valid @RequestBody ServiceRequest request
    ) {
        return catalogueService.updateService(
                currentUser(auth), tenantId, serviceId, request.categoryId(), request.name(), request.description(),
                request.durationMinutes(), request.bufferMinutes(), request.priceMinorUnits(), request.currency()
        );
    }

    @PutMapping("/services/{serviceId}/branches/{branchId}")
    public BookingDtos.ServiceResponse setBranchAvailability(
            Authentication auth,
            @PathVariable UUID tenantId,
            @PathVariable UUID serviceId,
            @PathVariable UUID branchId,
            @Valid @RequestBody BranchAvailabilityRequest request
    ) {
        return catalogueService.setBranchAvailability(
                currentUser(auth), tenantId, serviceId, branchId,
                request.available(), request.overridePriceMinorUnits()
        );
    }

    @PostMapping("/services/{serviceId}/archive")
    public BookingDtos.ServiceResponse archiveService(
            Authentication auth,
            @PathVariable UUID tenantId,
            @PathVariable UUID serviceId
    ) {
        return catalogueService.archiveService(currentUser(auth), tenantId, serviceId);
    }

    private AuthenticatedUser currentUser(Authentication auth) {
        return (AuthenticatedUser) auth.getPrincipal();
    }

    public record CategoryRequest(
            @NotBlank @Size(min = 2, max = 120) String name,
            @Size(max = 300) String description,
            Integer sortOrder
    ) {}

    public record ServiceRequest(
            UUID categoryId,
            @NotBlank @Size(min = 2, max = 160) String name,
            @Size(max = 500) String description,
            @Min(1) @Max(1440) int durationMinutes,
            @Min(0) @Max(240) Integer bufferMinutes,
            @Min(0) long priceMinorUnits,
            @Size(min = 3, max = 3) String currency,
            List<UUID> branchIds
    ) {}

    public record BranchAvailabilityRequest(
            @NotNull Boolean available,
            @Min(0) Long overridePriceMinorUnits
    ) {}
}
