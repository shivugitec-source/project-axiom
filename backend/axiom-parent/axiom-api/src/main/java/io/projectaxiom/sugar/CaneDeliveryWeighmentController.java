package io.projectaxiom.sugar;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/v1/tenants/{tenantId}/sugar/cane-deliveries")
@Profile("local")
public class CaneDeliveryWeighmentController {
    private final CaneDeliveryWeighmentService service;

    public CaneDeliveryWeighmentController(CaneDeliveryWeighmentService service) {
        this.service = service;
    }

    @PostMapping
    @PreAuthorize("@tenantPermissionAuthorization.hasPermission(authentication, #p0, 'cane-delivery:manage')")
    @ResponseStatus(HttpStatus.CREATED)
    public CaneDeliveryWeighment register(
            @PathVariable UUID tenantId,
            @Valid @RequestBody CaneDeliveryRequest request) {
        try {
            return service.register(tenantId, request.millOrganizationId(), request.supplierPartyId(),
                    request.weighbridgeId(), request.vehicleRegistration(), request.grossKilograms(),
                    request.tareKilograms(), request.weighedAt());
        } catch (IllegalArgumentException exception) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, exception.getMessage(), exception);
        }
    }

    @GetMapping
    @PreAuthorize("@tenantPermissionAuthorization.hasPermission(authentication, #p0, 'cane-delivery:read')")
    public List<CaneDeliveryWeighment> list(
            @PathVariable UUID tenantId,
            @RequestParam UUID millOrganizationId) {
        try {
            return service.listForMill(tenantId, millOrganizationId);
        } catch (IllegalArgumentException exception) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, exception.getMessage(), exception);
        }
    }

    /**
     * Bounded alternative for clients that need to traverse large delivery histories.
     * The existing list endpoint remains unchanged for backward compatibility.
     */
    @GetMapping("/page")
    @PreAuthorize("@tenantPermissionAuthorization.hasPermission(authentication, #p0, 'cane-delivery:read')")
    public CaneDeliveryPage page(
            @PathVariable UUID tenantId,
            @RequestParam UUID millOrganizationId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "50") int size) {
        try {
            return service.listForMillPage(tenantId, millOrganizationId, page, size);
        } catch (IllegalArgumentException exception) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, exception.getMessage(), exception);
        } catch (ArithmeticException exception) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Page offset is out of range", exception);
        }
    }

    public record CaneDeliveryRequest(
            @NotNull UUID millOrganizationId,
            @NotNull UUID supplierPartyId,
            @NotNull UUID weighbridgeId,
            @NotBlank String vehicleRegistration,
            @NotNull @DecimalMin("0.0") BigDecimal grossKilograms,
            @NotNull @DecimalMin("0.0") BigDecimal tareKilograms,
            @NotNull Instant weighedAt) {
    }
}
