-- V1__init_operational_schema.sql
-- PulseRoute AI Operational Core Schema across all 19 Business Domain Modules

CREATE TABLE app_users (
    id BIGSERIAL PRIMARY KEY,
    username VARCHAR(64) NOT NULL UNIQUE,
    password_hash VARCHAR(255) NOT NULL,
    full_name_en VARCHAR(128) NOT NULL,
    full_name_fa VARCHAR(128) NOT NULL,
    role VARCHAR(40) NOT NULL,
    warehouse_scope VARCHAR(32),
    active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE warehouses (
    id BIGSERIAL PRIMARY KEY,
    code VARCHAR(32) NOT NULL UNIQUE,
    name_en VARCHAR(128) NOT NULL,
    name_fa VARCHAR(128) NOT NULL,
    city_en VARCHAR(64) NOT NULL,
    city_fa VARCHAR(64) NOT NULL,
    warehouse_type VARCHAR(32) NOT NULL, -- CENTRAL_DC | REGIONAL_WAREHOUSE
    latitude DOUBLE PRECISION NOT NULL,
    longitude DOUBLE PRECISION NOT NULL,
    capacity_cartons INTEGER NOT NULL CHECK (capacity_cartons > 0),
    operating_cost_per_carton_toman BIGINT NOT NULL DEFAULT 0,
    active BOOLEAN NOT NULL DEFAULT TRUE,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE product_categories (
    id BIGSERIAL PRIMARY KEY,
    code VARCHAR(32) NOT NULL UNIQUE,
    name_en VARCHAR(128) NOT NULL,
    name_fa VARCHAR(128) NOT NULL,
    perishable BOOLEAN NOT NULL DEFAULT FALSE,
    shelf_life_days INTEGER NOT NULL DEFAULT 365,
    cold_chain_required BOOLEAN NOT NULL DEFAULT FALSE
);

CREATE TABLE products (
    id BIGSERIAL PRIMARY KEY,
    sku VARCHAR(32) NOT NULL UNIQUE,
    name_en VARCHAR(160) NOT NULL,
    name_fa VARCHAR(160) NOT NULL,
    category_code VARCHAR(32) NOT NULL REFERENCES product_categories(code),
    unit_price_toman BIGINT NOT NULL CHECK (unit_price_toman >= 0),
    unit_cost_toman BIGINT NOT NULL CHECK (unit_cost_toman >= 0),
    units_per_carton INTEGER NOT NULL DEFAULT 12,
    weight_kg_per_carton DOUBLE PRECISION NOT NULL DEFAULT 6.0,
    promo_active BOOLEAN NOT NULL DEFAULT FALSE,
    promo_discount_pct DOUBLE PRECISION NOT NULL DEFAULT 0.0,
    active BOOLEAN NOT NULL DEFAULT TRUE
);

CREATE TABLE retail_customers (
    id BIGSERIAL PRIMARY KEY,
    customer_code VARCHAR(32) NOT NULL UNIQUE,
    name_en VARCHAR(160) NOT NULL,
    name_fa VARCHAR(160) NOT NULL,
    city_en VARCHAR(64) NOT NULL,
    assigned_warehouse_code VARCHAR(32) NOT NULL REFERENCES warehouses(code),
    tier VARCHAR(24) NOT NULL, -- HYPERMARKET | SUPERMARKET | REGIONAL_CHAIN | CONVENIENCE
    latitude DOUBLE PRECISION NOT NULL,
    longitude DOUBLE PRECISION NOT NULL
);

CREATE TABLE inventory_items (
    id BIGSERIAL PRIMARY KEY,
    warehouse_code VARCHAR(32) NOT NULL REFERENCES warehouses(code),
    product_sku VARCHAR(32) NOT NULL REFERENCES products(sku),
    on_hand_cartons INTEGER NOT NULL CHECK (on_hand_cartons >= 0),
    reserved_cartons INTEGER NOT NULL DEFAULT 0 CHECK (reserved_cartons >= 0),
    inbound_cartons INTEGER NOT NULL DEFAULT 0 CHECK (inbound_cartons >= 0),
    safety_stock_cartons INTEGER NOT NULL DEFAULT 0 CHECK (safety_stock_cartons >= 0),
    reorder_point_cartons INTEGER NOT NULL DEFAULT 0,
    replenishment_lead_time_days DOUBLE PRECISION NOT NULL DEFAULT 2.0,
    nearest_expiry_date DATE,
    version BIGINT NOT NULL DEFAULT 0,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    UNIQUE (warehouse_code, product_sku),
    CHECK (reserved_cartons <= on_hand_cartons)
);

CREATE TABLE inventory_reservations (
    id BIGSERIAL PRIMARY KEY,
    reservation_code VARCHAR(64) NOT NULL UNIQUE,
    recommendation_id BIGINT,
    warehouse_code VARCHAR(32) NOT NULL REFERENCES warehouses(code),
    product_sku VARCHAR(32) NOT NULL REFERENCES products(sku),
    reserved_cartons INTEGER NOT NULL CHECK (reserved_cartons > 0),
    status VARCHAR(24) NOT NULL, -- ACTIVE | CONSUMED | RELEASED
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    resolved_at TIMESTAMPTZ
);

CREATE TABLE inventory_movements (
    id BIGSERIAL PRIMARY KEY,
    movement_code VARCHAR(64) NOT NULL UNIQUE,
    warehouse_code VARCHAR(32) NOT NULL REFERENCES warehouses(code),
    product_sku VARCHAR(32) NOT NULL REFERENCES products(sku),
    movement_type VARCHAR(32) NOT NULL, -- INBOUND_REPLENISHMENT | OUTBOUND_SALE | TRANSFER_OUT | TRANSFER_IN | ADJUSTMENT
    delta_cartons INTEGER NOT NULL,
    balance_after_cartons INTEGER NOT NULL CHECK (balance_after_cartons >= 0),
    reference_code VARCHAR(64),
    occurred_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE customer_orders (
    id BIGSERIAL PRIMARY KEY,
    order_number VARCHAR(64) NOT NULL UNIQUE,
    customer_code VARCHAR(32) NOT NULL REFERENCES retail_customers(customer_code),
    warehouse_code VARCHAR(32) NOT NULL REFERENCES warehouses(code),
    product_sku VARCHAR(32) NOT NULL REFERENCES products(sku),
    ordered_cartons INTEGER NOT NULL CHECK (ordered_cartons > 0),
    fulfilled_cartons INTEGER NOT NULL CHECK (fulfilled_cartons >= 0),
    stockout_shortfall_cartons INTEGER NOT NULL DEFAULT 0,
    total_amount_toman BIGINT NOT NULL CHECK (total_amount_toman >= 0),
    status VARCHAR(24) NOT NULL, -- PENDING | FULFILLED | PARTIAL | STOCKOUT
    promo_applied BOOLEAN NOT NULL DEFAULT FALSE,
    order_date DATE NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE fleet_vehicles (
    id BIGSERIAL PRIMARY KEY,
    vehicle_code VARCHAR(32) NOT NULL UNIQUE,
    plate_number VARCHAR(32) NOT NULL,
    vehicle_type VARCHAR(32) NOT NULL, -- HEAVY_TRUCK | MEDIUM_TRUCK | REFRIGERATED_TRUCK | VAN
    home_warehouse_code VARCHAR(32) NOT NULL REFERENCES warehouses(code),
    current_warehouse_code VARCHAR(32) NOT NULL REFERENCES warehouses(code),
    capacity_cartons INTEGER NOT NULL CHECK (capacity_cartons > 0),
    cold_chain_capable BOOLEAN NOT NULL DEFAULT FALSE,
    fixed_dispatch_cost_toman BIGINT NOT NULL,
    cost_per_km_toman BIGINT NOT NULL,
    status VARCHAR(24) NOT NULL, -- AVAILABLE | IN_TRANSIT | MAINTENANCE
    utilization_pct DOUBLE PRECISION NOT NULL DEFAULT 0.0
);

CREATE TABLE shipments (
    id BIGSERIAL PRIMARY KEY,
    shipment_code VARCHAR(64) NOT NULL UNIQUE,
    shipment_type VARCHAR(32) NOT NULL, -- INTER_WAREHOUSE_TRANSFER | CUSTOMER_DELIVERY
    source_warehouse_code VARCHAR(32) NOT NULL REFERENCES warehouses(code),
    destination_warehouse_code VARCHAR(32) REFERENCES warehouses(code),
    product_sku VARCHAR(32) NOT NULL REFERENCES products(sku),
    quantity_cartons INTEGER NOT NULL CHECK (quantity_cartons > 0),
    vehicle_code VARCHAR(32) REFERENCES fleet_vehicles(vehicle_code),
    distance_km DOUBLE PRECISION NOT NULL,
    planned_transit_hours DOUBLE PRECISION NOT NULL,
    actual_transit_hours DOUBLE PRECISION,
    delay_hours DOUBLE PRECISION NOT NULL DEFAULT 0.0,
    transport_cost_toman BIGINT NOT NULL CHECK (transport_cost_toman >= 0),
    cost_per_carton_toman BIGINT NOT NULL CHECK (cost_per_carton_toman >= 0),
    status VARCHAR(24) NOT NULL, -- SCHEDULED | IN_TRANSIT | DELIVERED | DELAYED
    anomaly_flagged BOOLEAN NOT NULL DEFAULT FALSE,
    dispatched_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    delivered_at TIMESTAMPTZ
);

CREATE TABLE demand_forecasts (
    id BIGSERIAL PRIMARY KEY,
    warehouse_code VARCHAR(32) NOT NULL REFERENCES warehouses(code),
    product_sku VARCHAR(32) NOT NULL REFERENCES products(sku),
    horizon_days INTEGER NOT NULL,
    horizon_label VARCHAR(16) NOT NULL,
    predicted_demand_cartons INTEGER NOT NULL,
    lower_bound_cartons INTEGER NOT NULL,
    upper_bound_cartons INTEGER NOT NULL,
    stockout_risk_score DOUBLE PRECISION NOT NULL DEFAULT 0.0,
    stockout_risk_level VARCHAR(16) NOT NULL DEFAULT 'LOW',
    projected_shortage_cartons INTEGER NOT NULL DEFAULT 0,
    model_provider VARCHAR(32) NOT NULL,
    model_version VARCHAR(64) NOT NULL,
    forecast_date DATE NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE operational_alerts (
    id BIGSERIAL PRIMARY KEY,
    alert_code VARCHAR(64) NOT NULL UNIQUE,
    alert_type VARCHAR(32) NOT NULL, -- STOCKOUT_RISK | TRANSPORT_COST_ANOMALY | CAPACITY_THRESHOLD | DELAY_DISRUPTION | MODEL_DEGRADATION
    severity VARCHAR(16) NOT NULL, -- INFO | WARNING | HIGH | CRITICAL
    warehouse_code VARCHAR(32) REFERENCES warehouses(code),
    product_sku VARCHAR(32) REFERENCES products(sku),
    title_en VARCHAR(200) NOT NULL,
    title_fa VARCHAR(200) NOT NULL,
    description_en TEXT NOT NULL,
    description_fa TEXT NOT NULL,
    metric_value DOUBLE PRECISION,
    threshold_value DOUBLE PRECISION,
    status VARCHAR(24) NOT NULL DEFAULT 'OPEN', -- OPEN | ACKNOWLEDGED | RESOLVED
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    resolved_at TIMESTAMPTZ
);

CREATE TABLE optimization_scenarios (
    id BIGSERIAL PRIMARY KEY,
    scenario_code VARCHAR(64) NOT NULL UNIQUE,
    scenario_name VARCHAR(160) NOT NULL,
    objective_focus VARCHAR(32) NOT NULL, -- MIN_COST | MAX_SERVICE_LEVEL | BASELINE
    destination_warehouse_code VARCHAR(32) NOT NULL REFERENCES warehouses(code),
    product_sku VARCHAR(32) NOT NULL REFERENCES products(sku),
    required_shortage_cartons INTEGER NOT NULL,
    fulfilled_cartons INTEGER NOT NULL,
    unfulfilled_cartons INTEGER NOT NULL,
    total_cost_toman BIGINT NOT NULL,
    baseline_cost_toman BIGINT NOT NULL,
    cost_savings_toman BIGINT NOT NULL,
    required_vehicles INTEGER NOT NULL,
    estimated_delivery_hours DOUBLE PRECISION NOT NULL,
    solver_provider VARCHAR(32) NOT NULL,
    solver_status VARCHAR(24) NOT NULL,
    proven_optimal BOOLEAN NOT NULL DEFAULT FALSE,
    solve_duration_ms DOUBLE PRECISION NOT NULL,
    allocations_json TEXT NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE recommendations (
    id BIGSERIAL PRIMARY KEY,
    recommendation_code VARCHAR(64) NOT NULL UNIQUE,
    recommendation_type VARCHAR(40) NOT NULL, -- INVENTORY_REDISTRIBUTION | EMERGENCY_REPLENISHMENT | FLEET_REALLOCATION
    status VARCHAR(32) NOT NULL, -- DRAFT | PENDING_APPROVAL | APPROVED | REJECTED | EXECUTING | EXECUTED | FAILED | CANCELLED
    source_warehouse_code VARCHAR(32) REFERENCES warehouses(code),
    destination_warehouse_code VARCHAR(32) NOT NULL REFERENCES warehouses(code),
    product_sku VARCHAR(32) NOT NULL REFERENCES products(sku),
    total_transfer_cartons INTEGER NOT NULL CHECK (total_transfer_cartons > 0),
    estimated_cost_toman BIGINT NOT NULL CHECK (estimated_cost_toman >= 0),
    baseline_cost_toman BIGINT NOT NULL DEFAULT 0,
    estimated_savings_toman BIGINT NOT NULL DEFAULT 0,
    scenario_code VARCHAR(64),
    allocations_json TEXT NOT NULL,
    rationale_en TEXT NOT NULL,
    rationale_fa TEXT NOT NULL,
    policy_citations_json TEXT NOT NULL DEFAULT '[]',
    created_by VARCHAR(64) NOT NULL,
    created_by_ai BOOLEAN NOT NULL DEFAULT FALSE,
    approved_by VARCHAR(64),
    approved_at TIMESTAMPTZ,
    executed_at TIMESTAMPTZ,
    rejection_reason TEXT,
    failure_reason TEXT,
    idempotency_key VARCHAR(128) UNIQUE,
    version BIGINT NOT NULL DEFAULT 0,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE approval_records (
    id BIGSERIAL PRIMARY KEY,
    recommendation_id BIGINT NOT NULL REFERENCES recommendations(id),
    action VARCHAR(24) NOT NULL, -- SUBMITTED | APPROVED | REJECTED | CANCELLED | EXECUTED | FAILED
    actor_username VARCHAR(64) NOT NULL,
    actor_role VARCHAR(40) NOT NULL,
    comment TEXT,
    recommendation_version BIGINT NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE audit_logs (
    id BIGSERIAL PRIMARY KEY,
    correlation_id VARCHAR(64) NOT NULL,
    actor_username VARCHAR(64) NOT NULL,
    actor_role VARCHAR(40) NOT NULL,
    event_category VARCHAR(40) NOT NULL,
    action VARCHAR(64) NOT NULL,
    entity_type VARCHAR(48) NOT NULL,
    entity_id VARCHAR(64) NOT NULL,
    details_json TEXT NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE TABLE simulation_state (
    id INTEGER PRIMARY KEY CHECK (id = 1),
    demo_profile VARCHAR(32) NOT NULL DEFAULT 'default',
    random_seed INTEGER NOT NULL DEFAULT 42,
    simulated_time TIMESTAMPTZ NOT NULL,
    running BOOLEAN NOT NULL DEFAULT FALSE,
    speed_multiplier DOUBLE PRECISION NOT NULL DEFAULT 1.0,
    active_crisis VARCHAR(64),
    tick_count INTEGER NOT NULL DEFAULT 0,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_inventory_wh_sku ON inventory_items(warehouse_code, product_sku);
CREATE INDEX idx_orders_wh_date ON customer_orders(warehouse_code, order_date);
CREATE INDEX idx_shipments_src_dst ON shipments(source_warehouse_code, destination_warehouse_code);
CREATE INDEX idx_alerts_status_sev ON operational_alerts(status, severity);
CREATE INDEX idx_recommendations_status ON recommendations(status);
CREATE INDEX idx_audit_created_at ON audit_logs(created_at DESC);
