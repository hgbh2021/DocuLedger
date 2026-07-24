package com.docledger.controller;

import com.docledger.model.HashResult;
import com.docledger.service.BatchSchedulerService;
import com.docledger.service.CommitService;
import com.docledger.service.HashingService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/commit")
@Tag(name = "Commit", description = "Register documents on the ledger — builds Merkle trees, signs roots, persists")
public class CommitController {

    private final CommitService commitService;
    private final HashingService hashingService;
    private final BatchSchedulerService batchScheduler;

    public CommitController(CommitService commitService, HashingService hashingService,
                            BatchSchedulerService batchScheduler) {
        this.commitService = commitService;
        this.hashingService = hashingService;
        this.batchScheduler = batchScheduler;
    }

    @PostMapping("/single")
    @Operation(summary = "Register a single document immediately",
            description = "Uploads a document, hashes it, and commits it immediately as a 1-document batch. " +
                    "Builds a Merkle tree (single leaf), signs the root with ECDSA P-256.")
    public ResponseEntity<CommitService.BatchCommitResult> commitSingle(
            @RequestParam("file") MultipartFile file,
            @RequestParam("documentId") String documentId,
            @RequestParam(value = "documentType", defaultValue = "general") String documentType,
            @RequestParam(value = "submitterId", defaultValue = "default-user") String submitterId
    ) throws IOException {
        // Hash the file
        HashResult hashResult = hashingService.generateHash(file.getBytes(), file.getOriginalFilename());

        // Build registration request
        CommitService.DocumentRegistrationRequest request = new CommitService.DocumentRegistrationRequest(
                hashResult.getContentHash(),
                hashResult.getRawFileHash(),
                documentId,
                documentType,
                file.getOriginalFilename()
        );

        // Commit immediately
        CommitService.BatchCommitResult result = commitService.commitSingle(request, submitterId);
        return ResponseEntity.ok(result);
    }

    @PostMapping("/batch")
    @Operation(summary = "Register multiple documents as a batch",
            description = "Uploads multiple documents, hashes each, builds a sorted Merkle tree, " +
                    "signs the root, and commits all as a single batch transaction.")
    public ResponseEntity<CommitService.BatchCommitResult> commitBatch(
            @RequestParam("files") List<MultipartFile> files,
            @RequestParam("documentIds") List<String> documentIds,
            @RequestParam(value = "documentTypes", required = false) List<String> documentTypes,
            @RequestParam(value = "submitterId", defaultValue = "default-user") String submitterId
    ) throws IOException {
        if (files.size() != documentIds.size()) {
            return ResponseEntity.badRequest().build();
        }

        List<CommitService.DocumentRegistrationRequest> requests = new ArrayList<>();

        for (int i = 0; i < files.size(); i++) {
            MultipartFile file = files.get(i);
            HashResult hashResult = hashingService.generateHash(file.getBytes(), file.getOriginalFilename());

            String docType = (documentTypes != null && i < documentTypes.size())
                    ? documentTypes.get(i) : "general";

            requests.add(new CommitService.DocumentRegistrationRequest(
                    hashResult.getContentHash(),
                    hashResult.getRawFileHash(),
                    documentIds.get(i),
                    docType,
                    file.getOriginalFilename()
            ));
        }

        CommitService.BatchCommitResult result = commitService.commitBatch(requests, submitterId);
        return ResponseEntity.ok(result);
    }

    @PostMapping("/queue")
    @Operation(summary = "Queue a document for the next scheduled batch",
            description = "Adds a document to the pending queue. It will be included in the next batch " +
                    "when the timer fires (default: 30s) or when the queue reaches the max size.")
    public ResponseEntity<BatchSchedulerService.QueueResult> queueDocument(
            @RequestParam("file") MultipartFile file,
            @RequestParam("documentId") String documentId,
            @RequestParam(value = "documentType", defaultValue = "general") String documentType,
            @RequestParam(value = "submitterId", defaultValue = "default-user") String submitterId
    ) throws IOException {
        HashResult hashResult = hashingService.generateHash(file.getBytes(), file.getOriginalFilename());

        CommitService.DocumentRegistrationRequest request = new CommitService.DocumentRegistrationRequest(
                hashResult.getContentHash(),
                hashResult.getRawFileHash(),
                documentId,
                documentType,
                file.getOriginalFilename()
        );

        BatchSchedulerService.QueueResult result = batchScheduler.queueDocument(request, submitterId);
        return ResponseEntity.ok(result);
    }

    @PostMapping("/flush")
    @Operation(summary = "Force flush the pending queue",
            description = "Immediately commits all queued documents as a batch, regardless of timer or count.")
    public ResponseEntity<CommitService.BatchCommitResult> flushQueue() {
        CommitService.BatchCommitResult result = batchScheduler.flushQueue();
        if (result == null) {
            return ResponseEntity.ok().build();
        }
        return ResponseEntity.ok(result);
    }

    @GetMapping("/queue/status")
    @Operation(summary = "Get the current queue status")
    public ResponseEntity<Map<String, Object>> getQueueStatus() {
        return ResponseEntity.ok(Map.of(
                "pendingDocuments", batchScheduler.getQueueSize()
        ));
    }
}
