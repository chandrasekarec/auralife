package com.auralife.api.controller;

import com.auralife.api.service.MaintenancePackageService;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
public class MaintenancePackagePortalController {
    private final MaintenancePackageService service;

    public MaintenancePackagePortalController(MaintenancePackageService service) {
        this.service = service;
    }

    @GetMapping("/customer/maintenance-packages")
    @PreAuthorize("hasRole('CUSTOMER')")
    public List<Map<String, Object>> customerPackages(@AuthenticationPrincipal Jwt jwt) {
        return service.customerPackages(UUID.fromString(jwt.getSubject()));
    }

    @GetMapping("/customer/maintenance-packages/{packageId}")
    @PreAuthorize("hasRole('CUSTOMER')")
    public Map<String, Object> customerPackage(@PathVariable UUID packageId,
        @AuthenticationPrincipal Jwt jwt) {
        return service.customerDetail(packageId, UUID.fromString(jwt.getSubject()));
    }

    @GetMapping("/healer/maintenance-packages")
    @PreAuthorize("hasRole('HEALER')")
    public List<Map<String, Object>> healerPackages(@AuthenticationPrincipal Jwt jwt) {
        return service.healerPackages(UUID.fromString(jwt.getSubject()));
    }

    @GetMapping("/healer/maintenance-packages/{packageId}")
    @PreAuthorize("hasRole('HEALER')")
    public Map<String, Object> healerPackage(@PathVariable UUID packageId,
        @AuthenticationPrincipal Jwt jwt) {
        return service.healerDetail(packageId, UUID.fromString(jwt.getSubject()));
    }
}
