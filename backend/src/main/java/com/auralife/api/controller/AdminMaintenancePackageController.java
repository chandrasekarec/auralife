package com.auralife.api.controller;

import com.auralife.api.dto.MaintenancePackageAssignRequest;
import com.auralife.api.dto.MaintenancePackageConfigRequest;
import com.auralife.api.dto.MaintenancePackageExtensionRequest;
import com.auralife.api.dto.MaintenancePackageStatusRequest;
import com.auralife.api.service.MaintenancePackageService;
import jakarta.validation.Valid;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/admin/maintenance-packages")
@PreAuthorize("hasRole('ADMIN')")
public class AdminMaintenancePackageController {
    private final MaintenancePackageService service;

    public AdminMaintenancePackageController(MaintenancePackageService service) {
        this.service = service;
    }

    @GetMapping
    public Map<String, Object> dashboard(@RequestParam(required = false) String search,
        @RequestParam(required = false) String status,
        @RequestParam(required = false) UUID customerId) {
        Map<String, Object> result = service.dashboard(customerId);
        if (search != null || status != null) {
            result.put("packages", service.packageRows(search, status, customerId));
        }
        return result;
    }

    @GetMapping("/cases")
    public List<Map<String, Object>> cases(@RequestParam(required = false) UUID customerId) {
        return service.eligibleCases(customerId);
    }

    @GetMapping("/configuration")
    public List<Map<String, Object>> configuration() {
        return service.configuration();
    }

    @PutMapping("/configuration")
    public List<Map<String, Object>> updateConfiguration(
        @Valid @RequestBody MaintenancePackageConfigRequest request,
        @AuthenticationPrincipal Jwt jwt) {
        return service.updateConfiguration(request, UUID.fromString(jwt.getSubject()));
    }

    @PostMapping
    public Map<String, Object> assign(@Valid @RequestBody MaintenancePackageAssignRequest request,
        @AuthenticationPrincipal Jwt jwt) {
        return service.assign(request, UUID.fromString(jwt.getSubject()));
    }

    @GetMapping("/reports")
    public Map<String, Object> reports() {
        return service.reports();
    }

    @GetMapping("/{packageId}")
    public Map<String, Object> detail(@PathVariable UUID packageId) {
        return service.detail(packageId);
    }

    @PostMapping("/{packageId}/appointments/{appointmentId}")
    public Map<String, Object> linkAppointment(@PathVariable UUID packageId,
        @PathVariable UUID appointmentId, @AuthenticationPrincipal Jwt jwt) {
        return service.linkAppointment(packageId, appointmentId, UUID.fromString(jwt.getSubject()));
    }

    @PostMapping("/{packageId}/extend")
    public Map<String, Object> extend(@PathVariable UUID packageId,
        @Valid @RequestBody MaintenancePackageExtensionRequest request,
        @AuthenticationPrincipal Jwt jwt) {
        return service.extend(packageId, request, UUID.fromString(jwt.getSubject()));
    }

    @PatchMapping("/{packageId}/status")
    public Map<String, Object> updateStatus(@PathVariable UUID packageId,
        @Valid @RequestBody MaintenancePackageStatusRequest request,
        @AuthenticationPrincipal Jwt jwt) {
        return service.updateStatus(packageId, request, UUID.fromString(jwt.getSubject()));
    }
}
