# DocuLedger — Cryptographic Document Integrity Registry

[![Java](https://img.shields.io/badge/Java-21-orange.svg)](https://www.oracle.com/java/)
[![Spring Boot](https://img.shields.io/badge/Spring%20Boot-3.x-green.svg)](https://spring.io/projects/spring-boot)
[![Vite](https://img.shields.io/badge/Vite-5.x-purple.svg)](https://vitejs.dev/)
[![React](https://img.shields.io/badge/React-18-blue.svg)](https://reactjs.org/)

**DocuLedger** is an enterprise-grade document integrity and authenticity verification registry. It uses **canonical content extraction**, **SHA-256 hashing**, **Sorted Merkle Trees**, and **ECDSA (P-256) digital signatures** to guarantee document immutability and tamper detection without exposing raw document content.

---

## 🏛️ Key Features

- 📄 **Format-Aware Canonical Extraction**: Normalizes formatting variations across PDF, DOCX, and TXT files so identical textual content yields the exact same cryptographic hash.
- 🌳 **Sorted Merkle Tree Engine**: Efficiently aggregates individual document hashes into verifiable batch Merkle roots with $O(\log N)$ inclusion proofs.
- 🔏 **ECDSA P-256 Signature Signer**: Signs every committed Merkle root using BouncyCastle security provider to ensure non-repudiation.
- 🔍 **Tamper Verification**: Instant verification of document integrity by comparing re-calculated canonical hashes and cryptographic proofs against recorded Merkle roots.
- 📜 **Audit Certificate Generation**: Generates standalone, portable JSON audit certificates containing complete verification paths and signatures.
- 🎨 **Modern Web Portal**: Intuitive React dashboard for drag-and-drop registration, verification, version tracking, and auditing.

---

## 🔒 Security & Data Privacy

To ensure sensitive enterprise data and private keys are protected:
- **Zero Raw Content Exposure**: Only document SHA-256 hashes and canonical metadata are stored in the database.
- **Git Ignore Security**: Local databases (`*.mv.db`), cryptographic keystores containing ECDSA private keys (`*.jks`), dependency modules (`node_modules/`), and build binaries (`target/`) are excluded from source control via `.gitignore`.

---

## 📋 Prerequisites

Before running DocuLedger, ensure you have installed:
- **Java 17 or higher** (Java 21 recommended)
- **Apache Maven 3.8+**
- **Node.js 18+** and **npm**

---

## 🚀 How to Run

### 1. Start the Backend API Server

Navigate to the backend directory and launch the Spring Boot service:

```bash
cd document-integrity-registry/backend

# Using Maven
mvn spring-boot:run
```

*(Alternatively, run `com.docledger.DocLedgerApplication` from your IDE.)*

- Backend Server URL: `http://localhost:8080`
- Swagger API UI: `http://localhost:8080/swagger-ui.html`
- H2 Console: `http://localhost:8080/h2-console` (JDBC URL: `jdbc:h2:file:./data/docledger`, User: `sa`, Password: *[blank]*)

---

### 2. Start the Frontend Web Application

In a new terminal window, navigate to the frontend directory:

```bash
cd document-integrity-registry/frontend

# Install dependencies (first time only)
npm install

# Start the Vite development server
npm run dev
```

- Frontend App URL: `http://localhost:5173`

---

## 🧪 Testing Document Verification (Quick Start)

You can test DocuLedger immediately using sample documents provided in `document-integrity-registry/`:

1. **Register a Document**:
   - Open `http://localhost:5173` and go to the **Register** tab.
   - Upload `test_loan.txt` (or enter document ID `LOAN-1001`).
   - Click **Submit Batch** to commit the document hash to the Merkle tree.
2. **Verify Authentic Document**:
   - Go to the **Verify** tab and upload `test_loan.txt`.
   - The status will display **VERIFIED** with a valid Merkle inclusion proof.
3. **Detect Tampered Document**:
   - Go to the **Verify** tab and upload `test_loan_tampered.txt` under document ID `LOAN-1001`.
   - DocuLedger will detect content tampering and show **INVALID / TAMPERED**.
4. **View Audit Trail**:
   - Go to **Audit** tab to generate a signed compliance certificate for the document.

---

## 🛠️ API Reference Summary

| Endpoint | Method | Description |
|---|---|---|
| `/api/v1/hash/extract` | `POST` | Extracts canonical text and SHA-256 hash |
| `/api/v1/commit/queue` | `POST` | Queues document version for Merkle batching |
| `/api/v1/commit/trigger` | `POST` | Forces immediate batch commitment & root signing |
| `/api/v1/verify/document` | `POST` | Verifies uploaded document against ledger |
| `/api/v1/query/history/{docId}` | `GET` | Retrieves full version lineage of a document |
| `/api/v1/audit/certificate/{docId}`| `GET` | Generates signed audit certificate |

---

## 📁 Project Structure

```
.
├── .gitignore                      # Configured to protect keys, DBs & node_modules
├── README.md                       # Documentation & setup guide
└── document-integrity-registry/
    ├── backend/                    # Spring Boot REST API & Cryptographic Engine
    │   ├── pom.xml
    │   └── src/main/java/com/docledger/
    │       ├── config/             # CORS & BouncyCastle Crypto Config
    │       ├── crypto/             # Merkle Tree, ECDSA Signer, Extractors
    │       ├── model/              # JPA Entities & DTOs
    │       ├── repository/         # Spring Data JPA Repositories
    │       ├── service/            # Hashing, Commit, Verification & Audit Services
    │       └── web/                # REST Controllers
    ├── frontend/                   # React + Vite Web Dashboard
    │   ├── package.json
    │   └── src/
    │       ├── components/         # Register, Verify, History, Audit Views
    │       └── services/api.js     # Axios API Client
    └── test_loan.txt               # Sample documents for verification testing
```
