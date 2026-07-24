package com.docledger.controller;

import com.docledger.model.AuditCertificate;
import com.docledger.service.AuditService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/audit")
@Tag(name = "Audit", description = "Audit certificates and compliance reports — connects to Auditor node (read-only)")
public class AuditController {

    private final AuditService auditService;

    public AuditController(AuditService auditService) {
        this.auditService = auditService;
    }

    @GetMapping("/certificate/{contentHash}")
    @Operation(summary = "Generate an audit certificate",
            description = "Produces a self-contained, offline-verifiable JSON certificate. " +
                    "Contains the Merkle proof, ECDSA signature, batch chain, and " +
                    "step-by-step verification instructions. A regulator can verify this " +
                    "without any access to our system — just SHA-256 and ECDSA verification.")
    public ResponseEntity<AuditCertificate> generateCertificate(@PathVariable String contentHash) {
        try {
            AuditCertificate cert = auditService.generateCertificate(contentHash);
            return ResponseEntity.ok(cert);
        } catch (IllegalArgumentException e) {
            return ResponseEntity.notFound().build();
        }
    }
}
