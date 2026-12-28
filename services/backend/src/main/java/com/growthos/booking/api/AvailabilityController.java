package com.growthos.booking.api;

import com.growthos.booking.internal.BookingDtos;
import com.growthos.booking.internal.ResourceAvailabilityService;
import com.growthos.identity.api.AuthenticatedUser;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/tenants/{tenantId}")
public class AvailabilityController {

    private final ResourceAvailabilityService availabilityService;

    public AvailabilityController(ResourceAvailabilityService availabilityService) {
        this.availabilityService = availabilityService;
    }

    @GetMapping("/branches/{branchId}/hours")
    public List<BookingDtos.BranchHoursResponse> getBranchHours(
            Authentication auth,
            @PathVariable UUID tenantId,
            @PathVariable UUID branchId
    ) {
        return availabilityService.getBranchHours(currentUser(auth), tenantId, branchId);
    }

    @PutMapping("/branches/{branchId}/hours")
    public List<BookingDtos.BranchHoursResponse> upsertBranchHours(
            Authentication auth,
            @PathVariable UUID tenantId,
            @PathVariable UUID branchId,
            @Valid @RequestBody List<ResourceAvailabilityService.BranchHoursInput> entries
    ) {
        return availabilityService.upsertBranchHours(currentUser(auth), tenantId, branchId, entries);
    }

    @GetMapping("/resources")
    public List<BookingDtos.StaffResourceResponse> listResources(
            Authentication auth,
            @PathVariable UUID tenantId,
            @RequestParam(required = false) UUID branchId
    ) {
        return availabilityService.listResources(currentUser(auth), tenantId, branchId);
    }

    @PostMapping("/resources")
    public ResponseEntity<BookingDtos.StaffResourceResponse> createResource(
            Authentication auth,
            @PathVariable UUID tenantId,
            @Valid @RequestBody CreateResourceRequest request
    ) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(availabilityService.createResource(
                        currentUser(auth), tenantId, request.branchId(), request.userId(),
                        request.name(), request.roleTitle(), request.serviceIds()
                ));
    }

    @PutMapping("/resources/{resourceId}/services")
    public BookingDtos.StaffResourceResponse replaceResourceServices(
            Authentication auth,
            @PathVariable UUID tenantId,
            @PathVariable UUID resourceId,
            @RequestBody List<UUID> serviceIds
    ) {
        return availabilityService.replaceResourceServices(currentUser(auth), tenantId, resourceId, serviceIds);
    }

    @GetMapping("/resources/{resourceId}/availability")
    public List<BookingDtos.ResourceAvailabilityResponse> getResourceAvailability(
            Authentication auth,
            @PathVariable UUID tenantId,
            @PathVariable UUID resourceId
    ) {
        return availabilityService.getResourceAvailability(currentUser(auth), tenantId, resourceId);
    }

    @PutMapping("/resources/{resourceId}/availability")
    public List<BookingDtos.ResourceAvailabilityResponse> replaceResourceAvailability(
            Authentication auth,
            @PathVariable UUID tenantId,
            @PathVariable UUID resourceId,
            @Valid @RequestBody List<ResourceAvailabilityService.AvailabilityWindowInput> windows
    ) {
        return availabilityService.replaceResourceAvailability(currentUser(auth), tenantId, resourceId, windows);
    }

    @GetMapping("/resources/{resourceId}/time-off")
    public List<BookingDtos.ResourceTimeOffResponse> listTimeOff(
            Authentication auth,
            @PathVariable UUID tenantId,
            @PathVariable UUID resourceId
    ) {
        return availabilityService.listTimeOff(currentUser(auth), tenantId, resourceId);
    }

    @PostMapping("/resources/{resourceId}/time-off")
    public ResponseEntity<BookingDtos.ResourceTimeOffResponse> addTimeOff(
            Authentication auth,
            @PathVariable UUID tenantId,
            @PathVariable UUID resourceId,
            @Valid @RequestBody TimeOffRequest request
    ) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(availabilityService.addTimeOff(
                        currentUser(auth), tenantId, resourceId, request.startAt(), request.endAt(), request.reason()
                ));
    }

    @GetMapping("/availability")
    public List<BookingDtos.AvailableSlot> availableSlots(
            Authentication auth,
            @PathVariable UUID tenantId,
            @RequestParam UUID branchId,
            @RequestParam UUID serviceId,
            @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date,
            @RequestParam(required = false) UUID resourceId
    ) {
        return availabilityService.generateAvailableSlots(currentUser(auth), tenantId, branchId, serviceId, date, resourceId);
    }

    private AuthenticatedUser currentUser(Authentication auth) {
        return (AuthenticatedUser) auth.getPrincipal();
    }

    public record CreateResourceRequest(
            @NotNull UUID branchId,
            UUID userId,
            @NotBlank @Size(min = 2, max = 160) String name,
            @Size(max = 120) String roleTitle,
            List<UUID> serviceIds
    ) {}

    public record TimeOffRequest(
            @NotNull Instant startAt,
            @NotNull Instant endAt,
            @Size(max = 240) String reason
    ) {}
}
