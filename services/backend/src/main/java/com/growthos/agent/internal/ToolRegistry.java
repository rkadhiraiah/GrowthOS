package com.growthos.agent.internal;

import org.springframework.stereotype.Component;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

/**
 * MCP-compatible tool registry defining strict permission tiers and schemas.
 * No tool grants direct database or arbitrary shell access.
 */
@Component
public class ToolRegistry {

    public record ToolDescriptor(
            String name,
            String description,
            ToolPermissionLevel permissionLevel,
            boolean requiresApprovalByDefault,
            Map<String, Object> inputSchema
    ) {}

    private final Map<String, ToolDescriptor> tools = new LinkedHashMap<>();

    public ToolRegistry() {
        register(new ToolDescriptor(
                "searchServices",
                "Search active tenant services matching an enquiry keyword.",
                ToolPermissionLevel.READ,
                false,
                Map.of("type", "object", "properties", Map.of("query", Map.of("type", "string")))
        ));
        register(new ToolDescriptor(
                "getAvailableSlots",
                "Look up available timezone-aware appointment slots for a branch, service, and date.",
                ToolPermissionLevel.READ,
                false,
                Map.of("type", "object", "required", new String[]{"branchId", "serviceId", "date"})
        ));
        register(new ToolDescriptor(
                "getBookingDetails",
                "Retrieve an existing booking belonging to the authenticated tenant.",
                ToolPermissionLevel.READ,
                false,
                Map.of("type", "object", "required", new String[]{"bookingId"})
        ));
        register(new ToolDescriptor(
                "prepareBooking",
                "Validate and prepare a proposed booking summary without mutating data.",
                ToolPermissionLevel.PREPARE,
                false,
                Map.of("type", "object", "required", new String[]{"branchId", "customerId", "serviceId", "resourceId", "startAt"})
        ));
        register(new ToolDescriptor(
                "createBooking",
                "Create a concurrency-safe booking through BookingAgentPort (approval-gated at L2).",
                ToolPermissionLevel.AUTHORIZED_WRITE,
                true,
                Map.of("type", "object", "required", new String[]{"branchId", "customerId", "serviceId", "resourceId", "startAt"})
        ));
        register(new ToolDescriptor(
                "rescheduleBooking",
                "Reschedule an existing booking (always requires explicit approval).",
                ToolPermissionLevel.SENSITIVE_WRITE,
                true,
                Map.of("type", "object", "required", new String[]{"bookingId", "newStartAt"})
        ));
        register(new ToolDescriptor(
                "cancelBooking",
                "Cancel an existing booking (always requires explicit approval).",
                ToolPermissionLevel.SENSITIVE_WRITE,
                true,
                Map.of("type", "object", "required", new String[]{"bookingId"})
        ));
    }

    private void register(ToolDescriptor descriptor) {
        tools.put(descriptor.name(), descriptor);
    }

    public Optional<ToolDescriptor> find(String name) {
        return Optional.ofNullable(tools.get(name));
    }

    public Collection<ToolDescriptor> all() {
        return tools.values();
    }
}
