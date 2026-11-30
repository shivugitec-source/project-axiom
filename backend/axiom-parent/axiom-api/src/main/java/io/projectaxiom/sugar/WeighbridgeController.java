package io.projectaxiom.sugar;

import java.util.List;
import java.util.UUID;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/v1/tenants/{tenantId}/weighbridges")
@Profile("local")
public class WeighbridgeController {
    private final WeighbridgeService service;

    public WeighbridgeController(WeighbridgeService service) {
        this.service = service;
    }

    @PostMapping
    @PreAuthorize("@tenantPermissionAuthorization.hasPermission(authentication, #p0, 'weighbridge:manage')")
    @ResponseStatus(HttpStatus.CREATED)
    public Weighbridge create(@PathVariable UUID tenantId, @Valid @RequestBody WeighbridgeRequest request) {
        try {
            return service.create(tenantId, request.organizationId(), request.code(), request.name());
        } catch (IllegalArgumentException exception) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, exception.getMessage(), exception);
        }
    }

    @GetMapping
    @PreAuthorize("@tenantPermissionAuthorization.hasPermission(authentication, #p0, 'weighbridge:read')")
    public List<Weighbridge> list(
            @PathVariable UUID tenantId,
            @RequestParam UUID organizationId) {
        try {
            return service.list(tenantId, organizationId);
        } catch (IllegalArgumentException exception) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, exception.getMessage(), exception);
        }
    }

    public record WeighbridgeRequest(
            @NotNull UUID organizationId,
            @NotBlank @Size(max = 64) String code,
            @NotBlank @Size(max = 160) String name) {
    }
}
