import { useEffect, useState } from 'react'
import api from '../api/axios'

export default function WardComparison() {
  const [rows, setRows] = useState(null)
  const [error, setError] = useState(false)
  useEffect(() => {
    let active = true
    api.get('/api/dashboard/ward-response').then(({ data }) => { if (active) setRows(data) })
      .catch(() => { if (active) setError(true) })
    return () => { active = false }
  }, [])
  return <section className="panel" aria-label="Ward response comparison" style={{ marginTop: 16 }}>
    <div className="panel-header"><span className="t-strong">Ward response comparison</span></div>
    <div className="panel-body">
      <p className="t-caption">All recorded complaints, grouped by issue ward. Median days is from submission to the first recorded resolution update, only for resolved complaints with a valid timestamp. Small samples can be misleading. Fewer reports do not necessarily mean fewer problems; reporting access and participation differ.</p>
      {error ? <p role="alert">Ward comparison could not be loaded.</p> : !rows ? <p>Loading ward comparison…</p> : <div style={{ overflowX: 'auto' }}><table className="data-table"><thead><tr><th>Ward</th><th>Complaints</th><th>Resolved</th><th>Timed resolutions</th><th>Median days</th></tr></thead><tbody>
        {rows.map(row => <tr key={row.wardId ?? 'unassigned'}><td>{row.wardName}</td><td>{row.complaintCount}</td><td>{row.resolvedCount}</td><td>{row.timedResolvedCount}</td><td>{row.medianResolutionDays == null ? 'Unavailable' : row.medianResolutionDays.toFixed(2)}</td></tr>)}
      </tbody></table></div>}
    </div>
  </section>
}
