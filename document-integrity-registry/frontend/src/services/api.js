const API_BASE = '/api/v1';

export async function generateHash(file) {
  const formData = new FormData();
  formData.append('file', file);
  const res = await fetch(`${API_BASE}/hash/generate`, { method: 'POST', body: formData });
  if (!res.ok) throw new Error(`Hash generation failed: ${res.statusText}`);
  return res.json();
}

export async function commitSingle(file, documentId, documentType, submitterId) {
  const formData = new FormData();
  formData.append('file', file);
  formData.append('documentId', documentId);
  formData.append('documentType', documentType || 'general');
  formData.append('submitterId', submitterId || 'default-user');
  const res = await fetch(`${API_BASE}/commit/single`, { method: 'POST', body: formData });
  if (!res.ok) {
    const text = await res.text();
    throw new Error(`Commit failed: ${text}`);
  }
  return res.json();
}

export async function commitBatch(files, documentIds, documentTypes, submitterId) {
  const formData = new FormData();
  files.forEach(f => formData.append('files', f));
  documentIds.forEach(id => formData.append('documentIds', id));
  if (documentTypes) documentTypes.forEach(t => formData.append('documentTypes', t));
  formData.append('submitterId', submitterId || 'default-user');
  const res = await fetch(`${API_BASE}/commit/batch`, { method: 'POST', body: formData });
  if (!res.ok) throw new Error(`Batch commit failed: ${res.statusText}`);
  return res.json();
}

export async function verifyDocument(file) {
  const formData = new FormData();
  formData.append('file', file);
  const res = await fetch(`${API_BASE}/verify/document`, { method: 'POST', body: formData });
  if (!res.ok) throw new Error(`Verification failed: ${res.statusText}`);
  return res.json();
}

export async function verifyHash(contentHash) {
  const res = await fetch(`${API_BASE}/verify/hash/${contentHash}`);
  if (!res.ok) throw new Error(`Hash check failed: ${res.statusText}`);
  return res.json();
}

export async function getDocumentByHash(contentHash) {
  const res = await fetch(`${API_BASE}/query/document/${contentHash}`);
  if (res.status === 404) return null;
  if (!res.ok) throw new Error(`Query failed: ${res.statusText}`);
  return res.json();
}

export async function getDocumentHistory(contentHash) {
  const res = await fetch(`${API_BASE}/query/document/${contentHash}/history`);
  if (res.status === 404) return [];
  if (!res.ok) throw new Error(`History query failed: ${res.statusText}`);
  return res.json();
}

export async function getDocumentsByBusinessId(documentId) {
  const res = await fetch(`${API_BASE}/query/document/by-id/${documentId}`);
  if (!res.ok) throw new Error(`Query failed: ${res.statusText}`);
  return res.json();
}

export async function getAllBatches() {
  const res = await fetch(`${API_BASE}/query/batches`);
  if (!res.ok) throw new Error(`Batches query failed: ${res.statusText}`);
  return res.json();
}

export async function verifyBatchChain() {
  const res = await fetch(`${API_BASE}/query/batch/chain/verify`);
  if (!res.ok) throw new Error(`Chain verify failed: ${res.statusText}`);
  return res.json();
}

export async function getStats() {
  const res = await fetch(`${API_BASE}/query/stats`);
  if (!res.ok) throw new Error(`Stats query failed: ${res.statusText}`);
  return res.json();
}

export async function generateAuditCertificate(contentHash) {
  const res = await fetch(`${API_BASE}/audit/certificate/${contentHash}`);
  if (res.status === 404) return null;
  if (!res.ok) throw new Error(`Audit cert failed: ${res.statusText}`);
  return res.json();
}
