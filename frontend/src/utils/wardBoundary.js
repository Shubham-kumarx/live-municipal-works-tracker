// Boundary data is supplied by the ward operator; this check does not establish its provenance.
function ringPosition(ring, x, y) {
  if (!Array.isArray(ring) || ring.length < 4 || ring.some(p => !Array.isArray(p) || !Number.isFinite(p[0]) || !Number.isFinite(p[1]) || Math.abs(p[0]) > 180 || Math.abs(p[1]) > 90)) return null
  if (ring[0][0] !== ring[ring.length-1][0] || ring[0][1] !== ring[ring.length-1][1]) return null
  let inside = false
  for (let i = 0, j = ring.length - 1; i < ring.length; j = i++) {
    const [xi, yi] = ring[i], [xj, yj] = ring[j]
    const cross = (x - xi) * (yj - yi) - (y - yi) * (xj - xi)
    if (Math.abs(cross) < 1e-10 && x >= Math.min(xi,xj)-1e-10 && x <= Math.max(xi,xj)+1e-10 && y >= Math.min(yi,yj)-1e-10 && y <= Math.max(yi,yj)+1e-10) return 'edge'
    if ((yi > y) !== (yj > y) && x < (xj - xi) * (y - yi) / (yj - yi) + xi) inside = !inside
  }
  return inside ? 'inside' : 'outside'
}
function polygonPosition(rings, x, y) {
  if (!Array.isArray(rings) || !rings.length) return null
  const positions = rings.map(ring => ringPosition(ring,x,y))
  if (positions.includes(null)) return null
  if (positions.includes('edge')) return 'edge'
  return positions[0] === 'inside' && positions.slice(1).every(value => value === 'outside') ? 'inside' : 'outside'
}
export function wardBoundaryPosition(raw, latitude, longitude) {
  if (!raw || latitude === '' || longitude === '') return 'unknown'
  const lat=Number(latitude), lon=Number(longitude)
  if (!Number.isFinite(lat) || !Number.isFinite(lon) || Math.abs(lat)>90 || Math.abs(lon)>180) return 'unknown'
  try {
    const input = typeof raw === 'string' ? JSON.parse(raw) : raw
    const geometries = input?.type === 'FeatureCollection' ? input.features?.map(feature => feature?.geometry) : [input?.type === 'Feature' ? input.geometry : input]
    if (!Array.isArray(geometries) || !geometries.length) return 'unknown'
    const positions = []
    for (const geo of geometries) {
      if (!geo) return 'unknown'
      const polygons = geo.type === 'Polygon' ? [geo.coordinates] : geo.type === 'MultiPolygon' ? geo.coordinates : null
      if (!Array.isArray(polygons) || !polygons.length) return 'unknown'
      for (const polygon of polygons) positions.push(polygonPosition(polygon,lon,lat))
    }
    if (positions.includes(null)) return 'unknown'
    if (positions.includes('edge')) return 'edge'
    return positions.includes('inside') ? 'inside' : 'outside'
  } catch { return 'unknown' }
}
