package com.docledger.model;

import java.util.List;
import java.util.Map;

/**
 * Self-contained audit certificate that can be verified OFFLINE
 * without any access to the blockchain, our APIs, or our system.
 *
 * A regulator only needs: the document, this certificate, and
 * SHA-256 + ECDSA verification (available in any language).
 */
public class AuditCertificate {

    private String certificateId;
    private String generatedAt;
    private String generatedBy;

    // Document details
    private DocumentInfo document;

    // Cryptographic proofs
    private CryptoProofs proofs;

    // Human-readable verification steps
    private List<String> verificationSteps;

    public AuditCertificate() {}

    // Inner classes for structured data
    public static class DocumentInfo {
        private String documentId;
        private String contentHash;
        private String rawFileHash;
        private String documentType;
        private int version;
        private String registeredBy;
        private String registeredAt;
        private String status;

        public DocumentInfo() {}

        public String getDocumentId() { return documentId; }
        public void setDocumentId(String documentId) { this.documentId = documentId; }
        public String getContentHash() { return contentHash; }
        public void setContentHash(String contentHash) { this.contentHash = contentHash; }
        public String getRawFileHash() { return rawFileHash; }
        public void setRawFileHash(String rawFileHash) { this.rawFileHash = rawFileHash; }
        public String getDocumentType() { return documentType; }
        public void setDocumentType(String documentType) { this.documentType = documentType; }
        public int getVersion() { return version; }
        public void setVersion(int version) { this.version = version; }
        public String getRegisteredBy() { return registeredBy; }
        public void setRegisteredBy(String registeredBy) { this.registeredBy = registeredBy; }
        public String getRegisteredAt() { return registeredAt; }
        public void setRegisteredAt(String registeredAt) { this.registeredAt = registeredAt; }
        public String getStatus() { return status; }
        public void setStatus(String status) { this.status = status; }
    }

    public static class CryptoProofs {
        private MerkleProofInfo merkleProof;
        private SignatureInfo rootSignature;
        private List<BatchChainLink> batchChain;

        public CryptoProofs() {}

        public MerkleProofInfo getMerkleProof() { return merkleProof; }
        public void setMerkleProof(MerkleProofInfo merkleProof) { this.merkleProof = merkleProof; }
        public SignatureInfo getRootSignature() { return rootSignature; }
        public void setRootSignature(SignatureInfo rootSignature) { this.rootSignature = rootSignature; }
        public List<BatchChainLink> getBatchChain() { return batchChain; }
        public void setBatchChain(List<BatchChainLink> batchChain) { this.batchChain = batchChain; }
    }

    public static class MerkleProofInfo {
        private String leafHash;
        private List<String> siblings;
        private List<String> positions;
        private String root;

        public MerkleProofInfo() {}

        public String getLeafHash() { return leafHash; }
        public void setLeafHash(String leafHash) { this.leafHash = leafHash; }
        public List<String> getSiblings() { return siblings; }
        public void setSiblings(List<String> siblings) { this.siblings = siblings; }
        public List<String> getPositions() { return positions; }
        public void setPositions(List<String> positions) { this.positions = positions; }
        public String getRoot() { return root; }
        public void setRoot(String root) { this.root = root; }
    }

    public static class SignatureInfo {
        private String algorithm;
        private String curve;
        private String signature;
        private String publicKey;

        public SignatureInfo() {}

        public String getAlgorithm() { return algorithm; }
        public void setAlgorithm(String algorithm) { this.algorithm = algorithm; }
        public String getCurve() { return curve; }
        public void setCurve(String curve) { this.curve = curve; }
        public String getSignature() { return signature; }
        public void setSignature(String signature) { this.signature = signature; }
        public String getPublicKey() { return publicKey; }
        public void setPublicKey(String publicKey) { this.publicKey = publicKey; }
    }

    public static class BatchChainLink {
        private String batchId;
        private String merkleRoot;
        private String prevBatchRoot;
        private long timestamp;

        public BatchChainLink() {}

        public String getBatchId() { return batchId; }
        public void setBatchId(String batchId) { this.batchId = batchId; }
        public String getMerkleRoot() { return merkleRoot; }
        public void setMerkleRoot(String merkleRoot) { this.merkleRoot = merkleRoot; }
        public String getPrevBatchRoot() { return prevBatchRoot; }
        public void setPrevBatchRoot(String prevBatchRoot) { this.prevBatchRoot = prevBatchRoot; }
        public long getTimestamp() { return timestamp; }
        public void setTimestamp(long timestamp) { this.timestamp = timestamp; }
    }

    // Getters and setters
    public String getCertificateId() { return certificateId; }
    public void setCertificateId(String certificateId) { this.certificateId = certificateId; }
    public String getGeneratedAt() { return generatedAt; }
    public void setGeneratedAt(String generatedAt) { this.generatedAt = generatedAt; }
    public String getGeneratedBy() { return generatedBy; }
    public void setGeneratedBy(String generatedBy) { this.generatedBy = generatedBy; }
    public DocumentInfo getDocument() { return document; }
    public void setDocument(DocumentInfo document) { this.document = document; }
    public CryptoProofs getProofs() { return proofs; }
    public void setProofs(CryptoProofs proofs) { this.proofs = proofs; }
    public List<String> getVerificationSteps() { return verificationSteps; }
    public void setVerificationSteps(List<String> verificationSteps) { this.verificationSteps = verificationSteps; }
}
