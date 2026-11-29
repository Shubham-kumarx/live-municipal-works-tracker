import test from 'node:test'
import assert from 'node:assert/strict'
import { relatedReports, suggestedProjects } from './relatedReports.js'
const base = { id: 1, wardId: 1, latitude: 28.63, longitude: 77.27, finalIssueType: 'POTHOLE', createdAt: '2026-11-01T12:00:00' }
test('nearby reports require same ward, type, coordinates and a 30-day window', () => {
  const items = [{ ...base, id: 2, longitude: 77.2705 }, { ...base, id: 3, wardId: 2 }, { ...base, id: 4, latitude: null }, { ...base, id: 5, createdAt: '2026-01-01' }, { ...base, id: 6, finalIssueType: 'DAMAGED_SIGN' }]
  assert.deepEqual(relatedReports(base, items).map(x => x.item.id), [2])
})
test('work suggestions require a nearby active road repair in the issue ward', () => {
  const project = { id: 5, wardId: 1, latitude: 28.63, longitude: 77.2705, projectType: 'ROAD_REPAIR', status: 'IN_PROGRESS' }
  assert.equal(suggestedProjects(base, [project, { ...project, id: 6, wardId: 2 }, { ...project, id: 7, status: 'COMPLETED' }]).length, 1)
  assert.equal(suggestedProjects({ ...base, finalIssueType: 'DOMESTIC_TRASH' }, [project]).length, 0)
})

test('each supported issue suggests only its matching type of work', () => {
  for (const [issueType, projectType] of Object.entries({ POTHOLE:'ROAD_REPAIR', DOMESTIC_TRASH:'WASTE_COLLECTION', ILLEGAL_PARKING:'PARKING_ENFORCEMENT', DAMAGED_SIGN:'TRAFFIC_SIGN_REPAIR' })) {
    const item = { id: 10, wardId: 1, latitude: 28.63, longitude: 77.27, projectType, status: 'IN_PROGRESS' }
    assert.equal(suggestedProjects({ ...base, finalIssueType: issueType }, [item]).length, 1)
    assert.equal(suggestedProjects({ ...base, finalIssueType: issueType }, [{ ...item, projectType:'OTHER' }]).length, 0)
  }
})
