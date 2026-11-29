import { useCallback, useEffect, useRef, useState } from 'react'
import { Link } from 'react-router-dom'
import L from 'leaflet'
import 'leaflet/dist/leaflet.css'
import api from '../api/axios'
import ComplaintHistory from '../components/ComplaintHistory'
import KnownPlacesSearch from '../components/KnownPlacesSearch'
import { wardBoundaryPosition } from '../utils/wardBoundary'
import { apiErrorMessage } from '../api/errors'
import { COMPLAINT_ISSUE_TYPES, complaintIssueTypeLabel } from '../constants/complaintIssueTypes'

const MAX_IMAGE_BYTES = 10 * 1024 * 1024
const SEVERITIES = ['LOW', 'MEDIUM', 'HIGH', 'CRITICAL']
const label = value => value?.replaceAll('_', ' ').toLowerCase().replace(/^./, c => c.toUpperCase())

function LocationPicker({ latitude, longitude, onPick }) {
  const element = useRef(null)
  const mapRef = useRef(null)
  const markerRef = useRef(null)
  const [tileError, setTileError] = useState(false)
  const pickRef = useRef(onPick)
  pickRef.current = onPick
  useEffect(() => {
    const map = L.map(element.current).setView([28.6139, 77.2090], 11)
    L.tileLayer('https://{s}.tile.openstreetmap.org/{z}/{x}/{y}.png', {
      attribution: '© OpenStreetMap contributors', maxZoom: 19,
    }).on('tileerror', () => setTileError(true)).addTo(map)
    map.on('click', event => pickRef.current(event.latlng.lat, event.latlng.lng))
    mapRef.current = map
    return () => { map.remove(); mapRef.current = null; markerRef.current = null }
  }, [])
  useEffect(() => {
    if (!mapRef.current || latitude === '' || longitude === '') return
    const lat = Number(latitude), lng = Number(longitude)
    if (!Number.isFinite(lat) || !Number.isFinite(lng) || Math.abs(lat) > 90 || Math.abs(lng) > 180) return
    if (!markerRef.current) markerRef.current = L.circleMarker([lat, lng], { radius: 9, color: '#fff', weight: 2, fillColor: '#b45309', fillOpacity: 1 }).addTo(mapRef.current)
    else markerRef.current.setLatLng([lat, lng])
    mapRef.current.setView([lat, lng], 15)
  }, [latitude, longitude])
  return <><div ref={element} aria-label="Choose issue location on map" style={{ height: 280, width: '100%', marginTop: 8 }} />{tileError && <p role="status">Map background unavailable. You can enter coordinates below.</p>}</>
}

export default function Complaints() {
  const [complaints, setComplaints] = useState([])
  const [complaintsLoading, setComplaintsLoading] = useState(true)
  const [complaintsError, setComplaintsError] = useState('')
  const [image, setImage] = useState(null)
  const [previewUrl, setPreviewUrl] = useState('')
  const [error, setError] = useState('')
  const [analysis, setAnalysis] = useState(null)
  const [analyzing, setAnalyzing] = useState(false)
  const [predictionState, setPredictionState] = useState('MANUAL')
  const [finalIssueType, setFinalIssueType] = useState('')
  const [finalSeverity, setFinalSeverity] = useState('MEDIUM')
  const [description, setDescription] = useState('')
  const [locationAddress, setLocationAddress] = useState('')
  const [wards, setWards] = useState([])
  const [wardId, setWardId] = useState('')
  const [wardError, setWardError] = useState('')
  const [latitude, setLatitude] = useState('')
  const [longitude, setLongitude] = useState('')
  const [locationMessage, setLocationMessage] = useState('')
  const [locating, setLocating] = useState(false)
  const locationRequest = useRef(0)
  const [submitting, setSubmitting] = useState(false)
  const [submittedId, setSubmittedId] = useState(null)
  const fileInput = useRef(null)
  const successRef = useRef(null)

  const loadComplaints = useCallback(async () => {
    setComplaintsLoading(true)
    setComplaintsError('')
    try {
      const { data } = await api.get('/api/complaints/my')
      setComplaints(Array.isArray(data) ? data : [])
    } catch (requestError) {
      setComplaintsError(apiErrorMessage(requestError, 'Your complaints could not be loaded.'))
    } finally {
      setComplaintsLoading(false)
    }
  }, [])

  useEffect(() => { loadComplaints() }, [loadComplaints])
  useEffect(() => { let active = true; api.get('/api/wards').then(({ data }) => { if (active) setWards(Array.isArray(data) ? data : []) }).catch(() => { if (active) setWardError('Wards could not be loaded. Refresh the page to try again.') }); return () => { active = false } }, [])
  useEffect(() => { if (submittedId) successRef.current?.scrollIntoView({ block: 'center', behavior: 'smooth' }) }, [submittedId])
  useEffect(() => () => { locationRequest.current++ }, [])

  useEffect(() => {
    if (!image) {
      setPreviewUrl('')
      return undefined
    }
    const url = URL.createObjectURL(image)
    setPreviewUrl(url)
    return () => URL.revokeObjectURL(url)
  }, [image])

  function detectLocation() {
    const request = ++locationRequest.current
    if (!navigator.geolocation) {
      setLocationMessage('Location is unavailable in this browser. Enter coordinates manually to show this complaint on the map.')
      return
    }
    setLocating(true)
    setLocationMessage('Detecting your current location…')
    navigator.geolocation.getCurrentPosition(position => {
      if (request !== locationRequest.current) return
      setLatitude(String(position.coords.latitude))
      setLongitude(String(position.coords.longitude))
      setLocating(false)
      const accuracy = Number.isFinite(position.coords.accuracy) ? ` (estimated accuracy: ${Math.round(position.coords.accuracy)} m)` : ''
      setLocationMessage(`Device location detected${accuracy}. It can be inaccurate; click the map to correct the pin.`)
    }, error => {
      if (request !== locationRequest.current) return
      setLocating(false)
      setLocationMessage(error.code === 1
        ? 'Location permission was denied. Allow it and retry, or enter coordinates manually to show the complaint on the map.'
        : 'Location could not be detected. Retry or enter coordinates manually to show the complaint on the map.')
    }, { enableHighAccuracy: true, timeout: 15000, maximumAge: 0 })
  }

  function selectImage(event) {
    const file = event.target.files?.[0]
    setError('')
    setSubmittedId(null)
    setAnalysis(null)
    setPredictionState('MANUAL')
    setFinalIssueType('')
    if (!file) {
      locationRequest.current++
      setLocating(false)
      setImage(null)
      return
    }
    if (file.size === 0) {
      setError('Choose a non-empty image file.')
      event.target.value = ''
      setImage(null)
      return
    }
    if (!['image/jpeg', 'image/png'].includes(file.type)) {
      setError('Choose a JPEG or PNG image.')
      event.target.value = ''
      setImage(null)
      return
    }
    if (file.size > MAX_IMAGE_BYTES) {
      setError('Image must not exceed 10 MB.')
      event.target.value = ''
      setImage(null)
      return
    }
    setImage(file)
    setLatitude('')
    setLongitude('')
    detectLocation()
  }

  async function analyzeImage() {
    if (!image) {
      setError('Select an image before requesting analysis.')
      return
    }
    setAnalyzing(true)
    setError('')
    const body = new FormData()
    body.append('image', image)
    try {
      const { data } = await api.post('/api/complaints/analyze', body)
      setAnalysis(data)
      if (data.issueType) {
        setFinalIssueType(data.issueType)
        setFinalSeverity(data.suggestedSeverity)
        setPredictionState('CONFIRMED')
      } else {
        setFinalIssueType('')
        setFinalSeverity('MEDIUM')
        setPredictionState('EDITED')
      }
    } catch (requestError) {
      setAnalysis(null)
      setPredictionState('MANUAL')
      setError(apiErrorMessage(requestError,
        'AI analysis is unavailable. You can classify and submit the issue manually.'))
    } finally {
      setAnalyzing(false)
    }
  }

  function choosePredictionState(nextState) {
    setPredictionState(nextState)
    if (nextState === 'CONFIRMED' && analysis?.issueType) {
      setFinalIssueType(analysis.issueType)
      setFinalSeverity(analysis.suggestedSeverity)
    }
    if (nextState === 'REJECTED') {
      setFinalIssueType('')
      setFinalSeverity('MEDIUM')
    }
    if (nextState === 'MANUAL') setAnalysis(null)
  }

  async function submitComplaint() {
    setError('')
    setSubmittedId(null)
    if (!image || !description.trim() || !locationAddress.trim() || !wardId) {
      setError('Add an image, description, location, and issue ward before submitting.')
      return
    }
    if (description.trim().length > 2000 || locationAddress.trim().length > 255) {
      setError('Description or location exceeds the allowed length.')
      return
    }
    const hasCoordinates = latitude.trim() !== '' || longitude.trim() !== ''
    const lat = Number(latitude), lng = Number(longitude)
    if (hasCoordinates && (latitude.trim() === '' || longitude.trim() === '' || !Number.isFinite(lat) || !Number.isFinite(lng) || lat < -90 || lat > 90 || lng < -180 || lng > 180)) {
      setError('Enter valid latitude and longitude together, or leave both blank.')
      return
    }
    const aiFields = analysis ? {
      aiPredictedIssueType: analysis.candidateIssueType,
      aiConfidence: analysis.confidence,
      aiConfidenceLevel: analysis.confidenceLevel,
      aiSuggestedSeverity: analysis.suggestedSeverity,
    } : {
      aiPredictedIssueType: null,
      aiConfidence: null,
      aiConfidenceLevel: null,
      aiSuggestedSeverity: null,
    }
    const complaint = {
      description: description.trim(),
      locationAddress: locationAddress.trim(),
      latitude: hasCoordinates ? lat : null,
      longitude: hasCoordinates ? lng : null,
      ...aiFields,
      finalIssueType,
      finalSeverity,
      predictionState: analysis ? predictionState : 'MANUAL',
    }
    const body = new FormData()
    body.append('complaint', new Blob([JSON.stringify(complaint)], { type: 'application/json' }))
    body.append('image', image)
    body.append('wardId', wardId)
    setSubmitting(true)
    try {
      const { data } = await api.post('/api/complaints', body)
      setSubmittedId({ id: data.id, groupId: data.groupId || data.id, reportCount: data.reportCount || 1, citizenCount: data.citizenCount ?? 1, mapped: data.latitude != null && data.longitude != null })
      await loadComplaints()
      setImage(null)
      setAnalysis(null)
      setPredictionState('MANUAL')
      setFinalIssueType('')
      setFinalSeverity('MEDIUM')
      setDescription('')
      setLocationAddress('')
      setWardId('')
      setLatitude('')
      setLongitude('')
      setLocationMessage('')
      locationRequest.current++
      setLocating(false)
      if (fileInput.current) fileInput.current.value = ''
    } catch (requestError) {
      setError(apiErrorMessage(requestError, 'Complaint could not be submitted. Try again.'))
    } finally {
      setSubmitting(false)
    }
  }

  function handlePreviewError() {
    setError('The selected image could not be previewed. Choose another JPEG or PNG image.')
    setImage(null)
    setAnalysis(null)
    if (fileInput.current) fileInput.current.value = ''
  }

  const selectedWard = wards.find(ward => String(ward.id) === wardId)
  const boundaryPosition = wardBoundaryPosition(selectedWard?.boundaryGeoJson, latitude, longitude)
  const canSubmit = image && finalIssueType && description.trim() && locationAddress.trim() && wardId
    && !submitting && !analyzing && !locating

  return (
    <div className="complaint-page">
      <div className="page-header">
        <div className="page-header-left">
          <h1 className="t-page">My Complaints</h1>
          <div className="t-caption">Review issues reported from your account or report another municipal issue.</div>
        </div>
        <button type="button" className="btn btn-sm" onClick={loadComplaints}
          disabled={complaintsLoading}>Refresh</button>
      </div>

      {complaintsLoading ? (
        <div className="panel"><div className="panel-body t-caption">Loading your complaints...</div></div>
      ) : complaintsError ? (
        <div className="complaint-message complaint-error" role="alert">
          {complaintsError} <button type="button" className="btn btn-ghost btn-sm"
            onClick={loadComplaints}>Retry</button>
        </div>
      ) : complaints.length === 0 ? (
        <div className="panel"><div className="panel-body t-caption">No complaints reported yet.</div></div>
      ) : (
        <div className="panel operational-table" style={{ overflowX: 'auto' }}>
          <table className="data-table">
            <thead><tr>
              <th>ID</th><th>Issue</th><th>Severity</th><th>Status</th><th>Location</th><th>Reported</th>
            </tr></thead>
            <tbody>
              {complaints.map(complaint => (
                <tr key={complaint.id}>
                  <td className="col-id">#{complaint.id}</td>
                  <td>
                    <div style={{ fontWeight: 500 }}>{complaintIssueTypeLabel(complaint.finalIssueType)}</div>
                    <div className="t-caption">{complaint.description}</div>
                    <div className="t-caption">Issue #{complaint.groupId || complaint.id} · {complaint.reportCount || 1} report(s) from {complaint.citizenCount ?? 1} citizen account(s)</div>
                  </td>
                  <td>{label(complaint.finalSeverity)}</td>
                  <td>{label(complaint.status)}<details><summary>View updates</summary><ComplaintHistory complaintId={complaint.id} /></details></td>
                  <td>{complaint.locationAddress}{Number.isFinite(complaint.latitude) && Number.isFinite(complaint.longitude) && <> · <Link to={`/map?complaintId=${complaint.id}`}>View on map</Link></>}</td>
                  <td>{complaint.createdAt
                    ? new Date(complaint.createdAt).toLocaleString('en-IN') : '—'}</td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}

      <div className="page-header">
        <div className="page-header-left">
          <h2 className="t-heading">Report a municipal issue</h2>
          <div className="t-caption">Upload a clear photo, review any AI-assisted suggestion, and confirm the final details.</div>
        </div>
      </div>

      <div className="panel complaint-panel">
        <div className="panel-header">
          <span className="t-strong">Issue photo</span>
          <span className="t-caption">JPEG or PNG · maximum 10 MB</span>
        </div>
        <div className="panel-body">
          <label className="complaint-upload">
            <input ref={fileInput} type="file" accept="image/jpeg,image/png" onChange={selectImage}
              disabled={analyzing || submitting} />
            {previewUrl ? (
              <img src={previewUrl} alt="Selected municipal issue" onError={handlePreviewError} />
            ) : (
              <span>Select a photo of the issue</span>
            )}
          </label>
          {image && (
            <div className="complaint-file-row">
              <span className="t-caption">{image.name} · {(image.size / 1024 / 1024).toFixed(2)} MB</span>
              <button type="button" className="btn btn-ghost btn-sm" onClick={() => {
                locationRequest.current++; setLocating(false); setImage(null); setAnalysis(null); setPredictionState('MANUAL')
                if (fileInput.current) fileInput.current.value = ''
              }}>Remove</button>
            </div>
          )}
          {error && <div className="complaint-message complaint-error" role="alert">{error}</div>}
          <div className="complaint-actions">
            <button type="button" className="btn btn-primary" disabled={!image || analyzing} onClick={analyzeImage}>
              {analyzing ? 'Analyzing…' : 'Analyze image'}
            </button>
            <button type="button" className="btn" onClick={() => choosePredictionState('MANUAL')}>
              Classify manually
            </button>
          </div>
        </div>
      </div>

      {analysis && (
        <div className="panel complaint-panel">
          <div className="panel-header">
            <span className="t-strong">AI-assisted suggestion</span>
            <span className={`badge ${analysis.confidenceLevel === 'HIGH' ? 'badge-done' : analysis.confidenceLevel === 'MEDIUM' ? 'badge-pend' : 'badge-late'}`}>
              {analysis.confidenceLevel} confidence
            </span>
          </div>
          <div className="panel-body">
            <div className="complaint-prediction-grid">
              <div><div className="t-label">Detected type</div><div className="t-strong">{complaintIssueTypeLabel(analysis.candidateIssueType)}</div></div>
              <div><div className="t-label">Relative model score</div><div className="t-strong">{(analysis.confidence * 100).toFixed(1)}%</div></div>
              <div><div className="t-label">Category</div><div className="t-strong">{label(analysis.category)}</div></div>
              <div><div className="t-label">Suggested severity</div><div className="t-strong">{label(analysis.suggestedSeverity)}</div></div>
            </div>
            <div className="complaint-message complaint-ai-note">
              {analysis.confidenceLevel === 'HIGH'
                ? 'High confidence prediction. Confirm or edit it before submitting.'
                : analysis.confidenceLevel === 'MEDIUM'
                  ? 'Possible prediction — please verify the issue and severity before submitting.'
                  : 'Unable to confidently identify the issue. Select the correct issue and severity manually.'}
            </div>
            <div className="complaint-actions">
              <button type="button" className="btn btn-primary" disabled={!analysis.issueType}
                onClick={() => choosePredictionState('CONFIRMED')}>Confirm suggestion</button>
              <button type="button" className="btn" onClick={() => choosePredictionState('EDITED')}>Edit classification</button>
              <button type="button" className="btn" onClick={() => choosePredictionState('REJECTED')}>Reject suggestion</button>
              <button type="button" className="btn btn-ghost" onClick={() => choosePredictionState('MANUAL')}>Remove AI result</button>
            </div>
          </div>
        </div>
      )}

      <div className="panel complaint-panel">
        <div className="panel-header">
          <span className="t-strong">Confirmed classification</span>
          <span className="t-caption">{label(predictionState)}</span>
        </div>
        <div className="panel-body complaint-form-grid">
          <label className="complaint-form-wide">
            <span className="t-label">Description</span>
            <textarea className="input complaint-textarea" maxLength={2000} required value={description}
              onChange={event => setDescription(event.target.value)}
              placeholder="Describe what is visible and how it affects the area" />
          </label>
          <label className="complaint-form-wide">
            <span className="t-label">Location</span>
            <input className="input" maxLength={255} required value={locationAddress}
              onChange={event => setLocationAddress(event.target.value)}
              placeholder="Street, landmark, or nearby address" />
          </label>
          <label className="complaint-form-wide">
            <span className="t-label">Ward where the issue is located</span>
            <select className="input" value={wardId} onChange={event => setWardId(event.target.value)} required>
              <option value="">Select the issue ward</option>
              {wards.map(ward => <option key={ward.id} value={ward.id}>{ward.wardName} ({ward.wardNumber}, {ward.city})</option>)}
            </select>
            <span className="t-caption">Choose the correct ward; the map pin does not determine ward boundaries automatically. {wardError}</span>
          </label>
          <KnownPlacesSearch ward={selectedWard} onSelect={place => {
            locationRequest.current++; setLocating(false); setLatitude(String(place.latitude)); setLongitude(String(place.longitude))
            setLocationMessage('Known place selected. Adjust the pin to the exact issue location.')
          }} />
          <div className="complaint-form-wide">
            <button type="button" className="btn btn-sm" onClick={detectLocation} disabled={locating}>
              {locating ? 'Detecting location…' : 'Use current location'}
            </button>
            <div className="t-caption" role="status">{locationMessage || 'Location is requested when you select a photo. Add coordinates to show the complaint on the map.'}</div>
          </div>
          <div className="complaint-form-wide">
            <div className="t-caption">Click the map at the issue location to set or correct the pin. Zoom and drag to find the street.</div>
            {selectedWard && <div className="t-caption" role="status">{boundaryPosition === 'unknown' ? 'No usable boundary is available for this selected ward. Verify the ward manually.' : boundaryPosition === 'edge' ? 'The pin is on the supplied ward boundary. Verify the ward manually.' : boundaryPosition === 'inside' ? 'The pin is inside the supplied ward boundary. Boundary source has not been verified.' : 'The pin is outside the supplied ward boundary. Check the pin and ward; boundary source has not been verified.'}</div>}
            <LocationPicker latitude={latitude} longitude={longitude} onPick={(lat, lng) => {
              locationRequest.current++; setLocating(false); setLatitude(String(lat)); setLongitude(String(lng))
              setLocationMessage('Location selected on the map. Check that the pin is at the issue.')
            }} />
          </div>
          <label>
            <span className="t-label">Latitude</span>
            <input className="input" type="number" step="any" min="-90" max="90" value={latitude}
              onChange={event => { locationRequest.current++; setLocating(false); setLocationMessage('Coordinates entered manually. Check they match the issue location.'); setLatitude(event.target.value) }} placeholder="e.g. 28.7041" />
          </label>
          <label>
            <span className="t-label">Longitude</span>
            <input className="input" type="number" step="any" min="-180" max="180" value={longitude}
              onChange={event => { locationRequest.current++; setLocating(false); setLocationMessage('Coordinates entered manually. Check they match the issue location.'); setLongitude(event.target.value) }} placeholder="e.g. 77.1025" />
          </label>
          <label>
            <span className="t-label">Issue type</span>
            <select className="input" value={finalIssueType} onChange={event => {
              setFinalIssueType(event.target.value)
              if (analysis && predictionState !== 'REJECTED') setPredictionState('EDITED')
            }}>
              <option value="">Select issue type</option>
              {COMPLAINT_ISSUE_TYPES.map(type => (
                <option key={type} value={type}>{complaintIssueTypeLabel(type)}</option>
              ))}
            </select>
          </label>
          <label>
            <span className="t-label">Severity</span>
            <select className="input" value={finalSeverity} onChange={event => {
              setFinalSeverity(event.target.value)
              if (analysis && predictionState !== 'REJECTED') setPredictionState('EDITED')
            }}>
              {SEVERITIES.map(severity => <option key={severity} value={severity}>{label(severity)}</option>)}
            </select>
          </label>
          {submittedId && <div ref={successRef} className="complaint-form-wide complaint-message complaint-success" role="status">
            Complaint #{submittedId.id} submitted successfully. Issue #{submittedId.groupId} has {submittedId.reportCount} report(s) from {submittedId.citizenCount} citizen account(s). {submittedId.mapped ? <Link to={`/map?complaintId=${submittedId.id}`}>View on map</Link> : 'No coordinates were supplied, so it cannot appear on the map.'}
          </div>}
          <div className="complaint-form-wide complaint-submit-row">
            <span className="t-caption">Your confirmed values are saved separately from the AI suggestion.</span>
            <button type="button" className="btn btn-primary" disabled={!canSubmit} onClick={submitComplaint}>
              {submitting ? 'Submitting…' : 'Submit complaint'}
            </button>
          </div>
        </div>
      </div>
    </div>
  )
}
