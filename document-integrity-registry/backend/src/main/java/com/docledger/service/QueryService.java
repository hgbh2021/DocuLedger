package com.docledger.service;

import com.docledger.model.DocumentVersion;
import com.docledger.model.MerkleBatch;
import com.docledger.repository.DocumentVersionRepository;
import com.docledger.repository.MerkleBatchRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Query Service — read-only queries against the local ledger.
 */
@Service
public class QueryService {

    private static final Logger log = LoggerFactory.getLogger(QueryService.class);

    private final DocumentVersionRepository documentRepo;
    private final MerkleBatchRepository batchRepo;

    public QueryService(DocumentVersionRepository documentRepo, MerkleBatchRepository batchRepo) {
        this.documentRepo = documentRepo;
        this.batchRepo = batchRepo;
    }

    /**
     * Get a document by its content hash.
     */
    public Optional<DocumentVersion> getDocumentByHash(String contentHash) {
        return documentRepo.findByContentHash(contentHash);
    }

    /**
     * Get the full version history of a document by following prevVersionHash chain.
     */
    public List<DocumentVersion> getDocumentHistory(String contentHash) {
        List<DocumentVersion> history = new ArrayList<>();
        String currentHash = contentHash;

        // Walk backward through prevVersionHash
        while (currentHash != null) {
            Optional<DocumentVersion> doc = documentRepo.findByContentHash(currentHash);
            if (doc.isPresent()) {
                history.add(doc.get());
                currentHash = doc.get().getPrevVersionHash();
            } else {
                break;
            }
        }

        return history;
    }

    /**
     * Get all versions of a document by its business ID.
     */
    public List<DocumentVersion> getDocumentsByBusinessId(String documentId) {
        return documentRepo.findAllVersionsByDocumentId(documentId);
    }

    /**
     * Get a Merkle batch by ID.
     */
    public Optional<MerkleBatch> getBatch(String batchId) {
        return batchRepo.findById(batchId);
    }

    /**
     * Get all batches ordered by timestamp (newest first).
     */
    public List<MerkleBatch> getAllBatches() {
        return batchRepo.findAllOrderByTimestampDesc();
    }

    /**
     * Get the latest batch.
     */
    public Optional<MerkleBatch> getLatestBatch() {
        return batchRepo.findLatestBatch();
    }

    /**
     * Get all documents in a specific batch.
     */
    public List<DocumentVersion> getDocumentsInBatch(String batchId) {
        return documentRepo.findByBatchId(batchId);
    }

    /**
     * Verify the batch hash-chain integrity.
     * Walk backward from the latest batch, verifying each prevBatchMerkleRoot link.
     */
    public BatchChainVerification verifyBatchChain() {
        List<MerkleBatch> batches = batchRepo.findAllOrderByTimestampDesc();

        if (batches.isEmpty()) {
            return new BatchChainVerification(true, 0, "No batches to verify");
        }

        int verifiedLinks = 0;

        for (int i = 0; i < batches.size() - 1; i++) {
            MerkleBatch current = batches.get(i);
            MerkleBatch previous = batches.get(i + 1);

            // Verify that current batch's prevBatchMerkleRoot matches the previous batch's merkleRoot
            if (current.getPrevBatchMerkleRoot() == null) {
                // This should only happen for the first batch if the chain is intact
                if (i < batches.size() - 1) {
                    return new BatchChainVerification(false, verifiedLinks,
                            "Broken chain at batch " + current.getBatchId() + ": missing prevBatchMerkleRoot");
                }
            } else if (!current.getPrevBatchMerkleRoot().equals(previous.getMerkleRoot())) {
                return new BatchChainVerification(false, verifiedLinks,
                        "Chain broken between batch " + current.getBatchId() + " and " + previous.getBatchId());
            }

            verifiedLinks++;
        }

        // Check genesis batch has no prevBatchMerkleRoot
        MerkleBatch genesis = batches.get(batches.size() - 1);
        if (genesis.getPrevBatchMerkleRoot() != null) {
            return new BatchChainVerification(false, verifiedLinks,
                    "Genesis batch " + genesis.getBatchId() + " has unexpected prevBatchMerkleRoot");
        }

        return new BatchChainVerification(true, verifiedLinks + 1,
                "All " + batches.size() + " batches verified, chain intact");
    }

    /**
     * Get documents by type and optional time range.
     */
    public List<DocumentVersion> queryDocuments(String documentType, Long fromTimestamp, Long toTimestamp) {
        if (fromTimestamp != null && toTimestamp != null) {
            List<DocumentVersion> results = documentRepo.findByTimestampRange(fromTimestamp, toTimestamp);
            if (documentType != null) {
                results.removeIf(d -> !d.getDocumentType().equals(documentType));
            }
            return results;
        }

        if (documentType != null) {
            return documentRepo.findByDocumentType(documentType);
        }

        return documentRepo.findAll();
    }

    /**
     * Get total document and batch counts.
     */
    public LedgerStats getStats() {
        return new LedgerStats(
                documentRepo.count(),
                batchRepo.count(),
                documentRepo.count() // Approximate active count
        );
    }

    // Inner DTOs
    public static class BatchChainVerification {
        private final boolean intact;
        private final int verifiedBatches;
        private final String message;

        public BatchChainVerification(boolean intact, int verifiedBatches, String message) {
            this.intact = intact;
            this.verifiedBatches = verifiedBatches;
            this.message = message;
        }

        public boolean isIntact() { return intact; }
        public int getVerifiedBatches() { return verifiedBatches; }
        public String getMessage() { return message; }
    }

    public static class LedgerStats {
        private final long totalDocuments;
        private final long totalBatches;
        private final long activeDocuments;

        public LedgerStats(long totalDocuments, long totalBatches, long activeDocuments) {
            this.totalDocuments = totalDocuments;
            this.totalBatches = totalBatches;
            this.activeDocuments = activeDocuments;
        }

        public long getTotalDocuments() { return totalDocuments; }
        public long getTotalBatches() { return totalBatches; }
        public long getActiveDocuments() { return activeDocuments; }
    }
}
