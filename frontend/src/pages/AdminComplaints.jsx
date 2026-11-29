import { useCallback, useEffect, useState } from 'react'
import { Link } from 'react-router-dom'
import api from '../api/axios'
import ComplaintHistory from '../components/ComplaintHistory'
import ComplaintPhoto from '../components/ComplaintPhoto'
import CreateIssueWork from '../components/CreateIssueWork'
import LinkHistory from '../components/LinkHistory'
import { distanceMetres } from '../utils/relatedReports'
import { apiErrorMessage } from '../api/errors'
import { complaintIssueTypeLabel } from '../constants/complaintIssueTypes'

const NEXT_STATUS = { SUBMITTED: 'UNDER_REVIEW', UNDER_REVIEW: 'WORK_ASSIGNED', WORK_ASSIGNED: 'RESOLVED' }
const label = value => value?.replaceAll('_', ' ').toLowerCase().replace(/^./, c => c.toUpperCase())

export default function AdminComplaints() {
  const [complaints, setComplaints] = useState([])
  const [projects, setProjects] = useState([])
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState('')
  const [success, setSuccess] = useState('')
  const [selections, setSelections] = useState({})
  const [busyId, setBusyId] = useState(null)
  const [notes, setNotes] = useState({})
  const [photos, setPhotos] = useState({})
  const [historyVersion, setHistoryVersion] = useState(0)
  const [correctionReasons, setCorrectionReasons] = useState({})

  const loadData = useCallback(async () => {
    setLoading(true)
    setError('')
    setSuccess('')
    try {
      const [complaintResponse, projectResponse] = await Promise.all([
        api.get('/api/complaints'),
        api.get('/api/complaints/linkable-projects'),
      ])
      setComplaints(complaintResponse.data)
      setProjects(projectResponse.data)
    } catch (requestError) {
      setError(apiErrorMessage(requestError, 'Complaints could not be loaded.'))
    } finally {
      setLoading(false)
    }
  }, [])

  useEffect(() => { loadData() }, [loadData])

  const projectById = new Map(projects.map(project => [project.id, project]))

  async function linkComplaint(complaintId) {
    const projectId = Number(selections[complaintId])
    if (!projectId) return
    setBusyId(complaintId); setError(''); setSuccess('')
    try {
      await api.patch(`/api/complaints/${complaintId}/project/${projectId}`)
      setSelections(current => ({ ...current, [complaintId]: '' }))
      await loadData()
      setSuccess(`Complaint #${complaintId} was linked successfully.`)
    } catch (requestError) {
      setError(apiErrorMessage(requestError, 'Complaint could not be linked.'))
    } finally {
      setBusyId(null)
    }
  }

  async function unlinkComplaint(complaintId) {
    setBusyId(complaintId); setError(''); setSuccess('')
    try {
      await api.delete(`/api/complaints/${complaintId}/project`)
      await loadData()
      setSuccess(`Complaint #${complaintId} was unlinked successfully.`)
    } catch (requestError) {
      setError(apiErrorMessage(requestError, 'Complaint could not be unlinked.'))
    } finally {
      setBusyId(null)
    }
  }

  async function correctWork(complaint) {
    const projectId = Number(selections[complaint.id])
    const reason = correctionReasons[complaint.id]?.trim()
    if (!projectId || !reason) { setError('Select replacement work and enter a reason.'); return }
    setBusyId(complaint.id); setError(''); setSuccess('')
    try {
      await api.put(`/api/complaints/${complaint.id}/project/${projectId}`, { reason })
      setSelections(current => ({ ...current, [complaint.id]: '' }))
      setCorrectionReasons(current => ({ ...current, [complaint.id]: '' }))
      await loadData(); setHistoryVersion(current => current + 1)
      setSuccess(`Work link corrected for complaint #${complaint.id}.`)
    } catch (requestError) { setError(apiErrorMessage(requestError, 'Work link could not be corrected.')) }
    finally { setBusyId(null) }
  }

  async function separateReport(id) {
    setBusyId(id); setError(''); setSuccess('')
    try { await api.post(`/api/complaints/${id}/separate`); await loadData(); setSuccess(`Report #${id} is now a separate issue.`) }
    catch (requestError) { setError(apiErrorMessage(requestError, 'Report could not be separated.')) }
    finally { setBusyId(null) }
  }

  async function updateComplaint(complaint) {
    const next = NEXT_STATUS[complaint.status]
    if (!next || !notes[complaint.id]?.trim()) { setError('Add an update note before changing the status.'); return }
    if (next === 'WORK_ASSIGNED' && !complaint.municipalProjectId) { setError('Link a work project before assigning work.'); return }
    if (next === 'RESOLVED' && !photos[complaint.id]) { setError('Add a resolution photo before marking this complaint resolved.'); return }
    const body = new FormData()
    body.append('status', next); body.append('note', notes[complaint.id].trim())
    if (photos[complaint.id]) body.append('image', photos[complaint.id])
    setBusyId(complaint.id); setError(''); setSuccess('')
    try {
      await api.post(`/api/complaints/${complaint.id}/updates`, body)
      setNotes(current => ({ ...current, [complaint.id]: '' }))
      setPhotos(current => ({ ...current, [complaint.id]: null }))
      await loadData(); setHistoryVersion(current => current + 1)
      setSuccess(`Complaint #${complaint.id} updated to ${label(next)}.`)
    } catch (requestError) { setError(apiErrorMessage(requestError, 'Complaint update failed.')) }
    finally { setBusyId(null) }
  }

  return (
    <div>
      <div className="page-header">
        <div className="page-header-left">
          <h1 className="t-page">Complaint management</h1>
          <span className="t-caption">Review reported issues and associate them with municipal work.</span>
        </div>
        <button className="btn btn-sm" onClick={loadData} disabled={loading}>Refresh</button>
      </div>

      <CreateIssueWork onCreated={async project => { await loadData(); setSuccess(`Work #${project.id} created. Eligible complaints were checked for automatic linking.`) }} />
      {success && <div className="complaint-message complaint-success" role="status">{success}</div>}
      {error ? (
        <div className="complaint-message complaint-error" role="alert">
          {error} <button className="btn btn-ghost btn-sm" onClick={loadData}>Retry</button>
        </div>
      ) : loading ? (
        <div className="panel"><div className="panel-body t-caption">Loading complaints...</div></div>
      ) : complaints.length === 0 ? (
        <div className="panel"><div className="panel-body t-caption">No complaints are available.</div></div>
      ) : (
        <div className="panel operational-table" style={{ overflowX: 'auto' }}>
          <table className="data-table">
            <thead><tr>
              <th>ID</th><th>Issue</th><th>Severity</th><th>Location</th>
              <th>Reported</th><th>Linked work</th><th>Action</th><th>Status and updates</th>
            </tr></thead>
            <tbody>
              {complaints.filter(complaint => !complaint.groupId || complaint.groupId === complaint.id).map(complaint => {
                const linked = projectById.get(complaint.municipalProjectId)
                const group = complaints.filter(item => (item.groupId || item.id) === (complaint.groupId || complaint.id))
                return (
                  <tr key={complaint.id}>
                    <td className="col-id">#{complaint.id}</td>
                    <td><div style={{ fontWeight: 500 }}>{complaintIssueTypeLabel(complaint.finalIssueType)}</div>
                      <div className="t-caption">{complaint.description}</div>
                      <div className="t-caption">Reported {complaint.reportCount || 1} time(s) by {complaint.citizenCount ?? 1} distinct citizen account(s) · issue #{complaint.groupId || complaint.id}</div>
                      <details><summary>View individual reports and photos</summary>{group.map(item => <div key={item.id} style={{ margin: '8px 0' }}>#{item.id} · {item.reportingUserName}<div>{item.description}</div>{item.id !== complaint.id && <div className="t-caption">Why grouped: same issue type and ward; {distanceMetres(complaint, item) == null ? 'distance unavailable' : `${Math.round(distanceMetres(complaint, item))} m apart`}; reported {new Date(item.createdAt).toLocaleString('en-IN')} (first: {new Date(complaint.createdAt).toLocaleString('en-IN')}). Rule: within 30 m and 30 days. This is not proof of the same problem.</div>}{item.imageUrl && <ComplaintPhoto url={item.imageUrl} />}{item.id !== complaint.id && <button type="button" className="btn btn-sm" disabled={busyId === item.id} onClick={() => separateReport(item.id)}>Separate report</button>}</div>)}</details></td>
                    <td>{label(complaint.finalSeverity)}</td>
                    <td>{complaint.locationAddress}</td>
                    <td>{complaint.createdAt ? new Date(complaint.createdAt).toLocaleString('en-IN') : '—'}</td>
                    <td>{linked ? (
                      <Link to={`/map?projectId=${linked.id}&wardId=${linked.wardId}`} className="linked-work-link">
                        {linked.projectName} (#{linked.id})
                      </Link>
                    ) : complaint.municipalProjectId ? (
                      <Link to={`/map?projectId=${complaint.municipalProjectId}`} className="linked-work-link">
                        Project #{complaint.municipalProjectId}
                      </Link>
                    ) : 'Unlinked'}{complaint.linkSource === 'AUTO' && <div className="t-caption">Automatically linked</div>}
                      {complaint.linkSource === 'MANUAL' && <div className="t-caption">Linked or corrected by a manager</div>}
                      <LinkHistory id={complaint.id} version={historyVersion} />
                    </td>
                    <td style={{ minWidth: 230 }}>
                      <div className="t-caption">Nearby matching reports are grouped automatically. A suitable work project of the matching type is linked automatically when found.</div>
                      {!complaint.municipalProjectId && (
                        <div style={{ display: 'flex', gap: 6 }}>
                          <select className="input input-sm" value={selections[complaint.id] || ''}
                            disabled={projects.length === 0 || busyId === complaint.id}
                            onChange={event => setSelections(current => ({
                              ...current, [complaint.id]: event.target.value
                            }))}>
                            <option value="">{projects.length === 0 ? 'No linkable work' : 'Select work'}</option>
                            {projects.filter(project => complaint.wardId && project.wardId === complaint.wardId).map(project => (
                              <option key={project.id} value={project.id}>
                                #{project.id} {project.projectName}
                              </option>
                            ))}
                          </select>
                          <button className="btn btn-primary btn-sm"
                            disabled={!selections[complaint.id] || busyId === complaint.id}
                            onClick={() => linkComplaint(complaint.id)}>
                            {busyId === complaint.id ? 'Linking...' : 'Link'}
                          </button>
                        </div>
                      )}
                      {complaint.municipalProjectId && (
                        <button className="btn btn-sm" disabled={busyId === complaint.id || ['WORK_ASSIGNED', 'RESOLVED'].includes(complaint.status)}
                          title={['WORK_ASSIGNED', 'RESOLVED'].includes(complaint.status) ? 'Use Correct work to keep assigned work linked.' : undefined}
                          onClick={() => unlinkComplaint(complaint.id)}>
                          {busyId === complaint.id ? 'Unlinking...' : 'Unlink'}
                        </button>
                      )}
                      {complaint.municipalProjectId && <details style={{ marginTop: 8 }}><summary>Correct work link</summary>
                        <label>Replacement work<select className="input input-sm" value={selections[complaint.id] || ''} onChange={event => setSelections(current => ({ ...current, [complaint.id]: event.target.value }))}>
                          <option value="">Select replacement work</option>{projects.filter(project => complaint.wardId && project.wardId === complaint.wardId && project.id !== complaint.municipalProjectId).map(project => <option key={project.id} value={project.id}>#{project.id} {project.projectName}</option>)}
                        </select></label>
                        <label>Reason for correction<textarea className="input" maxLength={1000} value={correctionReasons[complaint.id] || ''} onChange={event => setCorrectionReasons(current => ({ ...current, [complaint.id]: event.target.value }))} /></label>
                        <button type="button" className="btn btn-sm" disabled={busyId === complaint.id} onClick={() => correctWork(complaint)}>Save correction</button>
                      </details>}
                    </td>
                    <td style={{ minWidth: 250 }}>
                      <strong>{label(complaint.status)}</strong>
                      <details><summary>View updates</summary><ComplaintHistory complaintId={complaint.id} refreshKey={historyVersion} /></details>
                      {NEXT_STATUS[complaint.status] && <div style={{ display: 'grid', gap: 6, marginTop: 8 }}>
                        <label>Update note<textarea className="input" maxLength={2000} value={notes[complaint.id] || ''} onChange={event => setNotes(current => ({ ...current, [complaint.id]: event.target.value }))} /></label>
                        <label>{NEXT_STATUS[complaint.status] === 'RESOLVED' ? 'Resolution photo (required)' : 'Update photo (optional)'}<input type="file" accept="image/jpeg,image/png" onChange={event => setPhotos(current => ({ ...current, [complaint.id]: event.target.files?.[0] || null }))} /></label>
                        <button className="btn btn-sm" disabled={busyId === complaint.id} onClick={() => updateComplaint(complaint)}>Mark {label(NEXT_STATUS[complaint.status])}</button>
                      </div>}
                    </td>
                  </tr>
                )
              })}
            </tbody>
          </table>
        </div>
      )}
    </div>
  )
}
