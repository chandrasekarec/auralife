package com.auralife.api.controller;

import com.auralife.api.dto.InvoiceCreateRequest;
import com.auralife.api.dto.InvoiceAdjustmentRequest;
import com.auralife.api.dto.LedgerPaymentRequest;
import com.auralife.api.dto.RefundRequest;
import com.auralife.api.service.BillingService;
import com.auralife.api.service.BillingDocumentService;
import jakarta.validation.Valid;
import java.time.LocalDate;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/admin/billing")
public class AdminBillingController {
    private final BillingService billing;
    private final BillingDocumentService documents;
    public AdminBillingController(BillingService billing,BillingDocumentService documents) {
        this.billing=billing;this.documents=documents;
    }

    @GetMapping("/summary")
    public Map<String,Object> summary(@RequestParam(required=false) LocalDate from,
        @RequestParam(required=false) LocalDate to) { return billing.summary(from,to); }

    @GetMapping("/invoices")
    public Map<String,Object> invoices(@RequestParam(defaultValue="0") int page,
        @RequestParam(defaultValue="25") int size,@RequestParam(required=false) String search,
        @RequestParam(required=false) String status) { return billing.invoices(page,size,search,status); }

    @GetMapping("/invoices/{invoiceId}")
    public Map<String,Object> invoiceDetail(@PathVariable UUID invoiceId) {
        return billing.invoiceDetail(invoiceId);
    }

    @GetMapping(value="/invoices/{invoiceId}/pdf",produces=MediaType.APPLICATION_PDF_VALUE)
    public ResponseEntity<byte[]> invoicePdf(@PathVariable UUID invoiceId) {
        return ResponseEntity.ok().header(HttpHeaders.CONTENT_DISPOSITION,
            "attachment; filename=\"invoice-"+invoiceId+".pdf\"")
            .contentType(MediaType.APPLICATION_PDF).body(documents.invoicePdf(invoiceId));
    }

    @GetMapping(value="/payments/{paymentId}/receipt.pdf",produces=MediaType.APPLICATION_PDF_VALUE)
    public ResponseEntity<byte[]> receiptPdf(@PathVariable UUID paymentId) {
        return ResponseEntity.ok().header(HttpHeaders.CONTENT_DISPOSITION,
            "attachment; filename=\"receipt-"+paymentId+".pdf\"")
            .contentType(MediaType.APPLICATION_PDF).body(documents.receiptPdf(paymentId));
    }

    @GetMapping("/customers/{customerId}")
    public Map<String,Object> customerLedger(@PathVariable UUID customerId) {
        return billing.customerLedger(customerId);
    }

    @GetMapping("/payments")
    public java.util.List<Map<String,Object>> payments(@RequestParam(required=false) String status) {
        return billing.payments(status);
    }

    @GetMapping("/refunds")
    public java.util.List<Map<String,Object>> refunds(@RequestParam(required=false) String status) {
        return billing.refunds(status);
    }

    @PostMapping("/invoices")
    public Map<String,Object> createInvoice(@Valid @RequestBody InvoiceCreateRequest request,
        @AuthenticationPrincipal Jwt jwt) { return billing.createInvoice(request,UUID.fromString(jwt.getSubject())); }

    @PatchMapping("/invoices/{invoiceId}/cancel")
    public Map<String,Object> cancelInvoice(@PathVariable UUID invoiceId,
        @RequestBody Map<String,String> request,@AuthenticationPrincipal Jwt jwt) {
        return billing.cancelInvoice(invoiceId,request.get("reason"),UUID.fromString(jwt.getSubject()));
    }

    @PostMapping("/invoices/adjustments")
    public Map<String,Object> adjustInvoice(@Valid @RequestBody InvoiceAdjustmentRequest request,
        @AuthenticationPrincipal Jwt jwt) {
        return billing.recordAdjustment(request,UUID.fromString(jwt.getSubject()));
    }

    @PostMapping("/payments")
    public Map<String,Object> recordPayment(@Valid @RequestBody LedgerPaymentRequest request,
        @RequestHeader(value="Idempotency-Key",required=false) String idempotencyKey,
        @AuthenticationPrincipal Jwt jwt) { return billing.recordPayment(request,UUID.fromString(jwt.getSubject()),idempotencyKey); }

    @PostMapping("/payments/{paymentId}/verify")
    public Map<String,Object> verifyPayment(@PathVariable UUID paymentId,
        @RequestBody Map<String,String> request,@AuthenticationPrincipal Jwt jwt) {
        return billing.verifyPayment(paymentId,request.get("transactionReference"),UUID.fromString(jwt.getSubject()));
    }

    @PostMapping("/refunds")
    public Map<String,Object> requestRefund(@Valid @RequestBody RefundRequest request,
        @AuthenticationPrincipal Jwt jwt) { return billing.requestRefund(request,UUID.fromString(jwt.getSubject())); }

    @PatchMapping("/refunds/{refundId}")
    public Map<String,Object> updateRefund(@PathVariable UUID refundId,
        @RequestBody Map<String,String> request,@AuthenticationPrincipal Jwt jwt) {
        return billing.updateRefund(refundId,request.get("status"),request.get("refundReference"),UUID.fromString(jwt.getSubject()));
    }

    @GetMapping("/ledger")
    public Map<String,Object> ledger(@RequestParam(defaultValue="0") int page,
        @RequestParam(defaultValue="25") int size,@RequestParam(required=false) LocalDate from,
        @RequestParam(required=false) LocalDate to,@RequestParam(required=false) String search,
        @RequestParam(required=false) String method,@RequestParam(required=false) String status,
        @RequestParam(required=false) UUID caseEpisodeId) {
        return billing.ledger(page,size,from,to,search,method,status,caseEpisodeId);
    }

    @GetMapping(value="/ledger/export",produces="text/csv")
    public ResponseEntity<String> exportLedger(@RequestParam(required=false) LocalDate from,
        @RequestParam(required=false) LocalDate to,@RequestParam(required=false) String search,
        @RequestParam(required=false) String method,@RequestParam(required=false) String status) {
        StringBuilder csv=new StringBuilder("Date,Transaction ID,Customer,Invoice,Type,Debit,Credit,Running Balance,Method,Reference,Status,Description\r\n");
        int page=0,total;
        do {
            Map<String,Object> result=billing.ledger(page,100,from,to,search,method,status);
            total=(int)result.get("totalPages");
            for(Object item:(java.util.List<?>)result.get("content")) {
                Map<?,?> row=(Map<?,?>)item;
                csv.append(cell(row.get("date"))).append(',').append(cell(row.get("transactionId"))).append(',')
                    .append(cell(row.get("customerName"))).append(',')
                    .append(cell(row.get("invoiceNumber"))).append(',').append(cell(row.get("type"))).append(',')
                    .append(cell(row.get("debit"))).append(',').append(cell(row.get("credit"))).append(',')
                    .append(cell(row.get("balance"))).append(',').append(cell(row.get("method"))).append(',')
                    .append(cell(row.get("reference"))).append(',').append(cell(row.get("status"))).append(',')
                    .append(cell(row.get("description"))).append("\r\n");
            }
            page++;
        } while(page<total);
        return ResponseEntity.ok().header(HttpHeaders.CONTENT_DISPOSITION,"attachment; filename=auralife-ledger.csv")
            .contentType(MediaType.parseMediaType("text/csv")).body(csv.toString());
    }

    private String cell(Object value) {
        if(value==null)return "\"\"";
        return "\""+value.toString().replace("\"","\"\"").replaceAll("[\\r\\n]"," ")+"\"";
    }
}
