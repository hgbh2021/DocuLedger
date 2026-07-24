package com.docledger.model;

import java.util.List;
import java.util.Map;

/**
 * DTO for the full verification result returned by the Verification Service.
 */
public class VerificationResult {

    public enum Status {
        VERIFIED,           // Content hash matches, all proofs pass
        CONTENT_TAMPERED,   // Content hash does NOT match any on-chain record
        UNREGISTERED,       // Content hash not found on-chain at all
        METADATA_CHANGED    // Content intact but raw file hash differs (expected for SharePoint/OS changes)
    }

    private Status status;
    private boolean contentHashMatch;
    private boolean rawFileHashMatch;
    private String rawFileNote;
    private boolean merkleProofValid;
    private boolean signatureValid;
    private boolean batchChainIntact;

    // Hashes
    private String computedContentHash;
    private String computedRawFileHash;
    private String onChainContentHash;
    private String onChainRawFileHash;

    // Document info (if found)
    private DocumentVersion document;
    private List<DocumentVersion> versionHistory;

    // Batch info
    private String batchId;
    private String merkleRoot;

    // Proof details
    private Map<String, Object> merkleProofDetails;

    public VerificationResult() {}

    // Getters and setters
    public Status getStatus() { return status; }
    public void setStatus(Status status) { this.status = status; }

    public boolean isContentHashMatch() { return contentHashMatch; }
    public void setContentHashMatch(boolean contentHashMatch) { this.contentHashMatch = contentHashMatch; }

    public boolean isRawFileHashMatch() { return rawFileHashMatch; }
    public void setRawFileHashMatch(boolean rawFileHashMatch) { this.rawFileHashMatch = rawFileHashMatch; }

    public String getRawFileNote() { return rawFileNote; }
    public void setRawFileNote(String rawFileNote) { this.rawFileNote = rawFileNote; }

    public boolean isMerkleProofValid() { return merkleProofValid; }
    public void setMerkleProofValid(boolean merkleProofValid) { this.merkleProofValid = merkleProofValid; }

    public boolean isSignatureValid() { return signatureValid; }
    public void setSignatureValid(boolean signatureValid) { this.signatureValid = signatureValid; }

    public boolean isBatchChainIntact() { return batchChainIntact; }
    public void setBatchChainIntact(boolean batchChainIntact) { this.batchChainIntact = batchChainIntact; }

    public String getComputedContentHash() { return computedContentHash; }
    public void setComputedContentHash(String computedContentHash) { this.computedContentHash = computedContentHash; }

    public String getComputedRawFileHash() { return computedRawFileHash; }
    public void setComputedRawFileHash(String computedRawFileHash) { this.computedRawFileHash = computedRawFileHash; }

    public String getOnChainContentHash() { return onChainContentHash; }
    public void setOnChainContentHash(String onChainContentHash) { this.onChainContentHash = onChainContentHash; }

    public String getOnChainRawFileHash() { return onChainRawFileHash; }
    public void setOnChainRawFileHash(String onChainRawFileHash) { this.onChainRawFileHash = onChainRawFileHash; }

    public DocumentVersion getDocument() { return document; }
    public void setDocument(DocumentVersion document) { this.document = document; }

    public List<DocumentVersion> getVersionHistory() { return versionHistory; }
    public void setVersionHistory(List<DocumentVersion> versionHistory) { this.versionHistory = versionHistory; }

    public String getBatchId() { return batchId; }
    public void setBatchId(String batchId) { this.batchId = batchId; }

    public String getMerkleRoot() { return merkleRoot; }
    public void setMerkleRoot(String merkleRoot) { this.merkleRoot = merkleRoot; }

    public Map<String, Object> getMerkleProofDetails() { return merkleProofDetails; }
    public void setMerkleProofDetails(Map<String, Object> merkleProofDetails) { this.merkleProofDetails = merkleProofDetails; }
}
