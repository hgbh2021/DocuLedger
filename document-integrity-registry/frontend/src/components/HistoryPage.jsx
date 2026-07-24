import { useState } from 'react'
import { getDocumentsByBusinessId, getDocumentHistory, getAllBatches } from '../services/api'

export default function HistoryPage() {
  const [searchType, setSearchType] = useState('documentId') // documentId or contentHash or batches
  const [searchValue, setSearchValue] = useState('')
  const [loading, setLoading] = useState(false)
  const [results, setResults] = useState(null)
  const [batches, setBatches] = useState(null)
  const [error, setError] = useState(null)

  const handleSearch = async () => {
    if (!searchValue && searchType !== 'batches') return
    setLoading(true)
    setError(null)
    setResults(null)
    setBatches(null)

    try {
      if (searchType === 'documentId') {
        const res = await getDocumentsByBusinessId(searchValue)
        setResults(res)
      } else if (searchType === 'contentHash') {
        const res = await getDocumentHistory(searchValue)
        setResults(res)
      } else if (searchType === 'batches') {
        const res = await getAllBatches()
        setBatches(res)
      }
    } catch (e) {
      setError(e.message)
    } finally {
      setLoading(false)
    }
  }

  const loadBatches = async () => {
    setSearchType('batches')
    setLoading(true)
    setError(null)
    setResults(null)
    try {
      const res = await getAllBatches()
      setBatches(res)
    } catch (e) {
      setError(e.message)
    } finally {
      setLoading(false)
    }
  }

  return (
    <div>
      <div className="card">
        <h2>Query Ledger</h2>

        <div style={{ display: 'flex', gap: 8, marginBottom: 16 }}>
          <button
            className={`btn btn-sm ${searchType === 'documentId' ? 'btn-primary' : 'btn-secondary'}`}
            onClick={() => { setSearchType('documentId'); setResults(null); setBatches(null) }}
          >
            By Document ID
          </button>
          <button
            className={`btn btn-sm ${searchType === 'contentHash' ? 'btn-primary' : 'btn-secondary'}`}
            onClick={() => { setSearchType('contentHash'); setResults(null); setBatches(null) }}
          >
            By Content Hash
          </button>
          <button
            className={`btn btn-sm ${searchType === 'batches' ? 'btn-primary' : 'btn-secondary'}`}
            onClick={loadBatches}
          >
            All Batches
          </button>
        </div>

        {searchType !== 'batches' && (
          <div style={{ display: 'flex', gap: 8 }}>
            <div className="form-group" style={{ flex: 1 }}>
              <label>{searchType === 'documentId' ? 'Document ID' : 'Content Hash'}</label>
              <input
                type="text"
                value={searchValue}
                onChange={(e) => setSearchValue(e.target.value)}
                placeholder={searchType === 'documentId' ? 'e.g., LOAN-2026-001' : 'e.g., a1b2c3d4...'}
                onKeyDown={(e) => e.key === 'Enter' && handleSearch()}
              />
            </div>
            <button className="btn btn-primary" onClick={handleSearch} disabled={loading || !searchValue}
              style={{ alignSelf: 'flex-end', marginBottom: 16 }}>
              {loading ? <span className="spinner" /> : '🔍'} Search
            </button>
          </div>
        )}
      </div>

      {error && <div className="error">❌ {error}</div>}

      {/* Document Results */}
      {results && (
        <div className="card">
          <h2>Results ({results.length} version{results.length !== 1 ? 's' : ''})</h2>
          {results.length === 0 ? (
            <p style={{ color: 'var(--text-muted)' }}>No documents found.</p>
          ) : (
            <div className="timeline">
              {results.map((doc) => (
                <div key={doc.contentHash} className="timeline-item">
                  <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>
                    <strong>v{doc.version} — {doc.documentId}</strong>
                    <span className={`status status-${doc.status?.toLowerCase()}`} style={{ fontSize: '0.7rem', padding: '2px 8px' }}>
                      {doc.status}
                    </span>
                  </div>
                  <div className="info-grid" style={{ marginTop: 8, fontSize: '0.82rem' }}>
                    <span className="info-label">Content Hash</span>
                    <span className="hash">{doc.contentHash}</span>
                    <span className="info-label">Type</span>
                    <span>{doc.documentType}</span>
                    <span className="info-label">Submitted By</span>
                    <span>{doc.submitterId}</span>
                    <span className="info-label">Registered</span>
                    <span>{new Date(doc.timestamp * 1000).toLocaleString()}</span>
                    <span className="info-label">Batch</span>
                    <span className="hash" style={{ fontSize: '0.72rem' }}>{doc.batchId}</span>
                    {doc.prevVersionHash && (
                      <>
                        <span className="info-label">Previous Version</span>
                        <span className="hash" style={{ fontSize: '0.72rem' }}>{doc.prevVersionHash}</span>
                      </>
                    )}
                  </div>
                </div>
              ))}
            </div>
          )}
        </div>
      )}

      {/* Batch Results */}
      {batches && (
        <div className="card">
          <h2>Merkle Batches ({batches.length})</h2>
          {batches.length === 0 ? (
            <p style={{ color: 'var(--text-muted)' }}>No batches yet.</p>
          ) : (
            batches.map((batch) => (
              <div key={batch.batchId} style={{
                borderBottom: '1px solid var(--border)',
                paddingBottom: 12,
                marginBottom: 12,
              }}>
                <div style={{ display: 'flex', justifyContent: 'space-between', alignItems: 'center' }}>
                  <strong style={{ fontSize: '0.85rem' }}>{batch.batchId}</strong>
                  <span style={{ color: 'var(--text-muted)', fontSize: '0.8rem' }}>
                    {batch.documentCount} doc{batch.documentCount !== 1 ? 's' : ''}
                  </span>
                </div>
                <div className="info-grid" style={{ marginTop: 6, fontSize: '0.8rem' }}>
                  <span className="info-label">Merkle Root</span>
                  <span className="hash">{batch.merkleRoot}</span>
                  <span className="info-label">Prev Batch Root</span>
                  <span className="hash">{batch.prevBatchMerkleRoot || 'null (genesis)'}</span>
                  <span className="info-label">Submitted By</span>
                  <span>{batch.submitterId}</span>
                  <span className="info-label">Time</span>
                  <span>{new Date(batch.timestamp * 1000).toLocaleString()}</span>
                </div>
              </div>
            ))
          )}
        </div>
      )}
    </div>
  )
}
