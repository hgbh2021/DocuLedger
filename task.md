# Implementation Task List — DocuLedger

## Phase 1: Project Setup
- [ ] Create Maven project structure (`pom.xml` with all dependencies)
- [ ] Create `application.yml` (H2, server config, batch scheduler config)
- [ ] Create `DocLedgerApplication.java` (main class)
- [ ] Create `CorsConfig.java` (allow frontend)
- [ ] Create `CryptoConfig.java` (BouncyCastle provider, ECDSA key pair)

## Phase 2: Crypto Core (The Differentiator)
- [ ] `HashUtil.java` — SHA-256 utility
- [ ] `CanonicalContent.java` — model for extracted content
- [ ] `PdfCanonicalExtractor.java` — PDFBox-based content extraction
- [ ] `DocxCanonicalExtractor.java` — POI-based content extraction
- [ ] `ContentExtractorFactory.java` — format detection + dispatch
- [ ] `SortedMerkleTree.java` — full Merkle tree: build, proof, verify
- [ ] `MerkleRootSigner.java` — ECDSA P-256 sign/verify

## Phase 3: Data Models & Persistence
- [ ] `DocumentVersion.java` — JPA entity
- [ ] `MerkleBatch.java` — JPA entity
- [ ] `MerkleProof.java` — POJO for proof data
- [ ] `MerkleTreeResult.java` — POJO for tree build result
- [ ] `HashResult.java` — DTO for hash response
- [ ] `VerificationResult.java` — DTO for verify response
- [ ] `AuditCertificate.java` — DTO for audit certificate
- [ ] `DocumentVersionRepository.java` — Spring Data JPA
- [ ] `MerkleBatchRepository.java` — Spring Data JPA

## Phase 4: Services (Business Logic)
- [ ] `HashingService.java` — content extraction + hashing
- [ ] `CommitService.java` — Merkle tree build + sign + persist
- [ ] `QueryService.java` — document/batch lookups + history traversal
- [ ] `VerificationService.java` — orchestrates hash → lookup → proof verify
- [ ] `AuditService.java` — audit certificate generation
- [ ] `BatchSchedulerService.java` — accumulate + batch on timer/count

## Phase 5: REST Controllers
- [ ] `HashController.java` — `/api/v1/hash/*`
- [ ] `CommitController.java` — `/api/v1/commit/*`
- [ ] `QueryController.java` — `/api/v1/query/*`
- [ ] `VerificationController.java` — `/api/v1/verify/*`
- [ ] `AuditController.java` — `/api/v1/audit/*`

## Phase 6: Frontend (Minimal React UI)
- [ ] Vite + React project setup
- [ ] `App.jsx` — tab-based layout (Register, Verify, Query, Audit)
- [ ] `RegisterPage.jsx` — upload documents, submit batch
- [ ] `VerifyPage.jsx` — upload document, show verification result
- [ ] `HistoryPage.jsx` — query version history by document ID or hash
- [ ] `AuditPage.jsx` — generate and display audit certificate
- [ ] `api.js` — REST client to backend
- [ ] Styling (CSS)

## Phase 7: Build & Verify
- [ ] Backend compiles and starts
- [ ] Frontend builds and connects
- [ ] End-to-end test: register → verify → tamper → verify → history
