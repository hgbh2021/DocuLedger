package com.docledger.controller;

import com.docledger.model.HashResult;
import com.docledger.service.HashingService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;

@RestController
@RequestMapping("/api/v1/hash")
@Tag(name = "Hashing", description = "Canonical content extraction and SHA-256 hashing — stateless, can run offline")
public class HashController {

    private final HashingService hashingService;

    public HashController(HashingService hashingService) {
        this.hashingService = hashingService;
    }

    @PostMapping("/generate")
    @Operation(summary = "Generate hash for a document",
            description = "Extracts canonical content (strips OS/app metadata), then computes SHA-256. " +
                    "Returns both content hash (metadata-immune) and raw file hash (exact-byte).")
    public ResponseEntity<HashResult> generateHash(@RequestParam("file") MultipartFile file) throws IOException {
        HashResult result = hashingService.generateHash(file.getBytes(), file.getOriginalFilename());
        return ResponseEntity.ok(result);
    }

    @PostMapping("/compare")
    @Operation(summary = "Compare two documents",
            description = "Checks if two documents have the same canonical content, " +
                    "even if their file metadata differs (e.g., saved from different OS/apps).")
    public ResponseEntity<HashingService.CompareResult> compare(
            @RequestParam("file1") MultipartFile file1,
            @RequestParam("file2") MultipartFile file2) throws IOException {
        HashingService.CompareResult result = hashingService.compare(
                file1.getBytes(), file1.getOriginalFilename(),
                file2.getBytes(), file2.getOriginalFilename());
        return ResponseEntity.ok(result);
    }
}
