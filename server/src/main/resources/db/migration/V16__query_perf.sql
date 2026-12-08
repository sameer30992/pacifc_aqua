-- Extra covering indexes for hot list / dashboard paths.

-- Pending outstanding rollups (balance <> 0 only)
CREATE INDEX idx_visits_status_balance ON visits (status, balance);

-- Month window aggregates / default order desk window
CREATE INDEX idx_orders_status_scheduled ON orders (status, scheduled_at);

-- Plant trip date window
CREATE INDEX idx_plant_trips_started_status ON plant_trips (started_at, status);

-- Visit helper filter on lists
CREATE INDEX idx_visits_helper_status_at ON visits (helper_id, status, visit_at);
