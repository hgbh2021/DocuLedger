package com.docledger.controller;

import com.docledger.model.DocumentVersion;
import com.docledger.model.MerkleBatch;
import com.docledger.service.QueryService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/query")
@Tag(name = "Query", description = "Read-only queries against the ledger — document lookups, history, batch chain")
public class QueryController {

    private final QueryService queryService;

    public QueryController(QueryService queryService) {
        this.queryService = queryService;
    }

    @GetMapping("/document/{contentHash}")
    @Operation(summary = "Get document by content hash")
    public ResponseEntity<DocumentVersion> getDocument(@PathVariable String contentHash) {
        return queryService.getDocumentByHash(contentHash)
                .map(ResponseEntity::ok)
                .orElse(ResponseEntity.notFound().build());
    }

    @GetMapping("/document/{contentHash}/history")
    @Operation(summary = "Get full version history",
            description = "Follows the prevVersionHash chain backward to build the complete version history.")
    public ResponseEntity<List<DocumentVersion>> getDocumentHistory(@PathVariable String contentHash) {
        List<DocumentVersion> history = queryService.getDocumentHistory(contentHash);
        if (history.isEmpty()) {
            return ResponseEntity.notFound().build();
        }
        return ResponseEntity.ok(history);
    }

    @GetMapping("/document/by-id/{documentId}")
    @Operation(summary = "Get all versions by business document ID")
    public ResponseEntity<List<DocumentVersion>> getByBusinessId(@PathVariable String documentId) {
        List<DocumentVersion> versions = queryService.getDocumentsByBusinessId(documentId);
        return ResponseEntity.ok(versions);
    }

    @GetMapping("/batch/{batchId}")
    @Operation(summary = "Get a Merkle batch by ID")
    public ResponseEntity<MerkleBatch> getBatch(@PathVariable String batchId) {
        return queryService.getBatch(batchId)
                .map(ResponseEntity::ok)
                .orElse(ResponseEntity.notFound().build());
    }

    @GetMapping("/batch/{batchId}/documents")
    @Operation(summary = "List all documents in a specific batch")
    public ResponseEntity<List<DocumentVersion>> getDocumentsInBatch(@PathVariable String batchId) {
        return ResponseEntity.ok(queryService.getDocumentsInBatch(batchId));
    }

    @GetMapping("/batches")
    @Operation(summary = "List all batches (newest first)")
    public ResponseEntity<List<MerkleBatch>> getAllBatches() {
        return ResponseEntity.ok(queryService.getAllBatches());
    }

    @GetMapping("/batch/chain/verify")
    @Operation(summary = "Verify the hash-chain integrity of all batches",
            description = "Walks backward through prevBatchMerkleRoot links, verifying each connection.")
    public ResponseEntity<QueryService.BatchChainVerification> verifyBatchChain() {
        return ResponseEntity.ok(queryService.verifyBatchChain());
    }

    @GetMapping("/documents")
    @Operation(summary = "Query documents with filters")
    public ResponseEntity<List<DocumentVersion>> queryDocuments(
            @RequestParam(required = false) String documentType,
            @RequestParam(required = false) Long from,
            @RequestParam(required = false) Long to) {
        return ResponseEntity.ok(queryService.queryDocuments(documentType, from, to));
    }

    @GetMapping("/stats")
    @Operation(summary = "Get ledger statistics")
    public ResponseEntity<QueryService.LedgerStats> getStats() {
        return ResponseEntity.ok(queryService.getStats());
    }
}
