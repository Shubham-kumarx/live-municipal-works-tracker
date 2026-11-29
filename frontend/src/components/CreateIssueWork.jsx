import { useEffect, useRef, useState } from 'react'
import api from '../api/axios'
import { apiErrorMessage } from '../api/errors'
import { getSession } from '../auth/session'

const types = [
  ['ROAD_REPAIR', 'Road repair — potholes'],
  ['WASTE_COLLECTION', 'Waste collection — domestic trash'],
  ['PARKING_ENFORCEMENT', 'Parking enforcement — illegal parking'],
  ['TRAFFIC_SIGN_REPAIR', 'Traffic sign repair — damaged signs'],
]

export default function CreateIssueWork({ onCreated }) {
  const user = getSession()?.user || {}
  const [wards, setWards] = useState([])
  const [open, setOpen] = useState(false)
  const detailsRef = useRef(null)
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState('')
  const [form, setForm] = useState({ wardId: '', projectName: '', projectType: '', locationAddress: '', latitude: '', longitude: '', budgetAllocated: '', startDate: '', expectedEndDate: '', impactLevel: 'MEDIUM', description: '' })
  useEffect(() => {
    if (!open) return undefined
    let active = true
    api.get('/api/wards').then(({ data }) => { if (active) setWards((Array.isArray(data) ? data : []).filter(w => user.role === 'MUNICIPAL_ADMIN' || w.id === user.wardId)) })
      .catch(() => { if (active) setError('Wards could not be loaded. Close and reopen to retry.') })
    return () => { active = false }
  }, [open, user.role, user.wardId])
  function change(event) { const { name, value } = event.target; setForm(current => ({ ...current, [name]: value })) }
  async function submit(event) {
    event.preventDefault(); setError(''); setBusy(true)
    try {
      const { wardId, ...details } = form
      const payload = { ...details, latitude: Number(details.latitude), longitude: Number(details.longitude), budgetAllocated: Number(details.budgetAllocated), expectedEndDate: details.expectedEndDate || null }
      const { data } = await api.post(`/api/projects/ward/${Number(wardId)}`, payload)
      setForm({ wardId: '', projectName: '', projectType: '', locationAddress: '', latitude: '', longitude: '', budgetAllocated: '', startDate: '', expectedEndDate: '', impactLevel: 'MEDIUM', description: '' })
      if (detailsRef.current) detailsRef.current.open = false
      setOpen(false); await onCreated(data)
    } catch (err) { setError(apiErrorMessage(err, 'Work project could not be created.')) }
    finally { setBusy(false) }
  }
  return <details ref={detailsRef} className="panel" style={{ marginBottom: 16 }} onToggle={event => setOpen(event.currentTarget.open)}>
    <summary className="panel-header">Create work for issue matching</summary>
    <form className="panel-body complaint-form-grid" onSubmit={submit}>
      <p className="complaint-form-wide t-caption">Choose the appropriate work type and ward. Open complaints of the matching type within 1 km may link automatically; check locations and correct any incorrect links.</p>
      {error && <p className="complaint-form-wide complaint-error" role="alert">{error}</p>}
      <label><span className="t-label">Work name</span><input className="input" name="projectName" value={form.projectName} onChange={change} maxLength={255} required /></label>
      <label><span className="t-label">Work type</span><select className="input" aria-label="Work type" name="projectType" value={form.projectType} onChange={change} required><option value="">Select work type</option>{types.map(([value,label]) => <option key={value} value={value}>{label}</option>)}</select></label>
      <label><span className="t-label">Work ward</span><select className="input" aria-label="Work ward" name="wardId" value={form.wardId} onChange={change} required><option value="">Select ward</option>{wards.map(w => <option key={w.id} value={w.id}>{w.wardName} ({w.wardNumber})</option>)}</select></label>
      <label><span className="t-label">Work location</span><input className="input" name="locationAddress" value={form.locationAddress} onChange={change} maxLength={500} required /></label>
      <label><span className="t-label">Work latitude</span><input className="input" name="latitude" type="number" step="any" min="-90" max="90" value={form.latitude} onChange={change} required /></label>
      <label><span className="t-label">Work longitude</span><input className="input" name="longitude" type="number" step="any" min="-180" max="180" value={form.longitude} onChange={change} required /></label>
      <label><span className="t-label">Allocated budget</span><input className="input" name="budgetAllocated" type="number" min="0" step="any" value={form.budgetAllocated} onChange={change} required /></label>
      <label><span className="t-label">Start date</span><input className="input" name="startDate" type="date" value={form.startDate} onChange={change} required /></label>
      <label><span className="t-label">Expected end date (optional)</span><input className="input" name="expectedEndDate" type="date" min={form.startDate || undefined} value={form.expectedEndDate} onChange={change} /></label>
      <label><span className="t-label">Impact level</span><select className="input" aria-label="Impact level" name="impactLevel" value={form.impactLevel} onChange={change}>{['LOW','MEDIUM','HIGH','CRITICAL'].map(level => <option key={level} value={level}>{level}</option>)}</select></label>
      <label className="complaint-form-wide"><span className="t-label">Work description (optional)</span><textarea className="input" name="description" maxLength={10000} value={form.description} onChange={change} /></label>
      <div className="complaint-form-wide"><button className="btn btn-primary" type="submit" disabled={busy}>{busy ? 'Creating…' : 'Create work project'}</button></div>
    </form>
  </details>
}
