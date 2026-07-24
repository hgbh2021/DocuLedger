# DocuLedger — DLT Document Integrity Registry

## Master Solution Document

> A cryptographically-hardened, Merkle tree-batched document integrity verification system on Hyperledger Fabric for banking loan assets. This document is the single source of truth for the solution design, justification, and deployment strategy.

---

## 1. Problem Statement

> Critical documents (contracts, loan agreements, policies) can be:
> - Altered unintentionally or maliciously
> - Hard to verify version authenticity
> - Time consuming to prove integrity during disputes or audits
> - Traditional document systems lack tamper-proof verification
>
> **The Idea:** Create a DLT-based Document Integrity Registry that provides a single source of truth for document authenticity.

### The Real-World Banking Problem (Deeper)

In a bank, a single loan package flows through **5-10 systems** before final approval:

```
Loan Officer drafts in Word → uploads to SharePoint → Risk downloads for review
→ Compliance opens in Acrobat → Legal saves to email → Archive stores in DMS
```

At each step, the **file metadata changes** (author, modified date, encoding, application version) even if the actual loan content is untouched. Traditional hash-based verification treats these metadata changes as "tampering" — producing false positives that destroy trust in the system.

**Our solution uniquely handles this** by separating *content integrity* from *file-level provenance*.

---

## 2. Solution Overview

**DocuLedger** is a microservices-based system that:
1. **Extracts canonical content** from documents (stripping volatile metadata)
2. **Hashes only the content** to produce metadata-immune fingerprints
3. **Batches multiple document hashes** into a Merkle tree, publishing a single root on-chain
4. **Signs the Merkle root** with ECDSA for non-repudiation
5. **Chains batches** together via hash-linking for tamper-evident history
6. Runs on **Hyperledger Fabric** with three organizations: Lending, Risk/Compliance, and an independent **Auditor** org

---

## 3. Cryptographic Design

### What We Use and Why

Every cryptographic primitive serves a **distinct, non-overlapping purpose**. There is no redundancy.

| Primitive | What It Does | Why It's Needed | Why Not Something Else |
|---|---|---|---|
| **SHA-256** (content hash) | Produces a unique fingerprint of the document's canonical content | Industry standard with 2^128 collision resistance (birthday bound). Sufficient for any real-world scenario. | SHA-3 adds no practical security gain — SHA-256 is not broken and won't be in the foreseeable future. Using multiple hash families for the same purpose is security theater. |
| **Canonical content extraction** | Strips OS/app metadata before hashing — ensures same logical document always produces same hash | Solves the SharePoint/email metadata mutation problem. This is the **core innovation**. | Hashing the full file fails in real banking workflows where documents pass through multiple systems. |
| **ECDSA P-256 digital signature** | Submitter signs the Merkle root — cryptographic proof of who published the batch | Non-repudiation: the signer cannot deny publishing the batch. Verifiable offline without blockchain access. | RSA signatures are larger (256 bytes vs 64 bytes) and slower. Ed25519 has less industry adoption in banking/Java ecosystems. P-256 is NIST-approved and FIPS 140-2 compliant. |
| **Sorted Merkle tree** | Batches N document hashes into 1 root — publishes 1 transaction instead of N | Cost-efficient, supports individual document verification via Merkle proofs, deterministic (sorted leaves = same root regardless of insertion order). | Individual hashing requires N transactions. Unsorted trees are non-deterministic (different insertion order = different root = audit nightmare). |
| **Hash-chaining across batches** | Each batch stores the previous batch's Merkle root | Creates an append-only chain of batches. Tampering with any historical batch breaks the chain from that point forward. | Without chaining, batches are isolated — you can't prove ordering or detect deletion of a historical batch. |
| **Fabric endorsement policies** | Requires multiple organizations to approve a transaction before it commits | Multi-party approval at the protocol level. No single department can unilaterally register or tamper with records. | Custom threshold crypto (Shamir's, BLS) is complex to implement correctly and Fabric already provides this natively via endorsement policies. |

### What We Don't Use and Why

| Technique | Why We Don't Use It |
|---|---|
| **Triple hashing (SHA-256 + SHA-3 + HMAC)** | Redundant. SHA-256's collision resistance (2^128) is astronomically sufficient. Adding more hash algorithms for the same purpose doesn't improve security — it's performance overhead with no cryptographic benefit. |
| **HMAC with per-org key** | Unnecessary given IAMs are in place. Fabric MSP already provides organizational identity at the protocol level — every transaction is signed with the submitter's X.509 certificate, which includes org membership. Adding HMAC on top is redundant identity binding. |
| **Zero-Knowledge Proofs** | Overkill for this use case. ZK-proofs shine when you need to prove a property about data without revealing the data. Here, auditors need to see the actual document to verify it — the hash comparison already provides integrity without revealing content to the chain. |
| **Homomorphic encryption** | Not applicable. We're not computing on encrypted data. We're comparing hashes. |
| **Post-quantum algorithms (Dilithium, SPHINCS+)** | Premature. Quantum computers capable of breaking ECDSA P-256 are decades away. NIST PQC standards are not yet widely supported in Java/Fabric ecosystems. Mentioning as a future extension is appropriate; implementing now is engineering waste. |

---

## 4. Canonical Content Extraction — The Core Innovation

This is the single most important differentiator. It solves a problem that every competitor will get wrong.

### The Problem in Detail

```
Same loan agreement, three scenarios:

Scenario A: Loan officer creates in Word 2021, saves.
Scenario B: SharePoint auto-saves, adding metadata (dc:creator, cp:revision, dcterms:modified).
Scenario C: Auditor downloads, opens in LibreOffice, saves a copy.

File-level SHA-256:
  Scenario A: 3f2a... ← Original
  Scenario B: 7b1c... ← DIFFERENT (metadata changed) ❌ False positive!
  Scenario C: a9d4... ← DIFFERENT (different app metadata) ❌ False positive!

Content-level SHA-256 (our approach):
  Scenario A: 5e8f... ← Canonical content hash
  Scenario B: 5e8f... ← SAME (content unchanged) ✅ Correct!
  Scenario C: 5e8f... ← SAME (content unchanged) ✅ Correct!
```

### How It Works

**For PDF (Apache PDFBox):**
```
PDF binary file
  │
  ├── ✅ EXTRACT: Content streams (text per page, in reading order)
  ├── ✅ EXTRACT: Embedded images (raw bytes, sorted by page + position)
  ├── ✅ EXTRACT: Font references (to detect font-swap attacks)
  ├── ✅ EXTRACT: Page structure (page count, dimensions)
  │
  ├── ❌ IGNORE: Document Information Dictionary (Author, ModDate, Producer, CreationDate)
  ├── ❌ IGNORE: XMP metadata (dc:creator, dc:date, xmp:CreatorTool)
  ├── ❌ IGNORE: File-level metadata (OS timestamps, encoding headers)
  └── ❌ IGNORE: PDF version header (can differ between viewers)
```

**For DOCX (Apache POI):**
```
DOCX = ZIP archive containing XML files
  │
  ├── ✅ EXTRACT: word/document.xml (main content — paragraphs, tables, text)
  ├── ✅ EXTRACT: word/media/* (embedded images)
  ├── ✅ EXTRACT: word/styles.xml (formatting definitions)
  │
  ├── ❌ IGNORE: docProps/core.xml (author, modified date, revision count)
  ├── ❌ IGNORE: docProps/app.xml (application name, version, company)
  ├── ❌ IGNORE: [Content_Types].xml (MIME type registry — can vary)
  └── ❌ IGNORE: _rels/.rels (relationship metadata)
```

**Normalization steps after extraction:**
1. Encode all text as UTF-8 (handles encoding differences across OS)
2. Normalize line endings to `\n` (Windows `\r\n` vs Unix `\n`)
3. Collapse multiple consecutive whitespace to single space
4. Sort embedded images by position hash (deterministic ordering)
5. Concatenate: `text_bytes || image_bytes || structure_fingerprint`
6. Hash the result with SHA-256

> [!IMPORTANT]
> **This pipeline runs client-side (in the backend microservice), NOT in the chaincode.** The chaincode only receives and stores the pre-computed hash. This keeps the chaincode simple and the extraction logic independently testable.

---

## 5. Sorted Merkle Tree — Batch Anchoring

### Why Sorted?

| Property | Unsorted Merkle Tree | Sorted Merkle Tree |
|---|---|---|
| **Determinism** | Different insertion order → different root | Same documents → same root (always) |
| **Audit reproducibility** | Auditor must know insertion order | Auditor only needs the set of documents |
| **Proof of absence** | Cannot prove a document was NOT in a batch | Can prove absence by showing expected sorted position is occupied by a different document |
| **Independent verification** | Requires coordination with submitter | Any party can independently reconstruct and verify |

### Leaf Construction

Each Merkle leaf is not just the document hash — it binds the document to its full context:

```
leaf = SHA-256(
    contentHash ||        // What: the document's content fingerprint
    documentId ||         // Which: business identifier (LOAN-2026-001)
    timestamp ||          // When: registration time
    documentType ||       // Type: loan_agreement, credit_report, etc.
    submitterMSPId        // Who: from Fabric client identity
)
```

**Why bind all these fields into the leaf?**
- Changing ANY field → different leaf → different root → tamper detected
- An attacker cannot reuse a valid document hash and claim a different timestamp, type, or identity
- The leaf is a **cryptographic commitment** to the full registration context

### Merkle Proof

To verify a single document's membership in a batch:

```
Given: document hash, Merkle proof (sibling hashes + positions), on-chain root

Step 1: Recompute leaf from document hash + metadata
Step 2: Walk the proof path from leaf to root, combining with siblings
Step 3: Compare computed root with on-chain root
Step 4: Match → document was in this batch. Mismatch → fraud.

Proof size: O(log N) hashes — for a batch of 1000 docs, only ~10 hashes needed.
```

---

## 6. Architecture — Microservices

```mermaid
graph TB
    subgraph "Client Layer"
        UI["React Frontend<br/>(Register · Verify · Query · Audit)"]
    end

    subgraph "API Gateway / Middleware"
        GW["Spring Cloud Gateway<br/>Auth · Rate Limit · Routing"]
        BS["Batch Scheduler<br/>(Configurable: N seconds / N docs)"]
        DC["Document Classifier<br/>(Auto-detect doc type from content)"]
        NS["Notification Service<br/>(Webhook alerts on events)"]
        CV["Compliance Validator<br/>(Pre-registration checks)"]
    end

    subgraph "Microservices"
        S1["🔐 Hashing Service<br/>Canonical extraction + SHA-256"]
        S2["📝 Commit Service<br/>Merkle tree + ECDSA sign + Fabric submit"]
        S3["🔍 Query Service<br/>Chain reads + history traversal"]
        S4["✅ Verification Service<br/>Orchestrates hash → lookup → proof verify"]
        S5["📋 Audit Service<br/>Certificates + compliance reports"]
    end

    subgraph "Hyperledger Fabric Network"
        subgraph "Org1 — Lending"
            P1["Peer0.org1<br/>(Endorser + Committer)"]
        end
        subgraph "Org2 — Risk/Compliance"
            P2["Peer0.org2<br/>(Endorser + Committer)"]
        end
        subgraph "AuditorOrg — Read-Only"
            PA["Peer0.auditor<br/>(Committer ONLY)"]
        end
        ORD["Orderer (Raft)"]
        CC["Java Chaincode"]
    end

    subgraph "Off-Chain Storage"
        DB["PostgreSQL<br/>Merkle trees · proofs · metadata"]
    end

    UI --> GW
    GW --> S1 & S2 & S3 & S4 & S5
    GW --- BS & DC & NS & CV
    S2 -->|"Submit txns"| P1 & P2
    S3 -->|"Evaluate txns"| P1
    S5 -->|"Evaluate txns (read-only)"| PA
    S4 -->|"Calls"| S1 & S3
    S1 & S2 & S3 & S4 & S5 --> DB
    P1 & P2 & PA --> ORD
```

### Service Responsibilities

#### Service 1: Hashing Service
**Stateless. Can run offline.** Takes a raw document file, extracts canonical content, returns SHA-256 hash.

| Endpoint | Method | Input | Output |
|---|---|---|---|
| `/api/v1/hash/generate` | `POST` | Document file (PDF/DOCX) | `{ contentHash, rawFileHash, format, extractedTextPreview }` |
| `/api/v1/hash/compare` | `POST` | Two document files | `{ contentMatch: true/false, rawMatch: true/false, diff: "..." }` |

**Why it's separate:** Can be deployed standalone for **offline verification** — a regulator hashes a document on their own machine and compares with a known hash, without needing blockchain access.

---

#### Service 2: Commit Service
Takes pre-computed hashes, builds Merkle tree, signs root, submits to Fabric.

| Endpoint | Method | Input | Output |
|---|---|---|---|
| `/api/v1/commit/batch` | `POST` | List of `{ contentHash, documentId, documentType }` | `{ batchId, merkleRoot, signature, txId }` |
| `/api/v1/commit/single` | `POST` | Single `{ contentHash, documentId, documentType }` | Same (wrapped in 1-leaf tree) |
| `/api/v1/commit/new-version` | `POST` | `{ contentHash, documentId, prevContentHash }` | `{ version, batchId, merkleRoot }` |

**Internally:** Builds sorted Merkle tree → signs root with ECDSA P-256 → submits `registerBatch` transaction to Fabric → stores tree structure + proofs in PostgreSQL.

---

#### Service 3: Query Service
Read-only queries against Fabric ledger.

| Endpoint | Method | Description |
|---|---|---|
| `/api/v1/query/document/{contentHash}` | `GET` | Get document record by hash |
| `/api/v1/query/document/{contentHash}/history` | `GET` | Follow `prevVersionHash` chain → full version history |
| `/api/v1/query/document/by-id/{documentId}` | `GET` | All versions by business ID (CouchDB rich query) |
| `/api/v1/query/batch/{batchId}` | `GET` | Batch record + Merkle root |
| `/api/v1/query/batch/{batchId}/proof/{contentHash}` | `GET` | Merkle proof for a document within a batch |
| `/api/v1/query/batch/chain` | `GET` | Full batch hash-chain |
| `/api/v1/query/documents?type=...&from=...&to=...` | `GET` | Rich query (type, date range, submitter, status) |

---

#### Service 4: Verification Service
**The primary user-facing service.** Orchestrates Hashing + Query to produce a complete verification result.

| Endpoint | Method | Input | Output |
|---|---|---|---|
| `/api/v1/verify/document` | `POST` | Document file | `VerificationResult` (see below) |
| `/api/v1/verify/hash/{contentHash}` | `GET` | Pre-computed hash | Lightweight existence check |
| `/api/v1/verify/merkle-proof` | `POST` | Proof + leaf + root | Offline proof verification (no chain needed) |

**VerificationResult:**
```json
{
  "status": "VERIFIED | CONTENT_TAMPERED | UNREGISTERED",
  "contentHashMatch": true,
  "rawFileHashMatch": false,
  "rawFileNote": "File metadata differs from original. Expected when documents pass through SharePoint or different OS. Content integrity is confirmed.",
  "merkleProofValid": true,
  "signatureValid": true,
  "batchChainIntact": true,
  "document": {
    "documentId": "LOAN-2026-001",
    "version": 3,
    "documentType": "loan_agreement",
    "registeredBy": "analyst@lending.bank.com",
    "registeredAt": "2026-06-15T10:30:00Z"
  },
  "versionHistory": [
    { "version": 3, "contentHash": "abc...", "timestamp": "..." },
    { "version": 2, "contentHash": "def...", "timestamp": "..." },
    { "version": 1, "contentHash": "ghi...", "timestamp": "..." }
  ]
}
```

---

#### Service 5: Audit Service
Connects to **AuditorOrg's peer** (read-only). Generates compliance artifacts.

| Endpoint | Method | Description |
|---|---|---|
| `/api/v1/audit/certificate/{contentHash}` | `GET` | Self-contained, offline-verifiable audit certificate |
| `/api/v1/audit/batch-report/{batchId}` | `GET` | Integrity report for an entire batch |
| `/api/v1/audit/compliance-report` | `POST` | Regulatory report for a date range |
| `/api/v1/audit/chain-integrity` | `GET` | Walk entire batch chain, verify every link |
| `/api/v1/audit/document-trail/{documentId}` | `GET` | Complete trail: all versions, batches, submitters |

**Audit Certificate** — a self-contained JSON package that can be verified **offline** by a regulator without any access to our system or the Fabric network:

```json
{
  "certificateId": "AUD-2026-0042",
  "generatedAt": "2026-07-23T12:00:00Z",
  "document": {
    "documentId": "LOAN-2026-001",
    "contentHash": "a1b2c3...",
    "registeredBy": "analyst@lending.bank.com",
    "registeredAt": "2026-06-15T10:30:00Z"
  },
  "proofs": {
    "merkleProof": {
      "leaf": "d4e5f6...",
      "siblings": ["aaa...", "bbb...", "ccc..."],
      "positions": ["LEFT", "RIGHT", "LEFT"],
      "root": "x1y2z3..."
    },
    "rootSignature": {
      "algorithm": "SHA256withECDSA",
      "curve": "P-256",
      "signature": "304502...",
      "publicKey": "04ab..."
    },
    "batchChain": [
      { "batchId": "B003", "root": "x1y2z3...", "prevRoot": "m4n5o6..." },
      { "batchId": "B002", "root": "m4n5o6...", "prevRoot": "p7q8r9..." },
      { "batchId": "B001", "root": "p7q8r9...", "prevRoot": null }
    ]
  },
  "verificationSteps": [
    "1. Hash the document using canonical extraction + SHA-256",
    "2. Recompute the Merkle leaf from the hash + metadata",
    "3. Walk the proof path to reconstruct the root",
    "4. Verify the root matches the certificate's root",
    "5. Verify the ECDSA signature on the root using the public key",
    "6. (Optional) Walk the batch chain to verify ordering"
  ]
}
```

---

### Middleware Components

| Component | What It Does | Banking Value |
|---|---|---|
| **Batch Scheduler** | Accumulates document registrations and batches them at configurable intervals (default: every 30 seconds or every 10 docs — whichever comes first, tuned for demo speed) | Reduces chain transactions from N to 1. Banks process thousands of documents daily — batching is essential. For demo: set to seconds so evaluators see it in action quickly. |
| **Document Classifier** | Auto-detects document type from content keywords/patterns: loan agreement, credit report, income verification, collateral valuation, etc. | Eliminates manual classification errors. Ensures consistent `documentType` tagging across the system. |
| **Compliance Validator** | Pre-registration checks: Is the document type valid? Is the submitter authorized for this type? Does the document meet format/size requirements? | Catches errors before they hit the chain. Prevents garbage data from being permanently recorded. |
| **Notification Service** | Emits webhook events on: batch committed, verification failed, new version registered, document revoked. | Risk team gets alerts on verification failures. Auditors are notified when new batches are committed. |
| **Request Logger** | Logs all API calls with user identity, action, timestamp, result. Application-level audit trail. | Required for SOX/regulatory compliance of the application itself (separate from blockchain audit). |

---

## 7. Hyperledger Fabric Network — 3-Org Design

### Why Three Organizations?

| Org | Real-World Role | Fabric Role | Why Separate |
|---|---|---|---|
| **Org1 (Lending/Operations)** | Loan officers who create and manage loan documents | Submits and endorses transactions | They are the document originators |
| **Org2 (Risk/Compliance)** | Risk assessors and compliance officers who must approve loan packages | Co-endorses transactions | Regulatory requirement: risk must independently approve document registration |
| **AuditorOrg** | Internal/external auditors who verify document integrity | **Read-only** — maintains ledger copy, can evaluate (query) but cannot submit or endorse | **Organizational independence:** auditors must not participate in the process they audit. Separate Fabric org = separate CA, separate MSP, separate identity management. Even if Org1 and Org2 collude, the auditor's independent ledger copy is verifiable. |

### Endorsement Policy

```
registerBatch:  AND('Org1MSP.peer', 'Org2MSP.peer')
  → Both Lending AND Risk must endorse every batch.
  → No single department can unilaterally register documents.
  → AuditorOrg is NOT in the endorsement policy — they observe, they don't participate.

revokeDocument: AND('Org1MSP.peer', 'Org2MSP.peer')
  → Same multi-party requirement for revocation.

All query/evaluate functions: OR('Org1MSP.peer', 'Org2MSP.peer', 'AuditorOrgMSP.peer')
  → Any org can read. Auditors can independently query.
```

### On-Chain Data Model

**DocumentVersion** (key: `DOC_{contentHash}`)
```java
{
  "contentHash": "a1b2c3...",           // SHA-256 of canonical content
  "rawFileHash": "d4e5f6...",           // SHA-256 of original file
  "documentId": "LOAN-2026-001",        // Business identifier
  "version": 3,                         // Incrementing
  "prevVersionHash": "g7h8i9...",       // Points to previous version (null for v1)
  "documentType": "loan_agreement",
  "submitterId": "analyst@lending.bank.com",
  "submitterOrg": "Org1MSP",
  "batchId": "BATCH-20260715-001",
  "status": "ACTIVE",                   // ACTIVE | SUPERSEDED | REVOKED
  "timestamp": 1752566400
}
```

**MerkleBatch** (key: `BATCH_{batchId}`)
```java
{
  "batchId": "BATCH-20260715-001",
  "merkleRoot": "x1y2z3...",
  "prevBatchMerkleRoot": "m4n5o6...",   // Hash-chain to previous batch
  "documentCount": 47,
  "documentHashes": ["a1b2...", "c3d4...", ...],
  "submitterSignature": "304502...",     // ECDSA on merkleRoot
  "submitterPublicKey": "04ab...",
  "submitterId": "batch-admin@bank.com",
  "submitterOrg": "Org1MSP",
  "timestamp": 1752566400
}
```

**Version chain traversal:** Start at any `contentHash` → read `prevVersionHash` → look up that hash → repeat until `prevVersionHash = null` (version 1).

---

## 8. End-to-End Data Flows

### Flow 1: Document Registration (Batch)

```mermaid
sequenceDiagram
    participant User as Loan Officer
    participant GW as API Gateway
    participant BS as Batch Scheduler
    participant HS as Hashing Service
    participant CS as Commit Service
    participant Fabric as Fabric (Org1 + Org2)
    participant DB as PostgreSQL

    User->>GW: Upload document + metadata
    GW->>GW: Auth check (IAM)
    GW->>HS: Extract content + hash
    HS-->>GW: { contentHash, rawFileHash }
    GW->>BS: Queue for batching
    BS-->>GW: Queued
    GW-->>User: Accepted — pending batch

    Note over BS: Batch trigger<br/>(30s or 10 docs)

    BS->>CS: Submit batch [doc1, doc2, ...]
    CS->>CS: Build sorted Merkle tree
    CS->>CS: Sign root (ECDSA P-256)
    CS->>Fabric: registerBatch(payload)
    Note over Fabric: Org1 endorses ✅<br/>Org2 endorses ✅<br/>Orderer commits
    Fabric-->>CS: Transaction committed
    CS->>DB: Store Merkle tree + proofs
    CS-->>BS: Batch committed
    BS-->>User: Notification: doc in batch B004
```

### Flow 2: Document Verification

```mermaid
sequenceDiagram
    participant Auditor
    participant VS as Verification Service
    participant HS as Hashing Service
    participant QS as Query Service
    participant DB as PostgreSQL

    Auditor->>VS: Upload document to verify
    VS->>HS: Extract content + hash
    HS-->>VS: { contentHash, rawFileHash }
    VS->>QS: Lookup contentHash on chain
    
    alt Document found
        QS-->>VS: DocumentVersion record
        VS->>DB: Get Merkle proof for this doc
        DB-->>VS: Proof (siblings + positions)
        VS->>VS: Verify Merkle proof against on-chain root
        VS->>VS: Verify ECDSA signature on root
        VS->>VS: Compare rawFileHash (supplementary)
        VS-->>Auditor: VERIFIED ✅ (with full detail)
    else Document not found
        VS-->>Auditor: UNREGISTERED ⚠️
    end
```

---

## 9. GCP Deployment Strategy

### Architecture on GCP

```mermaid
graph TB
    subgraph "Google Cloud Platform"
        subgraph "VPC Network"
            subgraph "GCE VM — Fabric Network"
                VM["e2-standard-4 VM<br/>Docker Compose"]
                FN["Fabric test-network<br/>3 Orgs · 3 Peers · 1 Orderer<br/>3 CAs · CouchDB"]
            end

            subgraph "Cloud Run — Microservices"
                CR1["Hashing Service<br/>(Container)"]
                CR2["Commit Service<br/>(Container)"]
                CR3["Query Service<br/>(Container)"]
                CR4["Verification Service<br/>(Container)"]
                CR5["Audit Service<br/>(Container)"]
                CRGW["API Gateway<br/>(Container)"]
            end

            subgraph "Cloud SQL"
                PG["PostgreSQL 15<br/>(Merkle trees, proofs)"]
            end
        end

        subgraph "External Access"
            LB["Cloud Load Balancer<br/>(HTTPS)"]
            AR["Artifact Registry<br/>(Docker images)"]
        end

        FH["Firebase Hosting<br/>(React Frontend — if needed)"]
    end

    LB --> CRGW
    CRGW --> CR1 & CR2 & CR3 & CR4 & CR5
    CR2 & CR3 & CR5 -->|"gRPC to Fabric peers"| VM
    CR1 & CR2 & CR3 & CR4 & CR5 --> PG
    FH --> LB
```

### Deployment Breakdown

#### Layer 1: Fabric Network on GCE VM

**Why GCE VM (not Cloud Run or GKE)?**
- Fabric peers are **stateful** — they maintain ledger data, require persistent identity, and communicate via long-lived gRPC connections. Cloud Run is serverless/stateless — fundamentally incompatible.
- GKE is production-grade but adds significant Kubernetes complexity. For a hackathon demo, a single GCE VM running Docker Compose is simpler, faster to set up, and equally impressive to judges.
- A single `e2-standard-4` VM (4 vCPUs, 16 GB RAM) comfortably runs the full test-network.

**Setup steps:**
```bash
# 1. Create GCE VM
gcloud compute instances create fabric-network \
  --machine-type=e2-standard-4 \
  --image-family=ubuntu-2204-lts \
  --image-project=ubuntu-os-cloud \
  --boot-disk-size=50GB \
  --tags=fabric-peer

# 2. SSH in and install prerequisites
sudo apt update && sudo apt install -y docker.io docker-compose-v2 golang-go
sudo usermod -aG docker $USER

# 3. Clone fabric-samples (with our custom network config for 3 orgs)
git clone https://github.com/hyperledger/fabric-samples.git
cd fabric-samples

# 4. Download Fabric binaries and Docker images
curl -sSLO https://raw.githubusercontent.com/hyperledger/fabric/main/scripts/install-fabric.sh
chmod +x install-fabric.sh
./install-fabric.sh docker binary

# 5. Start network with our 3-org configuration
cd test-network
./network.sh up createChannel -ca -s couchdb

# 6. Deploy Java chaincode
./network.sh deployCC -ccn docregistry -ccp ../chaincode-java -ccl java
```

> [!IMPORTANT]
> **For the 3rd org (AuditorOrg):** The test-network includes a script `addOrg3` that adds a third organization. We customize this to be our AuditorOrg with a committer-only peer (no endorsement role). The endorsement policy is set to `AND('Org1MSP.peer', 'Org2MSP.peer')` — excluding AuditorOrg from endorsement but giving it ledger access.

**Firewall rule (allow microservices to reach Fabric peers):**
```bash
gcloud compute firewall-rules create allow-fabric-peers \
  --allow=tcp:7051,tcp:7054,tcp:9051,tcp:9054,tcp:11051,tcp:11054 \
  --target-tags=fabric-peer \
  --source-ranges=<Cloud Run VPC connector IP range>
```

---

#### Layer 2: Microservices on Cloud Run

**Why Cloud Run (not the GCE VM)?**
- Our microservices ARE stateless (they connect to Fabric and PostgreSQL externally). Cloud Run is ideal for stateless containers.
- Auto-scaling, zero-ops, HTTPS by default.
- Separate from the Fabric VM — clean separation of concerns.

**However, there's a catch:** Cloud Run services need to reach the Fabric peers running on the GCE VM. This requires a **VPC connector** so Cloud Run containers can access the private GCE VM IP.

**Alternative for simplicity:** Run everything on the same GCE VM using Docker Compose. This avoids the VPC connector complexity and is perfectly acceptable for a hackathon.

**Recommended approach for hackathon:**
```
Option A (Simpler): Single GCE VM running ALL containers via Docker Compose
  - Fabric network containers
  - Microservice containers
  - PostgreSQL container
  - API Gateway container
  - Pros: No networking complexity, one SSH session, one docker-compose.yml
  - Cons: Single point of failure (acceptable for demo)

Option B (More impressive): GCE VM for Fabric + Cloud Run for microservices
  - Shows cloud-native architecture
  - Requires VPC connector setup
  - Pros: Better architecture story for judges
  - Cons: More setup time
```

**Docker Compose for Option A (single VM):**
```yaml
# docker-compose.services.yml (runs alongside Fabric's docker-compose)
services:
  postgres:
    image: postgres:15
    environment:
      POSTGRES_DB: docledger
      POSTGRES_USER: admin
      POSTGRES_PASSWORD: ${DB_PASSWORD}
    volumes:
      - pgdata:/var/lib/postgresql/data
    ports:
      - "5432:5432"

  hashing-service:
    build: ./services/hashing-service
    ports:
      - "8081:8080"

  commit-service:
    build: ./services/commit-service
    ports:
      - "8082:8080"
    environment:
      FABRIC_GATEWAY_PEER: peer0.org1.example.com:7051
      FABRIC_CHANNEL: mychannel
      FABRIC_CHAINCODE: docregistry
    volumes:
      - ./network/crypto-config:/crypto  # Mount Fabric crypto materials

  query-service:
    build: ./services/query-service
    ports:
      - "8083:8080"
    environment:
      FABRIC_GATEWAY_PEER: peer0.org1.example.com:7051

  verification-service:
    build: ./services/verification-service
    ports:
      - "8084:8080"
    environment:
      HASHING_SERVICE_URL: http://hashing-service:8080
      QUERY_SERVICE_URL: http://query-service:8080

  audit-service:
    build: ./services/audit-service
    ports:
      - "8085:8080"
    environment:
      FABRIC_GATEWAY_PEER: peer0.auditor.example.com:11051  # Auditor's peer

  api-gateway:
    build: ./api-gateway
    ports:
      - "80:8080"
    environment:
      HASHING_URL: http://hashing-service:8080
      COMMIT_URL: http://commit-service:8080
      QUERY_URL: http://query-service:8080
      VERIFY_URL: http://verification-service:8080
      AUDIT_URL: http://audit-service:8080

volumes:
  pgdata:
```

---

#### Layer 3: Frontend (Optional for Demo)

Since there's no traditional UI needed:

**Option A: Swagger/OpenAPI (Recommended for demo)**
- Each microservice exposes Swagger UI at `/swagger-ui.html`
- Judges can interact with the APIs directly via the browser
- SpringDoc OpenAPI auto-generates beautiful API docs

**Option B: Minimal React frontend**
- Simple forms for upload, verify, query
- Deploys to Firebase Hosting (free, instant HTTPS)
- Connects to API Gateway via REST

**Option C: CLI tool**
- A shell script / Java CLI that demonstrates the full flow
- `./demo.sh register loan_agreement.pdf` → `./demo.sh verify loan_agreement_copy.pdf`
- Good for terminal-based demos

**Option D: Postman Collection**
- Pre-built collection with all API calls
- Environment variables for GCP URLs
- Shareable with judges

---

#### Demo Without UI — How to Approach

For evaluators, prepare a **scripted demo flow**:

```bash
# Step 1: Register a batch of loan documents
curl -X POST https://<GCP_IP>/api/v1/commit/batch \
  -F "files=@loan_agreement_v1.pdf" \
  -F "files=@credit_report.pdf" \
  -F "files=@income_verification.pdf" \
  -F "metadata={...}"

# Response: { batchId: "B001", merkleRoot: "abc123...", txId: "..." }

# Step 2: Verify the original document
curl -X POST https://<GCP_IP>/api/v1/verify/document \
  -F "file=@loan_agreement_v1.pdf"

# Response: { status: "VERIFIED", contentHashMatch: true, ... }

# Step 3: Modify one character in the loan agreement, verify again
curl -X POST https://<GCP_IP>/api/v1/verify/document \
  -F "file=@loan_agreement_v1_tampered.pdf"

# Response: { status: "CONTENT_TAMPERED", contentHashMatch: false, ... }

# Step 4: Same document, saved from different OS (metadata changed)
curl -X POST https://<GCP_IP>/api/v1/verify/document \
  -F "file=@loan_agreement_v1_resaved_macos.pdf"

# Response: { status: "VERIFIED", contentHashMatch: true, rawFileHashMatch: false,
#   rawFileNote: "File metadata differs. Content integrity confirmed." }

# Step 5: Get document version history
curl https://<GCP_IP>/api/v1/query/document/<hash>/history

# Step 6: Generate audit certificate
curl https://<GCP_IP>/api/v1/audit/certificate/<hash>
```

> [!TIP]
> **The "metadata changed but content intact" demo (Step 4) is the WOW moment.** No competitor will handle this case correctly. Most will either (a) not handle it at all, or (b) report a false positive. Our system correctly distinguishes between metadata changes (harmless) and content tampering (critical).

---

## 10. Design Decision Justifications — "Why This, Why Not That"

| Decision | What We Chose | Why | Why Not the Alternative |
|---|---|---|---|
| **Blockchain platform** | Hyperledger Fabric | Permissioned: banks can't put data on public chains. No cryptocurrency dependency. Fine-grained access control via MSP. Rich queries via CouchDB. Enterprise adoption (IBM, Walmart, Maersk). | **Ethereum/Polygon:** Public chain — even testnets are inappropriate for banking data. Gas costs at scale. MetaMask dependency for judges. **Corda:** More "bank-native" but less flexible, smaller developer ecosystem, harder to set up for hackathon. |
| **Chaincode language** | Java | Bank's tech stack alignment. Mature ecosystem (BouncyCastle for crypto, PDFBox/POI for extraction). Strongly typed — fewer runtime errors. | **Go:** Faster compilation but less library support for PDF/crypto. **Node.js:** Weaker type safety, less enterprise credibility in banking. |
| **Hashing algorithm** | SHA-256 | NIST standard. FIPS 140-2 compliant. 2^128 collision resistance. Universal support. Auditor-friendly (everyone knows SHA-256). | **SHA-3:** No practical security advantage over SHA-256 for this use case. Less library support. **BLAKE3:** Faster but not NIST-standardized — harder to justify to bank compliance teams. |
| **Signature algorithm** | ECDSA P-256 | NIST-approved. FIPS 140-2 compliant. Compact signatures (64 bytes). Native Java support + BouncyCastle. Aligns with Fabric's own certificate infrastructure. | **Ed25519:** Slightly faster but less industry adoption in banking. **RSA-2048:** 256-byte signatures, slower key generation. No practical advantage. |
| **Merkle tree variant** | Sorted binary Merkle tree | Deterministic reconstruction. Any party with the same documents gets the same root. Audit reproducibility. | **Unsorted:** Non-deterministic — requires insertion order metadata. **Sparse:** Overkill complexity, harder to explain to judges. **Patricia/Radix:** Designed for key-value lookups, not batch anchoring. |
| **Content extraction** | Canonical extraction (text + images only) | Solves real-world metadata mutation. The single most important differentiator. | **Full-file hash only:** Fails when SharePoint modifies metadata — produces false positives. Unusable in real banking workflows. |
| **Storage** | Hash-on-chain, documents off-chain | Privacy: documents never leave the bank's secure storage. Scalability: hashes are tiny (32 bytes). Compliance: no sensitive data on any ledger. | **Documents on IPFS:** Banks won't put loan documents on a distributed storage network. **Documents on-chain:** Impractical — bloats the ledger, privacy violation. |
| **Multi-party approval** | Fabric endorsement policies | Protocol-level guarantee. Built into Fabric's consensus. No custom crypto needed. Battle-tested. | **Shamir's Secret Sharing / threshold signatures:** Complex to implement correctly. Easy to get wrong. Fabric already provides this natively — reimplementing it is engineering waste. |
| **Auditor architecture** | Separate Fabric organization | Organizational independence: separate CA, separate MSP, independent ledger copy. Mirrors real banking audit structure. | **Auditor as user in Org1:** Loses independence. Org1 admin could revoke auditor access. Not compliant with audit independence requirements. |
| **Batch scheduling** | Configurable (default: 30 seconds for demo) | Reduces chain transactions. Demo-friendly with short intervals so evaluators see it in action. Production: would be minutes/hours. | **No batching (every doc individually):** Defeats the purpose of Merkle trees. Higher chain load. |

---

## 11. Adversarial Q&A — Judge Questions

### Q1: "Why not just use a database with audit logs?"

**A:** Databases are mutable. Even with audit logs, a database administrator can:
- Modify records directly in the database
- Alter or delete audit logs
- Restore from a backup that excludes certain records

In Fabric, the ledger is **append-only and replicated across three independent organizations**. To tamper with a record, you would need to simultaneously compromise:
- Org1's peer database
- Org2's peer database
- The Auditor's peer database
- The orderer's block storage

AND you would need to re-sign all subsequent blocks with valid certificates from all three CAs. This is cryptographically infeasible.

---

### Q2: "Why Hyperledger Fabric instead of a public blockchain like Ethereum?"

**A:** Four reasons:
1. **Regulatory compliance:** Banks cannot put any data — even hashes — on a public chain where anyone can see transaction patterns, volumes, and timing. Even hashes leak metadata (e.g., frequency of loan processing).
2. **No cryptocurrency:** Fabric doesn't require gas tokens. Public chains require purchasing and managing cryptocurrency, which introduces regulatory, accounting, and custodial obligations.
3. **Identity management:** Fabric has built-in identity via MSP (Membership Service Provider). Every transaction is tied to a known identity via X.509 certificates. Public chains use anonymous addresses.
4. **Performance:** Fabric achieves ~3,500 TPS. Public Ethereum achieves ~15 TPS. For banking volumes, Fabric is orders of magnitude more suitable.

---

### Q3: "SHA-256 is standard. What's innovative about your crypto?"

**A:** The innovation is not in WHICH algorithm we use — it's in WHAT we hash and HOW we structure the proofs:

1. **Canonical content extraction** — no competitor handles the metadata mutation problem. We extract and hash only the document content, making our verification immune to OS/SharePoint/email metadata changes. This solves a real-world banking problem.
2. **Full-binding Merkle leaves** — our leaves bind not just the hash but the full context (who, when, what type), making the proof tamper-evident across all dimensions.
3. **Hash-chained batches** — a blockchain within the blockchain. Proves temporal ordering and detects deletion of historical batches.
4. **Offline-verifiable audit certificates** — a regulator can verify a document's integrity without any access to our system, our APIs, or our blockchain. Just SHA-256, ECDSA verification, and the certificate.

---

### Q4: "What if someone tampers with the off-chain Merkle proof data?"

**A:** The Merkle proof is verified against the on-chain root. If someone tampers with the off-chain proof:
- The recomputed root will not match the on-chain root → tamper detected.
- The on-chain root is immutable (backed by Fabric's consensus across 3 orgs).
- The ECDSA signature on the root adds another verification layer — even if the on-chain data were somehow compromised, the signature binds the root to a specific identity.

The off-chain data is a **convenience, not a trust anchor**. The trust anchor is the on-chain Merkle root.

---

### Q5: "Why not just hash the full file? Why bother with canonical extraction?"

**A:** Because in a bank, documents pass through 5-10 systems before final archival:

```
Word → SharePoint → Email → Acrobat → DMS → Archive
```

Each system modifies file metadata (author, modified date, application version, encoding). A full-file hash would flag every one of these handoffs as "tampered" — producing thousands of false positives daily. The system would be useless.

Canonical extraction solves this by hashing ONLY the content that matters: the text, images, and structure. Metadata changes are expected and tolerated. Content changes are flagged.

We still compute the full-file hash as a supplementary signal. When `contentHashMatch=true` but `rawFileHashMatch=false`, we report: "Content is verified. File metadata differs due to system processing." This is exactly the behavior a bank needs.

---

### Q6: "How do you handle document revocation?"

**A:** On-chain status field with transitions:
- `ACTIVE` → current, valid document
- `SUPERSEDED` → a newer version exists (automatically set when a new version is registered)
- `REVOKED` → explicitly voided (requires multi-party endorsement from both Org1 and Org2)

The revocation is recorded on-chain — you can never delete the history. Auditors can see: "Document X was active from June 1 to June 15, then superseded by version 2, which was revoked on July 1." Full lifecycle visibility.

---

### Q7: "What about document confidentiality? Are you putting documents on the blockchain?"

**A:** No. Only cryptographic hashes go on-chain (32 bytes per document). The hash is a one-way function — it's computationally infeasible to reverse a SHA-256 hash to reconstruct the original document. The actual documents remain in the bank's existing secure storage (DMS, SharePoint, file servers) behind the bank's existing access controls.

This is a deliberate design choice, not a limitation. It provides:
- **Privacy:** No document content on any ledger
- **Scalability:** Hashes are tiny compared to full documents
- **Compliance:** No sensitive data crosses organizational boundaries
- **Flexibility:** Works with any existing document storage system

---

### Q8: "Can you prove a document was NOT registered?"

**A:** Yes. With our sorted Merkle tree:
1. If you query by content hash and get no result → the document was never registered.
2. Within a batch, you can prove absence: since leaves are sorted by document ID, you can show that the expected position for a given ID is occupied by a different document.

This is useful for fraud investigations: "This alleged loan agreement was never registered in our system — here's the Merkle proof showing it's absent from every batch."

---

### Q9: "What happens if the Fabric network goes down during verification?"

**A:** The Verification Service has a graceful degradation path:
1. **Hashing works offline** — the Hashing Service doesn't need blockchain access.
2. **Merkle proof verification works offline** — if you have the proof and the root (e.g., from an audit certificate), you can verify without touching the chain.
3. **Only the initial chain lookup requires Fabric** — and this can be cached.
4. **Audit certificates are self-contained** — once generated, they never need blockchain access again.

---

### Q10: "Why sorted Merkle tree instead of a standard one?"

**A:** Audit reproducibility. In a standard Merkle tree, the root depends on insertion order. If a regulator wants to independently verify a batch:
- **Standard tree:** They need to know the exact insertion order. If it's lost or disputed, verification fails.
- **Sorted tree:** They just need the set of documents. Sort by document ID, build the tree, get the root. Same root every time. No insertion-order dependency.

For a banking audit, where independent verification months or years later is critical, this determinism is non-negotiable.

---

### Q11: "How does this scale? What if the bank processes millions of documents?"

**A:** The Merkle tree design is inherently scalable:
- **Batch size:** A single Merkle tree can contain thousands of documents. One Fabric transaction per batch.
- **Proof size:** O(log N) — for a batch of 1 million documents, the proof is only ~20 hashes.
- **Chain storage:** Each batch on-chain is ~200 bytes (root + metadata). 1000 batches/day = ~200 KB/day.
- **Fabric throughput:** ~3,500 TPS. Even with batching disabled, Fabric handles banking volumes comfortably.

---

### Q12: "Why ECDSA specifically? Why not RSA?"

**A:**
| Property | ECDSA P-256 | RSA-2048 |
|---|---|---|
| Key size | 32 bytes | 256 bytes |
| Signature size | 64 bytes | 256 bytes |
| Performance | Faster | Slower |
| Security level | 128-bit | 112-bit |
| FIPS compliance | ✅ Yes | ✅ Yes |
| Fabric alignment | ✅ (Fabric uses ECDSA internally) | ❌ (Fabric doesn't use RSA) |

ECDSA P-256 gives us stronger security with smaller keys and signatures, and aligns with Fabric's own cryptographic infrastructure.

---

### Q13: "What's the difference between your Fabric transaction signatures and the ECDSA signature on the Merkle root?"

**A:** Different scope and purpose:
- **Fabric transaction signature:** Proves this transaction was submitted by an authorized Fabric participant. Verified by Fabric peers during endorsement. Only meaningful within the Fabric network.
- **ECDSA signature on Merkle root:** Proves who specifically committed this batch of documents. Can be verified **outside the Fabric network** — by a regulator, an external auditor, or a partner bank. The audit certificate contains this signature and is self-verifiable.

The Merkle root signature is a **portable proof of authorship** that travels with the audit certificate.

---

## 12. Project Structure

```
document-integrity-registry/
│
├── services/
│   ├── hashing-service/                # Stateless: content extraction + SHA-256
│   ├── commit-service/                 # Merkle tree + ECDSA sign + Fabric submit
│   ├── query-service/                  # Read-only Fabric queries
│   ├── verification-service/           # Orchestrates hash → lookup → proof verify
│   └── audit-service/                  # Connects to AuditorOrg peer, generates certificates
│
├── api-gateway/                        # Spring Cloud Gateway: auth, routing, batch scheduler
│
├── chaincode-java/                     # Fabric Java chaincode: DocumentRegistryContract
│   ├── src/main/java/org/registry/
│   │   ├── DocumentRegistryContract.java
│   │   └── models/
│   │       ├── DocumentVersion.java
│   │       └── MerkleBatch.java
│   └── build.gradle
│
├── frontend/                           # React (minimal: register, verify, query forms)
│
├── network/                            # Fabric 3-org network configuration
│   ├── docker-compose.yml
│   ├── configtx.yaml                   # 3 orgs in channel policy
│   ├── scripts/
│   │   ├── setup-network.sh
│   │   ├── add-auditor-org.sh          # Script to add AuditorOrg
│   │   └── deploy-chaincode.sh
│   └── connection-profiles/
│       ├── org1-connection.yaml
│       ├── org2-connection.yaml
│       └── auditor-connection.yaml
│
├── docker-compose.services.yml         # All microservices + PostgreSQL
├── docker-compose.override.yml         # Dev/demo overrides (batch interval = 30s)
└── README.md
```

---

## 13. Verification Plan

### Automated Tests
| Test | What It Proves |
|---|---|
| Same PDF, different metadata → same `contentHash` | Canonical extraction works (metadata immunity) |
| One character changed → different `contentHash` | Tamper detection works |
| Sorted Merkle tree: different insertion order → same root | Determinism works |
| Merkle proof generation + verification round-trip | Proofs are correct |
| ECDSA sign + verify round-trip | Signatures work |
| Tampered Merkle root → signature verification fails | Signature protects root integrity |
| Chaincode: register batch → query document → verify chain | End-to-end chaincode works |
| Chaincode: register new version → query history | Version chaining works |

### Demo Script for Evaluators
1. Register 3 loan documents in a batch → show Merkle root on-chain
2. Verify one document → VERIFIED ✅
3. Tamper one character → verify → CONTENT_TAMPERED ❌
4. Resave from different OS → verify → VERIFIED ✅ (metadata note)
5. Register new version → query history → see version chain
6. Generate audit certificate → show self-contained proof
7. Query from AuditorOrg peer → succeeds (read-only)
8. Submit from AuditorOrg → fails (no endorsement power)
