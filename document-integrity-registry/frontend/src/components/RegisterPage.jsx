import { useState, useRef } from 'react'
import { commitSingle, commitBatch } from '../services/api'

export default function RegisterPage({ onSuccess }) {
  const [mode, setMode] = useState('single') // 'single' or 'batch'
  const [files, setFiles] = useState([])
  const [documentId, setDocumentId] = useState('')
  const [documentType, setDocumentType] = useState('loan_agreement')
  const [submitterId, setSubmitterId] = useState('analyst@lending.bank.com')
  const [loading, setLoading] = useState(false)
  const [result, setResult] = useState(null)
  const [error, setError] = useState(null)
  const fileInputRef = useRef(null)

  // Batch mode extra state
  const [batchEntries, setBatchEntries] = useState([])

  const handleFileSelect = (e) => {
    const selected = Array.from(e.target.files)
    if (mode === 'single') {
      setFiles(selected.slice(0, 1))
    } else {
      setFiles(selected)
    }
  }

  const addBatchEntry = () => {
    if (files.length === 0 || !documentId) return
    setBatchEntries(prev => [...prev, {
      file: files[0],
      documentId,
      documentType,
    }])
    setFiles([])
    setDocumentId('')
    if (fileInputRef.current) fileInputRef.current.value = ''
  }

  const handleSubmitSingle = async () => {
    if (files.length === 0 || !documentId) return
    setLoading(true)
    setError(null)
    setResult(null)
    try {
      const res = await commitSingle(files[0], documentId, documentType, submitterId)
      setResult(res)
      setFiles([])
      setDocumentId('')
      if (fileInputRef.current) fileInputRef.current.value = ''
      onSuccess?.()
    } catch (e) {
      setError(e.message)
    } finally {
      setLoading(false)
    }
  }

  const handleSubmitBatch = async () => {
    if (batchEntries.length === 0) return
    setLoading(true)
    setError(null)
    setResult(null)
    try {
      const res = await commitBatch(
        batchEntries.map(e => e.file),
        batchEntries.map(e => e.documentId),
        batchEntries.map(e => e.documentType),
        submitterId
      )
      setResult(res)
      setBatchEntries([])
      onSuccess?.()
    } catch (e) {
      setError(e.message)
    } finally {
      setLoading(false)
    }
  }

  return (
    <div>
      <div className="card">
        <h2>Register Document{mode === 'batch' ? 's' : ''}</h2>

        <div style={{ display: 'flex', gap: 8, marginBottom: 16 }}>
          <button
            className={`btn btn-sm ${mode === 'single' ? 'btn-primary' : 'btn-secondary'}`}
            onClick={() => setMode('single')}
          >
            Single Document
          </button>
          <button
            className={`btn btn-sm ${mode === 'batch' ? 'btn-primary' : 'btn-secondary'}`}
            onClick={() => setMode('batch')}
          >
            Batch Upload
          </button>
        </div>

        <div
          className={`drop-zone ${files.length > 0 ? 'has-file' : ''}`}
          onClick={() => fileInputRef.current?.click()}
        >
          <input
            ref={fileInputRef}
            type="file"
            onChange={handleFileSelect}
            accept=".pdf,.docx,.txt"
            multiple={mode === 'batch'}
          />
          {files.length > 0 ? (
            <>
              <p>✅ Selected:</p>
              <p className="file-name">{files.map(f => f.name).join(', ')}</p>
            </>
          ) : (
            <p>Click to select a document (PDF, DOCX, or TXT)</p>
          )}
        </div>

        <div className="form-group">
          <label>Document ID</label>
          <input
            type="text"
            value={documentId}
            onChange={(e) => setDocumentId(e.target.value)}
            placeholder="e.g., LOAN-2026-001"
          />
        </div>

        <div className="form-group">
          <label>Document Type</label>
          <select value={documentType} onChange={(e) => setDocumentType(e.target.value)}>
            <option value="loan_agreement">Loan Agreement</option>
            <option value="credit_report">Credit Report</option>
            <option value="income_verification">Income Verification</option>
            <option value="collateral_valuation">Collateral Valuation</option>
            <option value="kyc_document">KYC Document</option>
            <option value="general">General</option>
          </select>
        </div>

        <div className="form-group">
          <label>Submitter ID</label>
          <input
            type="text"
            value={submitterId}
            onChange={(e) => setSubmitterId(e.target.value)}
          />
        </div>

        {mode === 'batch' && (
          <>
            <button className="btn btn-secondary btn-sm" onClick={addBatchEntry} style={{ marginBottom: 16 }}>
              ➕ Add to Batch
            </button>
            {batchEntries.length > 0 && (
              <div style={{ marginBottom: 16 }}>
                <h3>Batch Queue ({batchEntries.length} documents)</h3>
                {batchEntries.map((entry, i) => (
                  <div key={i} className="check-item">
                    <span className="check-icon">📄</span>
                    <span>{entry.file.name} — <strong>{entry.documentId}</strong> ({entry.documentType})</span>
                  </div>
                ))}
              </div>
            )}
          </>
        )}

        <button
          className="btn btn-primary"
          onClick={mode === 'single' ? handleSubmitSingle : handleSubmitBatch}
          disabled={loading || (mode === 'single' ? (files.length === 0 || !documentId) : batchEntries.length === 0)}
        >
          {loading ? <span className="spinner" /> : null}
          {loading ? 'Committing...' : mode === 'single' ? 'Register Document' : `Commit Batch (${batchEntries.length} docs)`}
        </button>
      </div>

      {error && <div className="error">❌ {error}</div>}

      {result && (
        <div className="card">
          <h2>✅ Registration Successful</h2>
          <div className="info-grid">
            <span className="info-label">Batch ID</span>
            <span className="info-value hash">{result.batchId}</span>

            <span className="info-label">Merkle Root</span>
            <span className="info-value hash">{result.merkleRoot}</span>

            <span className="info-label">ECDSA Signature</span>
            <span className="info-value hash">{result.signature?.substring(0, 48)}...</span>

            <span className="info-label">Documents</span>
            <span className="info-value">{result.documentCount}</span>

            <span className="info-label">Prev Batch Root</span>
            <span className="info-value hash">{result.prevBatchRoot || 'null (genesis batch)'}</span>
          </div>
        </div>
      )}
    </div>
  )
}
