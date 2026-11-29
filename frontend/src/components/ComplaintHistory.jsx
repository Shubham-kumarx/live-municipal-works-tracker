import { useEffect, useState } from 'react'
import api from '../api/axios'

function HistoryPhoto({ url }) {
  const [src, setSrc] = useState('')
  const [error, setError] = useState(false)
  useEffect(() => {
    let active = true, objectUrl
    api.get(url, { responseType: 'blob' }).then(({ data }) => {
      if (!active) return
      objectUrl = URL.createObjectURL(data); setSrc(objectUrl)
    }).catch(() => { if (active) setError(true) })
    return () => { active = false; if (objectUrl) URL.revokeObjectURL(objectUrl) }
  }, [url])
  if (error) return <span className="t-caption">Photo unavailable.</span>
  return src ? <img src={src} alt="Update evidence" style={{ maxWidth: 200, maxHeight: 160, display: 'block', marginTop: 6 }} /> : <span className="t-caption">Loading photo…</span>
}

export default function ComplaintHistory({ complaintId, refreshKey = 0 }) {
  const [history, setHistory] = useState(null)
  const [error, setError] = useState(false)
  useEffect(() => {
    let active = true
    setHistory(null); setError(false)
    api.get(`/api/complaints/${complaintId}/updates`).then(({ data }) => { if (active) setHistory(data) })
      .catch(() => { if (active) setError(true) })
    return () => { active = false }
  }, [complaintId, refreshKey])
  if (error) return <p role="alert">Update history could not be loaded.</p>
  if (!history) return <p>Loading updates…</p>
  if (!history.length) return <p>No updates yet.</p>
  return <ol style={{ paddingLeft: 20, textAlign: 'left' }}>{history.map(item => <li key={item.id} style={{ marginBottom: 12 }}>
    <strong>{item.status.replaceAll('_', ' ')}</strong> · {item.author} · {new Date(item.createdAt).toLocaleString('en-IN')}
    <div>{item.note}</div>{item.imageUrl && <HistoryPhoto url={item.imageUrl} />}
  </li>)}</ol>
}
