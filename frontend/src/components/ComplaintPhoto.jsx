import { useEffect, useState } from 'react'
import api from '../api/axios'
export default function ComplaintPhoto({ url }) {
  const [src, setSrc] = useState('')
  const [failed, setFailed] = useState(false)
  useEffect(() => {
    let active = true, objectUrl
    api.get(url, { responseType: 'blob' }).then(({ data }) => { if (active) { objectUrl = URL.createObjectURL(data); setSrc(objectUrl) } })
      .catch(() => { if (active) setFailed(true) })
    return () => { active = false; if (objectUrl) URL.revokeObjectURL(objectUrl) }
  }, [url])
  return failed ? <span>Photo unavailable</span> : src ? <img src={src} alt="Reported issue photo" style={{ maxWidth: 160, maxHeight: 120, display: 'block' }} /> : <span>Loading photo…</span>
}
