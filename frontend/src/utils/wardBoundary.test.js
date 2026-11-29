import test from 'node:test'
import assert from 'node:assert/strict'
import { wardBoundaryPosition } from './wardBoundary.js'
const outer = [[0,0],[10,0],[10,10],[0,10],[0,0]], hole = [[4,4],[6,4],[6,6],[4,6],[4,4]]
const polygon = {type:'Polygon', coordinates:[outer,hole]}
test('checks polygon, holes and edge without claiming boundary provenance', () => {
  assert.equal(wardBoundaryPosition(polygon,2,2),'inside')
  assert.equal(wardBoundaryPosition(polygon,5,5),'outside')
  assert.equal(wardBoundaryPosition(polygon,0,2),'edge')
  assert.equal(wardBoundaryPosition(polygon,20,2),'outside')
})
test('missing or malformed boundary does not imply a ward match', () => {
  assert.equal(wardBoundaryPosition(null,2,2),'unknown')
  assert.equal(wardBoundaryPosition('{bad',2,2),'unknown')
  assert.equal(wardBoundaryPosition({type:'Polygon',coordinates:[[[0,0],[1,1]]]},2,2),'unknown')
})

test('supports supplied GeoJSON collections and rejects unclosed rings', () => {
  const collection = {type:'FeatureCollection',features:[{type:'Feature',geometry:polygon}]}
  assert.equal(wardBoundaryPosition(collection,2,2),'inside')
  assert.equal(wardBoundaryPosition({type:'Polygon',coordinates:[[[0,0],[2,0],[2,2],[0,2]]]},1,1),'unknown')
})
