-- Hot-path indexes for dashboard / visits / orders / rolling crew lookups.

-- ACTIVE visits in a date window (dashboard KPIs, lists)
CREATE INDEX idx_visits_status_at ON visits (status, visit_at);

-- Outstanding balance rollups by customer
CREATE INDEX idx_visits_customer_status_balance ON visits (customer_id, status, balance);

-- Helper order inbox
CREATE INDEX idx_orders_helper_status_sched ON orders (helper_id, status, scheduled_at);

-- Rolling crew resolution by user + day
CREATE INDEX idx_rolling_crew_driver_day ON rolling_crew (driver_user_id, effective_date);
CREATE INDEX idx_rolling_crew_helper_day ON rolling_crew (helper_user_id, effective_date);

-- Visit lines by visit (list/detail hydration)
CREATE INDEX idx_visit_lines_visit ON visit_lines (visit_id);

-- Plant trip lines by trip
CREATE INDEX idx_plant_trip_lines_trip ON plant_trip_lines (trip_id);
