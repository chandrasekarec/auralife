package com.auralife.api.controller;

import com.auralife.api.service.AdminWorkspaceService;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/customer/documents")
public class CustomerDocumentController {
    private final AdminWorkspaceService service;

    public CustomerDocumentController(AdminWorkspaceService service) { this.service = service; }

    @GetMapping
    public List<Map<String,Object>> approvedDocuments(@AuthenticationPrincipal Jwt jwt) {
        return service.approvedCustomerDocuments(UUID.fromString(jwt.getSubject()));
    }

    @GetMapping("/{documentId}")
    public ResponseEntity<byte[]> document(@PathVariable UUID documentId,@AuthenticationPrincipal Jwt jwt) {
        Map<String,Object> file=service.customerDocument(UUID.fromString(jwt.getSubject()),documentId);
        return ResponseEntity.ok().header(HttpHeaders.CONTENT_DISPOSITION,"attachment; filename=\""+file.get("fileName").toString().replace("\"","")+"\"")
            .header("X-Content-Type-Options","nosniff")
            .contentType(MediaType.parseMediaType(file.get("contentType").toString())).body((byte[])file.get("fileData"));
    }
}
