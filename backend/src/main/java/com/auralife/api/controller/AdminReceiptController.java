package com.auralife.api.controller;

import com.auralife.api.service.BillingDocumentService;
import com.auralife.api.service.ReceiptService;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/admin/receipts")
public class AdminReceiptController {
    private final ReceiptService receipts;
    private final BillingDocumentService documents;

    public AdminReceiptController(ReceiptService receipts, BillingDocumentService documents) {
        this.receipts=receipts;
        this.documents=documents;
    }

    @GetMapping
    public Map<String,Object> dashboard(
        @RequestParam(required=false) String search,
        @RequestParam(required=false) String from,
        @RequestParam(required=false) String to) {
        return receipts.dashboard(search,from,to);
    }

    @GetMapping("/settings")
    public Map<String,Object> settings(){return receipts.settings();}

    @PutMapping("/settings")
    public Map<String,Object> updateSettings(@RequestBody Map<String,Object> request,
        @AuthenticationPrincipal Jwt jwt){
        return receipts.updateSettings(request,UUID.fromString(jwt.getSubject()));
    }

    @PostMapping("/payments/{paymentId}/resend")
    public Map<String,Object> resend(@PathVariable UUID paymentId,
        @AuthenticationPrincipal Jwt jwt){
        receipts.resend(paymentId,UUID.fromString(jwt.getSubject()));
        return Map.of("paymentId",paymentId,"status","QUEUED");
    }

    @PostMapping("/payments/{paymentId}/generate")
    public Map<String,Object> generate(@PathVariable UUID paymentId,
        @AuthenticationPrincipal Jwt jwt){
        return receipts.ensureReceipt(paymentId,UUID.fromString(jwt.getSubject()));
    }

    @GetMapping(value="/payments/{paymentId}/pdf",produces=MediaType.APPLICATION_PDF_VALUE)
    public ResponseEntity<byte[]> pdf(@PathVariable UUID paymentId){
        return ResponseEntity.ok()
            .header(HttpHeaders.CONTENT_DISPOSITION,"attachment; filename=\"auralife-receipt-"+paymentId+".pdf\"")
            .contentType(MediaType.APPLICATION_PDF)
            .body(documents.receiptPdf(paymentId));
    }
}
