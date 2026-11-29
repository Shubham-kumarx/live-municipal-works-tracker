-- Back up and inspect the target schema first. Existing project types remain valid.
ALTER TABLE municipal_projects DROP CONSTRAINT IF EXISTS municipal_projects_project_type_check;
ALTER TABLE municipal_projects ADD CONSTRAINT municipal_projects_project_type_check CHECK (project_type IN (
  'ROAD_REPAIR', 'WASTE_COLLECTION', 'PARKING_ENFORCEMENT', 'TRAFFIC_SIGN_REPAIR',
  'DRAINAGE', 'FOOTPATH', 'STREET_LIGHTS', 'WATER_PIPELINE', 'SEWAGE',
  'PARK_DEVELOPMENT', 'BUILDING_CONSTRUCTION', 'BRIDGE', 'OTHER'
));
