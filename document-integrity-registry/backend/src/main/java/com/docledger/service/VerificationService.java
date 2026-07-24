package com.docledger.service;

import com.docledger.crypto.MerkleRootSigner;
import com.docledger.crypto.SortedMerkleTree;
import com.docledger.model.DocumentVersion;
import com.docledger.model.HashResult;
import com.docledger.model.MerkleBatch;
import com.docledger.model.VerificationResult;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.util.*;

/**
 * Verification Service — orchestrates hash generation, chain lookup, and proof verification.
 * This is the primary user-facing service for document integrity checking.
 */
@Service
public class VerificationService {

    private static final Logger log = LoggerFactory.getLogger(VerificationService.class);

    private final HashingService hashingService;
    private final QueryService queryService;
    private final MerkleRootSigner signer;
    private final ObjectMapper objectMapper;

    public VerificationService(HashingService hashingService, QueryService queryService,
                               MerkleRootSigner signer, ObjectMapper objectMapper) {
        this.hashingService = hashingService;
        this.queryService = queryService;
        this.signer = signer;
        this.objectMapper = objectMapper;
    }

    /**
     * Full document verification pipeline:
     * 1. Extract canonical content and compute hash
     * 2. Look up hash on the local ledger
     * 3. Verify Merkle proof against stored root
     * 4. Verify ECDSA signature on root
     * 5. Verify batch chain integrity
     */
    public VerificationResult verifyDocument(byte[] fileBytes, String fileName) throws IOException {
        VerificationResult result = new VerificationResult();

        // Step 1: Hash the document
        HashResult hashResult = hashingService.generateHash(fileBytes, fileName);
        result.setComputedContentHash(hashResult.getContentHash());
        result.setComputedRawFileHash(hashResult.getRawFileHash());

        // Step 2: Look up on the ledger
        Optional<DocumentVersion> docOpt = queryService.getDocumentByHash(hashResult.getContentHash());

        if (docOpt.isEmpty()) {
            // Document not found — could be unregistered or tampered
            result.setStatus(VerificationResult.Status.UNREGISTERED);
            result.setContentHashMatch(false);
            result.setRawFileHashMatch(false);
            result.setMerkleProofValid(false);
            result.setSignatureValid(false);
            result.setBatchChainIntact(false);
            log.info("Verification result: UNREGISTERED — contentHash={}... not found",
                    hashResult.getContentHash().substring(0, 16));
            return result;
        }

        DocumentVersion doc = docOpt.get();
        result.setDocument(doc);
        result.setContentHashMatch(true);
        result.setOnChainContentHash(doc.getContentHash());
        result.setOnChainRawFileHash(doc.getRawFileHash());

        // Check raw file hash (supplementary — metadata changes are expected)
        boolean rawMatch = hashResult.getRawFileHash().equals(doc.getRawFileHash());
        result.setRawFileHashMatch(rawMatch);
        if (!rawMatch) {
            result.setRawFileNote("File metadata differs from original. This is expected when " +
                    "documents pass through SharePoint, email, or different operating systems. " +
                    "Content integrity is confirmed.");
        }

        // Step 3: Verify Merkle proof
        if (doc.getBatchId() != null) {
            Optional<MerkleBatch> batchOpt = queryService.getBatch(doc.getBatchId());
            if (batchOpt.isPresent()) {
                MerkleBatch batch = batchOpt.get();
                result.setBatchId(batch.getBatchId());
                result.setMerkleRoot(batch.getMerkleRoot());

                // Deserialize and verify Merkle proof
                boolean proofValid = verifyMerkleProof(doc.getContentHash(), batch);
                result.setMerkleProofValid(proofValid);

                // Step 4: Verify ECDSA signature on Merkle root
                boolean sigValid = signer.verifySignature(batch.getMerkleRoot(), batch.getSubmitterSignature());
                result.setSignatureValid(sigValid);

                // Build proof details for response
                Map<String, Object> proofDetails = new HashMap<>();
                proofDetails.put("batchId", batch.getBatchId());
                proofDetails.put("merkleRoot", batch.getMerkleRoot());
                proofDetails.put("documentCount", batch.getDocumentCount());
                proofDetails.put("signatureAlgorithm", signer.getAlgorithmDescription());
                result.setMerkleProofDetails(proofDetails);
            }
        }

        // Step 5: Verify batch chain
        QueryService.BatchChainVerification chainVerification = queryService.verifyBatchChain();
        result.setBatchChainIntact(chainVerification.isIntact());

        // Step 6: Get version history
        List<DocumentVersion> history = queryService.getDocumentHistory(doc.getContentHash());
        result.setVersionHistory(history);

        // Determine final status
        if (result.isContentHashMatch() && result.isMerkleProofValid() && result.isSignatureValid()) {
            result.setStatus(VerificationResult.Status.VERIFIED);
        } else {
            result.setStatus(VerificationResult.Status.CONTENT_TAMPERED);
        }

        log.info("Verification result: {} — contentMatch={}, rawMatch={}, proofValid={}, sigValid={}",
                result.getStatus(), result.isContentHashMatch(), result.isRawFileHashMatch(),
                result.isMerkleProofValid(), result.isSignatureValid());

        return result;
    }

    /**
     * Verify a Merkle proof for a specific document within a batch.
     */
    @SuppressWarnings("unchecked")
    private boolean verifyMerkleProof(String contentHash, MerkleBatch batch) {
        try {
            if (batch.getMerkleProofsJson() == null) {
                log.warn("No Merkle proof data available for batch {}", batch.getBatchId());
                return false;
            }

            Map<String, Object> allProofs = objectMapper.readValue(
                    batch.getMerkleProofsJson(),
                    new TypeReference<Map<String, Object>>() {});

            Object proofObj = allProofs.get(contentHash);
            if (proofObj == null) {
                log.warn("No proof found for contentHash {} in batch {}", contentHash, batch.getBatchId());
                return false;
            }

            Map<String, Object> proofData = (Map<String, Object>) proofObj;
            String leafHash = (String) proofData.get("leafHash");
            List<Map<String, String>> elements = (List<Map<String, String>>) proofData.get("elements");

            List<SortedMerkleTree.ProofElement> proofElements = elements.stream()
                    .map(e -> new SortedMerkleTree.ProofElement(
                            e.get("hash"),
                            SortedMerkleTree.ProofElement.Position.valueOf(e.get("position"))))
                    .toList();

            return SortedMerkleTree.verifyProof(leafHash, proofElements, batch.getMerkleRoot());
        } catch (Exception e) {
            log.error("Failed to verify Merkle proof for contentHash {}", contentHash, e);
            return false;
        }
    }

    /**
     * Lightweight check: does this content hash exist on the ledger?
     */
    public boolean hashExists(String contentHash) {
        return queryService.getDocumentByHash(contentHash).isPresent();
    }
}
