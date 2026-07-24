package com.docledger.controller;

import com.docledger.model.VerificationResult;
import com.docledger.service.VerificationService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/verify")
@Tag(name = "Verification", description = "Document integrity verification — the primary user-facing service")
public class VerificationController {

    private final VerificationService verificationService;

    public VerificationController(VerificationService verificationService) {
        this.verificationService = verificationService;
    }

    @PostMapping("/document")
    @Operation(summary = "Verify a document's integrity",
            description = "Full verification pipeline: extract canonical content → compute SHA-256 → " +
                    "lookup on ledger → verify Merkle proof → verify ECDSA signature → check batch chain. " +
                    "Returns VERIFIED, CONTENT_TAMPERED, or UNREGISTERED.")
    public ResponseEntity<VerificationResult> verifyDocument(
            @RequestParam("file") MultipartFile file) throws IOException {
        VerificationResult result = verificationService.verifyDocument(
                file.getBytes(), file.getOriginalFilename());
        return ResponseEntity.ok(result);
    }

    @GetMapping("/hash/{contentHash}")
    @Operation(summary = "Check if a content hash exists on the ledger",
            description = "Lightweight existence check — no file upload needed. " +
                    "Useful when you've already computed the hash locally.")
    public ResponseEntity<Map<String, Object>> verifyHash(@PathVariable String contentHash) {
        boolean exists = verificationService.hashExists(contentHash);
        return ResponseEntity.ok(Map.of(
                "contentHash", contentHash,
                "registered", exists,
                "status", exists ? "REGISTERED" : "UNREGISTERED"
        ));
    }
}
