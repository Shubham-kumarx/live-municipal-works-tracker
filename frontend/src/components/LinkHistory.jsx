import { useEffect, useState } from 'react'
import api from '../api/axios'

function Events({ id, version }) {
  const [events, setEvents] = useState(null), [error, setError] = useState(false)
  useEffect(() => {
    let active = true
    api.get(`/api/complaints/${id}/link-history`).then(({ data }) => { if (active) setEvents(data) }).catch(() => { if (active) setError(true) })
    return () => { active = false }
  }, [id, version])
  if (error) return <p role="alert">Link history could not be loaded.</p>
  if (!events) return <p>Loading link history…</p>
  return <><p className="t-caption">Only actions recorded after link history was enabled appear here.</p>
    {events.length === 0 ? <p>No recorded link changes.</p> : <ol style={{ paddingLeft: 18 }}>{events.map(event => <li key={event.id} style={{ marginBottom: 8 }}>
      <strong>{event.action.replaceAll('_', ' ')}</strong> · {event.actorId == null ? 'Automatic' : `${event.actorName || 'Manager'} (#${event.actorId})`} · {new Date(event.createdAt).toLocaleString('en-IN')}
      {event.previousProjectName && <div>Previous: {event.previousProjectName} (#{event.previousProjectId})</div>}
      {event.newProjectName && <div>Work: {event.newProjectName} (#{event.newProjectId})</div>}
      {event.reason && <div>Reason: {event.reason}</div>}
    </li>)}</ol>}</>
}
export default function LinkHistory({ id, version }) {
  const [open, setOpen] = useState(false)
  return <details onToggle={event => setOpen(event.currentTarget.open)}><summary>Work link history</summary>{open && <Events id={id} version={version} />}</details>
}
