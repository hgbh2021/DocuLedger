import { useState, useRef } from 'react'
import { verifyDocument } from '../services/api'

export default function VerifyPage() {
  const [file, setFile] = useState(null)
  const [loading, setLoading] = useState(false)
  const [result, setResult] = useState(null)
  const [error, setError] = useState(null)
  const fileInputRef = useRef(null)

  const handleVerify = async () => {
    if (!file) return
    setLoading(true)
    setError(null)
    setResult(null)
    try {
      const res = await verifyDocument(file)
      setResult(res)
    } catch (e) {
      setError(e.message)
    } finally {
      setLoading(false)
    }
  }

  const statusConfig = {
    VERIFIED: { class: 'status-verified', icon: '✅', label: 'VERIFIED — Document integrity confirmed' },
    CONTENT_TAMPERED: { class: 'status-tampered', icon: '❌', label: 'CONTENT TAMPERED — Document has been modified' },
    UNREGISTERED: { class: 'status-unregistered', icon: '⚠️', label: 'UNREGISTERED — Document not found on ledger' },
  }

  return (
    <div>
      <div className="card">
        <h2>Verify Document Integrity</h2>
        <p style={{ color: 'var(--text-secondary)', fontSize: '0.85rem', marginBottom: 16 }}>
          Upload a document to check if it has been tampered with since registration.
          The system extracts canonical content (stripping metadata), computes SHA-256,
          and verifies against the on-chain Merkle tree.
        </p>

        <div
          className={`drop-zone ${file ? 'has-file' : ''}`}
          onClick={() => fileInputRef.current?.click()}
        >
          <input
            ref={fileInputRef}
            type="file"
            onChange={(e) => setFile(e.target.files[0])}
            accept=".pdf,.docx,.txt"
          />
          {file ? (
            <>
              <p>✅ Selected:</p>
              <p className="file-name">{file.name}</p>
            </>
          ) : (
            <p>Click to select a document to verify</p>
          )}
        </div>

        <button
          className="btn btn-primary"
          onClick={handleVerify}
          disabled={loading || !file}
          style={{ marginTop: 16 }}
        >
          {loading ? <span className="spinner" /> : null}
          {loading ? 'Verifying...' : '🔍 Verify Document'}
        </button>
      </div>

      {error && <div className="error">❌ {error}</div>}

      {result && (
        <>
          {/* Status Banner */}
          <div className="card" style={{ textAlign: 'center' }}>
            <div className={`status ${statusConfig[result.status]?.class || ''}`} style={{ fontSize: '1rem', padding: '10px 24px' }}>
              {statusConfig[result.status]?.icon} {statusConfig[result.status]?.label}
            </div>

            {result.rawFileNote && (
              <p style={{ color: 'var(--accent-amber)', fontSize: '0.82rem', marginTop: 12, fontStyle: 'italic' }}>
                ℹ️ {result.rawFileNote}
              </p>
            )}
          </div>

          {/* Verification Checks */}
          <div className="card">
            <h2>Verification Checks</h2>
            <ul className="check-list">
              <li className="check-item">
                <span className="check-icon">{result.contentHashMatch ? '✅' : '❌'}</span>
                <span>Content Hash Match (canonical content, metadata-immune)</span>
              </li>
              <li className="check-item">
                <span className="check-icon">{result.rawFileHashMatch ? '✅' : '⚠️'}</span>
                <span>Raw File Hash Match (exact byte-for-byte, includes metadata)</span>
              </li>
              <li className="check-item">
                <span className="check-icon">{result.merkleProofValid ? '✅' : '❌'}</span>
                <span>Merkle Proof Valid (document is in the committed batch)</span>
              </li>
              <li className="check-item">
                <span className="check-icon">{result.signatureValid ? '✅' : '❌'}</span>
                <span>ECDSA Signature Valid (non-repudiation — signed by known identity)</span>
              </li>
              <li className="check-item">
                <span className="check-icon">{result.batchChainIntact ? '✅' : '❌'}</span>
                <span>Batch Chain Intact (all batches linked correctly)</span>
              </li>
            </ul>
          </div>

          {/* Hash Details */}
          <div className="card">
            <h2>Hash Details</h2>
            <div className="info-grid">
              <span className="info-label">Computed Content Hash</span>
              <span className="info-value hash">{result.computedContentHash}</span>

              <span className="info-label">Computed Raw Hash</span>
              <span className="info-value hash">{result.computedRawFileHash}</span>

              {result.onChainContentHash && (
                <>
                  <span className="info-label">On-Chain Content Hash</span>
                  <span className="info-value hash">{result.onChainContentHash}</span>

                  <span className="info-label">On-Chain Raw Hash</span>
                  <span className="info-value hash">{result.onChainRawFileHash}</span>
                </>
              )}
            </div>
          </div>

          {/* Document Info */}
          {result.document && (
            <div className="card">
              <h2>Document Record</h2>
              <div className="info-grid">
                <span className="info-label">Document ID</span>
                <span className="info-value">{result.document.documentId}</span>

                <span className="info-label">Version</span>
                <span className="info-value">{result.document.version}</span>

                <span className="info-label">Type</span>
                <span className="info-value">{result.document.documentType}</span>

                <span className="info-label">Status</span>
                <span className={`status status-${result.document.status?.toLowerCase()}`}>
                  {result.document.status}
                </span>

                <span className="info-label">Submitted By</span>
                <span className="info-value">{result.document.submitterId}</span>

                <span className="info-label">Registered At</span>
                <span className="info-value">
                  {new Date(result.document.timestamp * 1000).toLocaleString()}
                </span>

                <span className="info-label">Batch ID</span>
                <span className="info-value hash">{result.document.batchId}</span>

                {result.document.prevVersionHash && (
                  <>
                    <span className="info-label">Previous Version</span>
                    <span className="info-value hash">{result.document.prevVersionHash}</span>
                  </>
                )}
              </div>
            </div>
          )}

          {/* Version History */}
          {result.versionHistory && result.versionHistory.length > 1 && (
            <div className="card">
              <h2>Version History</h2>
              <div className="timeline">
                {result.versionHistory.map((v, i) => (
                  <div key={v.contentHash} className="timeline-item">
                    <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>
                      <strong>Version {v.version}</strong>
                      <span className={`status status-${v.status?.toLowerCase()}`} style={{ fontSize: '0.7rem', padding: '2px 8px' }}>
                        {v.status}
                      </span>
                    </div>
                    <div style={{ fontSize: '0.8rem', color: 'var(--text-muted)', marginTop: 4 }}>
                      {new Date(v.timestamp * 1000).toLocaleString()} — {v.submitterId}
                    </div>
                    <div className="hash" style={{ marginTop: 4, fontSize: '0.72rem' }}>
                      {v.contentHash}
                    </div>
                  </div>
                ))}
              </div>
            </div>
          )}
        </>
      )}
    </div>
  )
}
