-- Link visits to the plant trip they were recorded on
ALTER TABLE visits
  ADD COLUMN plant_trip_id BIGINT NULL AFTER helper_id,
  ADD KEY idx_visits_plant_trip (plant_trip_id),
  ADD CONSTRAINT fk_visits_plant_trip FOREIGN KEY (plant_trip_id) REFERENCES plant_trips(id);

-- Backfill: visit belongs to the helper trip whose window contains visit_at
UPDATE visits v
INNER JOIN plant_trips t
  ON t.helper_id = v.helper_id
 AND v.visit_at >= t.started_at
 AND (t.closed_at IS NULL OR v.visit_at <= t.closed_at)
SET v.plant_trip_id = t.id
WHERE v.plant_trip_id IS NULL
  AND v.helper_id IS NOT NULL;
