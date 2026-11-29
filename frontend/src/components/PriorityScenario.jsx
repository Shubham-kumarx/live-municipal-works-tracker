import { useState } from 'react'
import api from '../api/axios'
import { apiErrorMessage } from '../api/errors'

export default function PriorityScenario({ project, priority }) {
  const volume = priority?.factors?.find(f => f.name === 'COMPLAINT_VOLUME')?.rawValue ?? '0'
  const [count, setCount] = useState(String(volume))
  const [progress, setProgress] = useState(String(project.progressPercentage ?? 0))
  const [result, setResult] = useState(null)
  const [error, setError] = useState('')
  const [loading, setLoading] = useState(false)
  async function calculate(event) {
    event.preventDefault(); setError(''); setResult(null)
    if (!/^\d+$/.test(count) || !/^\d+$/.test(progress) || Number(count) > 10000 || Number(progress) > 100) {
      setError('Enter a complaint count from 0 to 10,000 and progress from 0 to 100.'); return
    }
    setLoading(true)
    try {
      const { data } = await api.get(`/api/projects/${project.id}/priority/simulate`, { params: { complaintCount: Number(count), progressPercentage: Number(progress) } })
      setResult(data)
    } catch (requestError) { setError(apiErrorMessage(requestError, 'Simulation could not be calculated.')) }
    finally { setLoading(false) }
  }
  return <details style={{ border: '1px solid var(--border)', padding: 10, borderRadius: 'var(--r-md)' }}>
    <summary>What if? Priority simulation</summary>
    <p className="t-caption">Hypothetical only: no project or complaint is changed. Other factors, including current linked-complaint severity, remain unchanged.</p>
    <form onSubmit={calculate} style={{ display: 'grid', gap: 8 }}>
      <label>Hypothetical complaint count<input className="input" type="number" min="0" max="10000" step="1" value={count} onChange={e => setCount(e.target.value)} /></label>
      <label>Hypothetical progress (%)<input className="input" type="number" min="0" max="100" step="1" value={progress} onChange={e => setProgress(e.target.value)} /></label>
      <button className="btn btn-sm" disabled={loading}>{loading ? 'Calculating…' : 'Compare'}</button>
    </form>
    {error && <p role="alert">{error}</p>}
    {result && <div role="status"><strong>Current: {priority.totalScore.toFixed(1)} ({priority.priorityLevel})</strong><br /><strong>Scenario: {result.totalScore.toFixed(1)} ({result.priorityLevel})</strong><p className="t-caption">Difference: {(result.totalScore - priority.totalScore).toFixed(1)} points. Advisory rule-based score.</p></div>}
  </details>
}
