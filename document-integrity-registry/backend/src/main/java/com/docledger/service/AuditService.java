package com.docledger.service;

import com.docledger.crypto.MerkleRootSigner;
import com.docledger.crypto.SortedMerkleTree;
import com.docledger.model.AuditCertificate;
import com.docledger.model.DocumentVersion;
import com.docledger.model.MerkleBatch;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.*;
import java.util.stream.Collectors;

/**
 * Audit Service — generates self-contained, offline-verifiable audit certificates
 * and compliance reports.
 */
@Service
public class AuditService {

    private static final Logger log = LoggerFactory.getLogger(AuditService.class);

    private final QueryService queryService;
    private final MerkleRootSigner signer;
    private final ObjectMapper objectMapper;

    private long certificateCounter = 0;

    public AuditService(QueryService queryService, MerkleRootSigner signer, ObjectMapper objectMapper) {
        this.queryService = queryService;
        this.signer = signer;
        this.objectMapper = objectMapper;
    }

    /**
     * Generate a self-contained audit certificate for a document.
     * This certificate can be verified OFFLINE without any access to our system.
     */
    @SuppressWarnings("unchecked")
    public AuditCertificate generateCertificate(String contentHash) {
        // Get document
        Optional<DocumentVersion> docOpt = queryService.getDocumentByHash(contentHash);
        if (docOpt.isEmpty()) {
            throw new IllegalArgumentException("Document not found: " + contentHash);
        }
        DocumentVersion doc = docOpt.get();

        AuditCertificate cert = new AuditCertificate();
        cert.setCertificateId("AUD-" + (++certificateCounter) + "-" + System.currentTimeMillis());
        cert.setGeneratedAt(Instant.now().toString());
        cert.setGeneratedBy("DocuLedger Audit Service");

        // Document info
        AuditCertificate.DocumentInfo docInfo = new AuditCertificate.DocumentInfo();
        docInfo.setDocumentId(doc.getDocumentId());
        docInfo.setContentHash(doc.getContentHash());
        docInfo.setRawFileHash(doc.getRawFileHash());
        docInfo.setDocumentType(doc.getDocumentType());
        docInfo.setVersion(doc.getVersion());
        docInfo.setRegisteredBy(doc.getSubmitterId());
        docInfo.setRegisteredAt(Instant.ofEpochSecond(doc.getTimestamp()).toString());
        docInfo.setStatus(doc.getStatus());
        cert.setDocument(docInfo);

        // Cryptographic proofs
        AuditCertificate.CryptoProofs proofs = new AuditCertificate.CryptoProofs();

        // Merkle proof
        if (doc.getBatchId() != null) {
            Optional<MerkleBatch> batchOpt = queryService.getBatch(doc.getBatchId());
            if (batchOpt.isPresent()) {
                MerkleBatch batch = batchOpt.get();

                // Extract Merkle proof for this document
                try {
                    Map<String, Object> allProofs = objectMapper.readValue(
                            batch.getMerkleProofsJson(),
                            new TypeReference<Map<String, Object>>() {});

                    Object proofObj = allProofs.get(contentHash);
                    if (proofObj != null) {
                        Map<String, Object> proofData = (Map<String, Object>) proofObj;
                        List<Map<String, String>> elements = (List<Map<String, String>>) proofData.get("elements");

                        AuditCertificate.MerkleProofInfo merkleProof = new AuditCertificate.MerkleProofInfo();
                        merkleProof.setLeafHash((String) proofData.get("leafHash"));
                        merkleProof.setSiblings(elements.stream().map(e -> e.get("hash")).collect(Collectors.toList()));
                        merkleProof.setPositions(elements.stream().map(e -> e.get("position")).collect(Collectors.toList()));
                        merkleProof.setRoot(batch.getMerkleRoot());
                        proofs.setMerkleProof(merkleProof);
                    }
                } catch (Exception e) {
                    log.error("Failed to extract Merkle proof for certificate", e);
                }

                // Signature info
                AuditCertificate.SignatureInfo sigInfo = new AuditCertificate.SignatureInfo();
                sigInfo.setAlgorithm("SHA256withECDSA");
                sigInfo.setCurve("P-256 (secp256r1)");
                sigInfo.setSignature(batch.getSubmitterSignature());
                sigInfo.setPublicKey(batch.getSubmitterPublicKey());
                proofs.setRootSignature(sigInfo);
            }
        }

        // Batch chain
        List<MerkleBatch> allBatches = queryService.getAllBatches();
        List<AuditCertificate.BatchChainLink> chainLinks = allBatches.stream()
                .map(b -> {
                    AuditCertificate.BatchChainLink link = new AuditCertificate.BatchChainLink();
                    link.setBatchId(b.getBatchId());
                    link.setMerkleRoot(b.getMerkleRoot());
                    link.setPrevBatchRoot(b.getPrevBatchMerkleRoot());
                    link.setTimestamp(b.getTimestamp());
                    return link;
                })
                .collect(Collectors.toList());
        proofs.setBatchChain(chainLinks);

        cert.setProofs(proofs);

        // Verification steps
        cert.setVerificationSteps(List.of(
                "1. Hash the document using canonical content extraction + SHA-256",
                "2. Compare the computed hash with the contentHash in this certificate",
                "3. Recompute the Merkle leaf from: contentHash || documentId || timestamp || documentType || submitterId",
                "4. Walk the Merkle proof path using the siblings and positions to reconstruct the root",
                "5. Verify the reconstructed root matches the root in this certificate",
                "6. Verify the ECDSA signature on the root using the provided public key",
                "7. (Optional) Walk the batch chain to verify temporal ordering integrity"
        ));

        log.info("Audit certificate generated: {} for document {}", cert.getCertificateId(), contentHash);

        return cert;
    }
}
