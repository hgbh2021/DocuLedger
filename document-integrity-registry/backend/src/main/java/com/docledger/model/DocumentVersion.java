package com.docledger.model;

import jakarta.persistence.*;
import java.time.Instant;

/**
 * Represents a single version of a document on the ledger.
 * Keyed by contentHash (SHA-256 of canonical content).
 * Version chain: follow prevVersionHash backward to traverse history.
 */
@Entity
@Table(name = "document_versions", indexes = {
        @Index(name = "idx_document_id", columnList = "documentId"),
        @Index(name = "idx_batch_id", columnList = "batchId"),
        @Index(name = "idx_document_type", columnList = "documentType"),
        @Index(name = "idx_timestamp", columnList = "timestamp")
})
public class DocumentVersion {

    @Id
    @Column(length = 64)
    private String contentHash;

    @Column(length = 64)
    private String rawFileHash;

    @Column(nullable = false)
    private String documentId;

    @Column(nullable = false)
    private int version;

    @Column(length = 64)
    private String prevVersionHash;

    @Column(nullable = false)
    private String documentType;

    @Column(nullable = false)
    private String submitterId;

    @Column(length = 100)
    private String submitterOrg;

    @Column(length = 100)
    private String batchId;

    @Column(nullable = false)
    private String status; // ACTIVE, SUPERSEDED, REVOKED

    @Column(nullable = false)
    private long timestamp;

    @Column(length = 500)
    private String originalFileName;

    // Constructors
    public DocumentVersion() {}

    // Getters and setters
    public String getContentHash() { return contentHash; }
    public void setContentHash(String contentHash) { this.contentHash = contentHash; }

    public String getRawFileHash() { return rawFileHash; }
    public void setRawFileHash(String rawFileHash) { this.rawFileHash = rawFileHash; }

    public String getDocumentId() { return documentId; }
    public void setDocumentId(String documentId) { this.documentId = documentId; }

    public int getVersion() { return version; }
    public void setVersion(int version) { this.version = version; }

    public String getPrevVersionHash() { return prevVersionHash; }
    public void setPrevVersionHash(String prevVersionHash) { this.prevVersionHash = prevVersionHash; }

    public String getDocumentType() { return documentType; }
    public void setDocumentType(String documentType) { this.documentType = documentType; }

    public String getSubmitterId() { return submitterId; }
    public void setSubmitterId(String submitterId) { this.submitterId = submitterId; }

    public String getSubmitterOrg() { return submitterOrg; }
    public void setSubmitterOrg(String submitterOrg) { this.submitterOrg = submitterOrg; }

    public String getBatchId() { return batchId; }
    public void setBatchId(String batchId) { this.batchId = batchId; }

    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }

    public long getTimestamp() { return timestamp; }
    public void setTimestamp(long timestamp) { this.timestamp = timestamp; }

    public String getOriginalFileName() { return originalFileName; }
    public void setOriginalFileName(String originalFileName) { this.originalFileName = originalFileName; }
}
