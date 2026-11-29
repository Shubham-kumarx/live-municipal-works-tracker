const validCoordinates = item => Number.isFinite(item.latitude) && Number.isFinite(item.longitude)
  && Math.abs(item.latitude) <= 90 && Math.abs(item.longitude) <= 180

export function distanceMetres(a, b) {
  if (!validCoordinates(a) || !validCoordinates(b)) return null
  const radians = degrees => degrees * Math.PI / 180
  const dLat = radians(b.latitude - a.latitude), dLon = radians(b.longitude - a.longitude)
  const x = Math.sin(dLat / 2) ** 2 + Math.cos(radians(a.latitude)) * Math.cos(radians(b.latitude)) * Math.sin(dLon / 2) ** 2
  return 6371000 * 2 * Math.atan2(Math.sqrt(x), Math.sqrt(Math.max(0, 1 - x)))
}

export function relatedReports(target, complaints) {
  const time = Date.parse(target.createdAt)
  if (!target.wardId || !Number.isFinite(time)) return []
  return complaints.filter(item => item.id !== target.id && item.wardId === target.wardId && item.finalIssueType === target.finalIssueType)
    .map(item => ({ item, distance: distanceMetres(target, item), age: Math.abs(Date.parse(item.createdAt) - time) }))
    .filter(x => x.distance !== null && x.distance <= 200 && Number.isFinite(x.age) && x.age <= 30 * 86400000)
    .sort((a, b) => a.distance - b.distance).slice(0, 5)
}

export function suggestedProjects(target, projects) {
  const types = { POTHOLE: 'ROAD_REPAIR', DOMESTIC_TRASH: 'WASTE_COLLECTION', ILLEGAL_PARKING: 'PARKING_ENFORCEMENT', DAMAGED_SIGN: 'TRAFFIC_SIGN_REPAIR' }
  const matchingType = types[target.finalIssueType]
  if (!target.wardId || !matchingType) return []
  return projects.filter(project => project.wardId === target.wardId && project.projectType === matchingType
    && ['SANCTIONED', 'IN_PROGRESS', 'DELAYED'].includes(project.status))
    .map(item => ({ item, distance: distanceMetres(target, item) }))
    .filter(x => x.distance !== null && x.distance <= 1000)
    .sort((a, b) => a.distance - b.distance).slice(0, 5)
}
