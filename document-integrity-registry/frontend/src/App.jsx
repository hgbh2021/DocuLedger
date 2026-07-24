import { useState, useEffect } from 'react'
import RegisterPage from './components/RegisterPage'
import VerifyPage from './components/VerifyPage'
import HistoryPage from './components/HistoryPage'
import AuditPage from './components/AuditPage'
import { getStats, verifyBatchChain } from './services/api'

const TABS = [
  { id: 'register', label: '📝 Register', icon: '📝' },
  { id: 'verify', label: '✅ Verify', icon: '✅' },
  { id: 'history', label: '🔍 History', icon: '🔍' },
  { id: 'audit', label: '📋 Audit', icon: '📋' },
]

export default function App() {
  const [activeTab, setActiveTab] = useState('register')
  const [stats, setStats] = useState(null)
  const [chainStatus, setChainStatus] = useState(null)

  const loadStats = async () => {
    try {
      const [s, c] = await Promise.all([getStats(), verifyBatchChain()])
      setStats(s)
      setChainStatus(c)
    } catch (e) {
      // Backend may not be running yet
    }
  }

  useEffect(() => { loadStats() }, [activeTab])

  const renderPage = () => {
    switch (activeTab) {
      case 'register': return <RegisterPage onSuccess={loadStats} />
      case 'verify': return <VerifyPage />
      case 'history': return <HistoryPage />
      case 'audit': return <AuditPage />
      default: return null
    }
  }

  return (
    <div className="app">
      <header className="app-header">
        <h1>DocuLedger</h1>
        <p>Merkle Tree-Based Document Integrity Registry</p>
      </header>

      {stats && (
        <div className="stats-bar">
          <div className="stat-card">
            <div className="stat-value">{stats.totalDocuments || 0}</div>
            <div className="stat-label">Documents</div>
          </div>
          <div className="stat-card">
            <div className="stat-value">{stats.totalBatches || 0}</div>
            <div className="stat-label">Batches</div>
          </div>
          <div className="stat-card">
            <div className="stat-value" style={{ color: chainStatus?.intact ? '#10b981' : '#ef4444' }}>
              {chainStatus?.intact ? '✓ Intact' : '✗ Broken'}
            </div>
            <div className="stat-label">Chain Status</div>
          </div>
        </div>
      )}

      <nav className="tabs">
        {TABS.map(tab => (
          <button
            key={tab.id}
            className={`tab ${activeTab === tab.id ? 'active' : ''}`}
            onClick={() => setActiveTab(tab.id)}
          >
            {tab.label}
          </button>
        ))}
      </nav>

      {renderPage()}
    </div>
  )
}
