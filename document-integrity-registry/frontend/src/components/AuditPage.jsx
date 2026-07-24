import { useState } from 'react'
import { generateAuditCertificate, verifyBatchChain } from '../services/api'

export default function AuditPage() {
  const [contentHash, setContentHash] = useState('')
  const [loading, setLoading] = useState(false)
  const [certificate, setCertificate] = useState(null)
  const [chainResult, setChainResult] = useState(null)
  const [error, setError] = useState(null)

  const handleGenerateCert = async () => {
    if (!contentHash) return
    setLoading(true)
    setError(null)
    setCertificate(null)
    try {
      const res = await generateAuditCertificate(contentHash)
      if (!res) {
        setError('Document not found on ledger.')
        return
      }
      setCertificate(res)
    } catch (e) {
      setError(e.message)
    } finally {
      setLoading(false)
    }
  }

  const handleVerifyChain = async () => {
    setLoading(true)
    setError(null)
    try {
      const res = await verifyBatchChain()
      setChainResult(res)
    } catch (e) {
      setError(e.message)
    } finally {
      setLoading(false)
    }
  }

  const downloadCertificate = () => {
    if (!certificate) return
    const json = JSON.stringify(certificate, null, 2)
    const blob = new Blob([json], { type: 'application/json' })
    const url = URL.createObjectURL(blob)
    const a = document.createElement('a')
    a.href = url
    a.download = `audit-certificate-${certificate.certificateId}.json`
    a.click()
    URL.revokeObjectURL(url)
  }

  return (
    <div>
      {/* Chain Integrity Verification */}
      <div className="card">
        <h2>Batch Chain Integrity</h2>
        <p style={{ color: 'var(--text-secondary)', fontSize: '0.85rem', marginBottom: 12 }}>
          Verify the hash-chain integrity of all committed batches.
          Each batch links to the previous one via prevBatchMerkleRoot — any tampering breaks the chain.
        </p>
        <button className="btn btn-primary" onClick={handleVerifyChain} disabled={loading}>
          🔗 Verify Chain Integrity
        </button>

        {chainResult && (
          <div style={{ marginTop: 16 }}>
            <div className={`status ${chainResult.intact ? 'status-verified' : 'status-tampered'}`}
              style={{ fontSize: '0.9rem', padding: '8px 18px' }}>
              {chainResult.intact ? '✅' : '❌'} {chainResult.message}
            </div>
            <div className="info-grid" style={{ marginTop: 12 }}>
              <span className="info-label">Verified Batches</span>
              <span className="info-value">{chainResult.verifiedBatches}</span>
              <span className="info-label">Chain Intact</span>
              <span className="info-value">{chainResult.intact ? 'Yes' : 'No'}</span>
            </div>
          </div>
        )}
      </div>

      {/* Audit Certificate Generation */}
      <div className="card">
        <h2>Generate Audit Certificate</h2>
        <p style={{ color: 'var(--text-secondary)', fontSize: '0.85rem', marginBottom: 12 }}>
          Generate a self-contained, offline-verifiable audit certificate for a document.
          The certificate includes the Merkle proof, ECDSA signature, and batch chain —
          a regulator can verify it without access to this system.
        </p>

        <div style={{ display: 'flex', gap: 8 }}>
          <div className="form-group" style={{ flex: 1 }}>
            <label>Content Hash</label>
            <input
              type="text"
              value={contentHash}
              onChange={(e) => setContentHash(e.target.value)}
              placeholder="Paste the document's content hash"
              onKeyDown={(e) => e.key === 'Enter' && handleGenerateCert()}
            />
          </div>
          <button className="btn btn-primary" onClick={handleGenerateCert}
            disabled={loading || !contentHash} style={{ alignSelf: 'flex-end', marginBottom: 16 }}>
            📋 Generate
          </button>
        </div>
      </div>

      {error && <div className="error">❌ {error}</div>}

      {certificate && (
        <div className="card">
          <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>
            <h2>Audit Certificate</h2>
            <button className="btn btn-secondary btn-sm" onClick={downloadCertificate}>
              ⬇️ Download JSON
            </button>
          </div>

          <div className="info-grid" style={{ marginBottom: 16 }}>
            <span className="info-label">Certificate ID</span>
            <span className="info-value">{certificate.certificateId}</span>
            <span className="info-label">Generated At</span>
            <span className="info-value">{certificate.generatedAt}</span>
          </div>

          {/* Document Info */}
          {certificate.document && (
            <>
              <h3>Document</h3>
              <div className="info-grid" style={{ marginBottom: 12 }}>
                <span className="info-label">Document ID</span>
                <span className="info-value">{certificate.document.documentId}</span>
                <span className="info-label">Version</span>
                <span className="info-value">{certificate.document.version}</span>
                <span className="info-label">Type</span>
                <span className="info-value">{certificate.document.documentType}</span>
                <span className="info-label">Content Hash</span>
                <span className="hash">{certificate.document.contentHash}</span>
                <span className="info-label">Registered By</span>
                <span className="info-value">{certificate.document.registeredBy}</span>
              </div>
            </>
          )}

          {/* Crypto Proofs */}
          {certificate.proofs && (
            <>
              <h3>Cryptographic Proofs</h3>

              {certificate.proofs.merkleProof && (
                <div style={{ marginBottom: 12 }}>
                  <div className="info-grid" style={{ fontSize: '0.82rem' }}>
                    <span className="info-label">Merkle Root</span>
                    <span className="hash">{certificate.proofs.merkleProof.root}</span>
                    <span className="info-label">Leaf Hash</span>
                    <span className="hash">{certificate.proofs.merkleProof.leafHash}</span>
                    <span className="info-label">Proof Path</span>
                    <span className="info-value">
                      {certificate.proofs.merkleProof.positions?.join(' → ') || 'Single leaf (no siblings)'}
                    </span>
                  </div>
                </div>
              )}

              {certificate.proofs.rootSignature && (
                <div style={{ marginBottom: 12 }}>
                  <div className="info-grid" style={{ fontSize: '0.82rem' }}>
                    <span className="info-label">Signature Algorithm</span>
                    <span className="info-value">{certificate.proofs.rootSignature.algorithm}</span>
                    <span className="info-label">Curve</span>
                    <span className="info-value">{certificate.proofs.rootSignature.curve}</span>
                    <span className="info-label">Signature</span>
                    <span className="hash" style={{ fontSize: '0.7rem' }}>
                      {certificate.proofs.rootSignature.signature?.substring(0, 80)}...
                    </span>
                  </div>
                </div>
              )}
            </>
          )}

          {/* Verification Steps */}
          {certificate.verificationSteps && (
            <>
              <h3>Verification Steps (for auditors)</h3>
              <ol style={{ paddingLeft: 20, fontSize: '0.82rem', color: 'var(--text-secondary)' }}>
                {certificate.verificationSteps.map((step, i) => (
                  <li key={i} style={{ marginBottom: 4 }}>{step.replace(/^\d+\.\s*/, '')}</li>
                ))}
              </ol>
            </>
          )}

          {/* Raw JSON */}
          <h3>Raw Certificate (JSON)</h3>
          <div className="cert-block">
            {JSON.stringify(certificate, null, 2)}
          </div>
        </div>
      )}
    </div>
  )
}
