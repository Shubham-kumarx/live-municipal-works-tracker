import { useEffect, useState } from 'react'
import api from '../api/axios'

export default function KnownPlacesSearch({ ward, onSelect }) {
  const [query, setQuery] = useState(''), [projects, setProjects] = useState([]), [error, setError] = useState(false)
  useEffect(() => {
    let active = true; setProjects([]); setError(false)
    if (!ward?.id) return undefined
    api.get(`/api/projects/ward/${ward.id}`).then(({ data }) => { if (active) setProjects(Array.isArray(data) ? data : []) }).catch(() => { if (active) setError(true) })
    return () => { active = false }
  }, [ward?.id])
  const text = query.trim().toLowerCase()
  const places = [
    ...(ward && Number.isFinite(ward.centerLatitude) && Number.isFinite(ward.centerLongitude) ? [{ id:'ward', name:`${ward.wardName} ward centre`, address: ward.city, latitude:ward.centerLatitude, longitude:ward.centerLongitude }] : []),
    ...projects.filter(p => Number.isFinite(p.latitude) && Number.isFinite(p.longitude)).map(p => ({ id:p.id, name:p.projectName, address:p.locationAddress, latitude:p.latitude, longitude:p.longitude })),
  ].filter(place => text && `${place.name} ${place.address || ''}`.toLowerCase().includes(text)).slice(0, 10)
  return <div className="complaint-form-wide">
    <label><span className="t-label">Search known places in selected ward</span><input className="input" value={query} onChange={event => setQuery(event.target.value)} placeholder="Search a saved project or ward centre" /></label>
    <div className="t-caption">Searches saved project names and locations only; it is not a complete street or landmark directory. Choosing a result sets an approximate pin, which you can move.</div>
    {!ward && <div className="t-caption">Select a ward first.</div>}
    {error && <div role="status">Known places could not be loaded; you can still place the pin manually.</div>}
    {text && ward && !places.length && !error && <div className="t-caption">No saved places match. Move the pin or enter coordinates manually.</div>}
    {places.length > 0 && <ul>{places.map(place => <li key={place.id}><button type="button" className="btn btn-sm" onClick={() => onSelect(place)}>{place.name} · {place.address}</button></li>)}</ul>}
  </div>
}
