package com.docledger.service;

import com.docledger.crypto.HashUtil;
import com.docledger.crypto.MerkleRootSigner;
import com.docledger.crypto.SortedMerkleTree;
import com.docledger.model.DocumentVersion;
import com.docledger.model.MerkleBatch;
import com.docledger.repository.DocumentVersionRepository;
import com.docledger.repository.MerkleBatchRepository;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.*;
import java.util.stream.Collectors;

/**
 * Commit Service — builds Merkle trees, signs roots, persists to local store.
 * In production, this would submit to Hyperledger Fabric.
 * Currently uses H2 database as a local ledger replacement.
 */
@Service
public class CommitService {

    private static final Logger log = LoggerFactory.getLogger(CommitService.class);

    private final DocumentVersionRepository documentRepo;
    private final MerkleBatchRepository batchRepo;
    private final MerkleRootSigner signer;
    private final ObjectMapper objectMapper;

    public CommitService(DocumentVersionRepository documentRepo,
                         MerkleBatchRepository batchRepo,
                         MerkleRootSigner signer,
                         ObjectMapper objectMapper) {
        this.documentRepo = documentRepo;
        this.batchRepo = batchRepo;
        this.signer = signer;
        this.objectMapper = objectMapper;
    }

    /**
     * Register a batch of documents.
     * 1. Build sorted Merkle tree from all documents
     * 2. Sign the Merkle root with ECDSA P-256
     * 3. Hash-chain to the previous batch
     * 4. Persist all records
     */
    @Transactional
    public BatchCommitResult commitBatch(List<DocumentRegistrationRequest> requests, String submitterId) {
        long timestamp = Instant.now().getEpochSecond();
        String batchId = "BATCH-" + Instant.now().toString().replace(":", "-");

        // 1. Build leaf inputs and handle versioning
        List<SortedMerkleTree.LeafInput> leafInputs = new ArrayList<>();
        List<DocumentVersion> newVersions = new ArrayList<>();

        for (DocumentRegistrationRequest req : requests) {
            // Check for existing versions of this documentId
            Optional<DocumentVersion> existing = documentRepo.findActiveByDocumentId(req.getDocumentId());

            int version = 1;
            String prevVersionHash = null;

            if (existing.isPresent()) {
                DocumentVersion prev = existing.get();
                version = prev.getVersion() + 1;
                prevVersionHash = prev.getContentHash();

                // Mark previous version as SUPERSEDED
                prev.setStatus("SUPERSEDED");
                documentRepo.save(prev);
            }

            // Check if this exact content hash already exists
            if (documentRepo.findByContentHash(req.getContentHash()).isPresent()) {
                log.warn("Document with contentHash {} already exists, skipping", req.getContentHash());
                continue;
            }

            // Create new document version
            DocumentVersion docVersion = new DocumentVersion();
            docVersion.setContentHash(req.getContentHash());
            docVersion.setRawFileHash(req.getRawFileHash());
            docVersion.setDocumentId(req.getDocumentId());
            docVersion.setVersion(version);
            docVersion.setPrevVersionHash(prevVersionHash);
            docVersion.setDocumentType(req.getDocumentType());
            docVersion.setSubmitterId(submitterId);
            docVersion.setSubmitterOrg("DefaultOrg");
            docVersion.setBatchId(batchId);
            docVersion.setStatus("ACTIVE");
            docVersion.setTimestamp(timestamp);
            docVersion.setOriginalFileName(req.getOriginalFileName());

            newVersions.add(docVersion);

            // Create leaf input for Merkle tree
            leafInputs.add(new SortedMerkleTree.LeafInput(
                    req.getContentHash(),
                    req.getDocumentId(),
                    timestamp,
                    req.getDocumentType(),
                    submitterId
            ));
        }

        if (leafInputs.isEmpty()) {
            throw new IllegalStateException("No new documents to commit (all duplicates)");
        }

        // 2. Build sorted Merkle tree
        SortedMerkleTree.TreeResult treeResult = SortedMerkleTree.buildTree(leafInputs);

        // 3. Sign the Merkle root
        String signature = signer.signRoot(treeResult.getMerkleRoot());

        // 4. Get previous batch for hash-chaining
        Optional<MerkleBatch> prevBatch = batchRepo.findLatestBatch();
        String prevBatchRoot = prevBatch.map(MerkleBatch::getMerkleRoot).orElse(null);

        // 5. Create and save MerkleBatch
        MerkleBatch batch = new MerkleBatch();
        batch.setBatchId(batchId);
        batch.setMerkleRoot(treeResult.getMerkleRoot());
        batch.setPrevBatchMerkleRoot(prevBatchRoot);
        batch.setDocumentCount(newVersions.size());
        batch.setSubmitterSignature(signature);
        batch.setSubmitterPublicKey(signer.getPublicKeyHex());
        batch.setSubmitterId(submitterId);
        batch.setSubmitterOrg("DefaultOrg");
        batch.setTimestamp(timestamp);

        // Serialize document hashes and proofs as JSON
        try {
            List<String> docHashes = newVersions.stream()
                    .map(DocumentVersion::getContentHash)
                    .collect(Collectors.toList());
            batch.setDocumentHashesJson(objectMapper.writeValueAsString(docHashes));
            batch.setLeafHashesJson(objectMapper.writeValueAsString(treeResult.getLeafHashes()));

            // Serialize proofs
            Map<String, Object> proofsMap = new HashMap<>();
            for (Map.Entry<String, SortedMerkleTree.MerkleProofData> entry : treeResult.getProofs().entrySet()) {
                Map<String, Object> proofData = new HashMap<>();
                proofData.put("leafHash", entry.getValue().getLeafHash());
                proofData.put("leafIndex", entry.getValue().getLeafIndex());

                List<Map<String, String>> elements = entry.getValue().getElements().stream()
                        .map(e -> Map.of("hash", e.getHash(), "position", e.getPosition().name()))
                        .collect(Collectors.toList());
                proofData.put("elements", elements);

                proofsMap.put(entry.getKey(), proofData);
            }
            batch.setMerkleProofsJson(objectMapper.writeValueAsString(proofsMap));
        } catch (JsonProcessingException e) {
            throw new RuntimeException("Failed to serialize batch data", e);
        }

        // 6. Save everything
        batchRepo.save(batch);
        documentRepo.saveAll(newVersions);

        log.info("Batch committed: batchId={}, root={}..., docs={}, prevRoot={}",
                batchId, treeResult.getMerkleRoot().substring(0, 16),
                newVersions.size(),
                prevBatchRoot != null ? prevBatchRoot.substring(0, 16) + "..." : "null (genesis)");

        return new BatchCommitResult(batchId, treeResult.getMerkleRoot(), signature,
                newVersions.size(), prevBatchRoot, timestamp);
    }

    /**
     * Register a single document (wraps in a 1-doc batch).
     */
    @Transactional
    public BatchCommitResult commitSingle(DocumentRegistrationRequest request, String submitterId) {
        return commitBatch(List.of(request), submitterId);
    }

    // DTOs
    public static class DocumentRegistrationRequest {
        private String contentHash;
        private String rawFileHash;
        private String documentId;
        private String documentType;
        private String originalFileName;

        public DocumentRegistrationRequest() {}

        public DocumentRegistrationRequest(String contentHash, String rawFileHash,
                                           String documentId, String documentType, String originalFileName) {
            this.contentHash = contentHash;
            this.rawFileHash = rawFileHash;
            this.documentId = documentId;
            this.documentType = documentType;
            this.originalFileName = originalFileName;
        }

        public String getContentHash() { return contentHash; }
        public void setContentHash(String contentHash) { this.contentHash = contentHash; }
        public String getRawFileHash() { return rawFileHash; }
        public void setRawFileHash(String rawFileHash) { this.rawFileHash = rawFileHash; }
        public String getDocumentId() { return documentId; }
        public void setDocumentId(String documentId) { this.documentId = documentId; }
        public String getDocumentType() { return documentType; }
        public void setDocumentType(String documentType) { this.documentType = documentType; }
        public String getOriginalFileName() { return originalFileName; }
        public void setOriginalFileName(String originalFileName) { this.originalFileName = originalFileName; }
    }

    public static class BatchCommitResult {
        private final String batchId;
        private final String merkleRoot;
        private final String signature;
        private final int documentCount;
        private final String prevBatchRoot;
        private final long timestamp;

        public BatchCommitResult(String batchId, String merkleRoot, String signature,
                                 int documentCount, String prevBatchRoot, long timestamp) {
            this.batchId = batchId;
            this.merkleRoot = merkleRoot;
            this.signature = signature;
            this.documentCount = documentCount;
            this.prevBatchRoot = prevBatchRoot;
            this.timestamp = timestamp;
        }

        public String getBatchId() { return batchId; }
        public String getMerkleRoot() { return merkleRoot; }
        public String getSignature() { return signature; }
        public int getDocumentCount() { return documentCount; }
        public String getPrevBatchRoot() { return prevBatchRoot; }
        public long getTimestamp() { return timestamp; }
    }
}
