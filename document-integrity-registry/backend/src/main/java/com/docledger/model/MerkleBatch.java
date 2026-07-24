package com.docledger.model;

import jakarta.persistence.*;

/**
 * Represents a batch of documents anchored by a Merkle root.
 * Hash-chained: each batch stores the previous batch's Merkle root
 * to create an append-only chain of batches.
 */
@Entity
@Table(name = "merkle_batches", indexes = {
        @Index(name = "idx_batch_timestamp", columnList = "timestamp")
})
public class MerkleBatch {

    @Id
    @Column(length = 100)
    private String batchId;

    @Column(nullable = false, length = 64)
    private String merkleRoot;

    @Column(length = 64)
    private String prevBatchMerkleRoot;

    @Column(nullable = false)
    private int documentCount;

    @Column(nullable = false, length = 2000)
    private String submitterSignature;

    @Column(nullable = false, length = 500)
    private String submitterPublicKey;

    @Column(nullable = false)
    private String submitterId;

    @Column(length = 100)
    private String submitterOrg;

    @Column(nullable = false)
    private long timestamp;

    @Column(length = 10000)
    private String documentHashesJson; // JSON array of contentHashes in this batch

    @Column(length = 20000)
    private String merkleProofsJson; // JSON map of contentHash → proof elements

    @Column(length = 20000)
    private String leafHashesJson; // JSON array of leaf hashes (for tree reconstruction)

    // Constructors
    public MerkleBatch() {}

    // Getters and setters
    public String getBatchId() { return batchId; }
    public void setBatchId(String batchId) { this.batchId = batchId; }

    public String getMerkleRoot() { return merkleRoot; }
    public void setMerkleRoot(String merkleRoot) { this.merkleRoot = merkleRoot; }

    public String getPrevBatchMerkleRoot() { return prevBatchMerkleRoot; }
    public void setPrevBatchMerkleRoot(String prevBatchMerkleRoot) { this.prevBatchMerkleRoot = prevBatchMerkleRoot; }

    public int getDocumentCount() { return documentCount; }
    public void setDocumentCount(int documentCount) { this.documentCount = documentCount; }

    public String getSubmitterSignature() { return submitterSignature; }
    public void setSubmitterSignature(String submitterSignature) { this.submitterSignature = submitterSignature; }

    public String getSubmitterPublicKey() { return submitterPublicKey; }
    public void setSubmitterPublicKey(String submitterPublicKey) { this.submitterPublicKey = submitterPublicKey; }

    public String getSubmitterId() { return submitterId; }
    public void setSubmitterId(String submitterId) { this.submitterId = submitterId; }

    public String getSubmitterOrg() { return submitterOrg; }
    public void setSubmitterOrg(String submitterOrg) { this.submitterOrg = submitterOrg; }

    public long getTimestamp() { return timestamp; }
    public void setTimestamp(long timestamp) { this.timestamp = timestamp; }

    public String getDocumentHashesJson() { return documentHashesJson; }
    public void setDocumentHashesJson(String documentHashesJson) { this.documentHashesJson = documentHashesJson; }

    public String getMerkleProofsJson() { return merkleProofsJson; }
    public void setMerkleProofsJson(String merkleProofsJson) { this.merkleProofsJson = merkleProofsJson; }

    public String getLeafHashesJson() { return leafHashesJson; }
    public void setLeafHashesJson(String leafHashesJson) { this.leafHashesJson = leafHashesJson; }
}
