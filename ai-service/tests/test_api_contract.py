"""FastAPI Contract Tests verifying every endpoint in contracts/ai-service-contract.json."""
from __future__ import annotations

from fastapi.testclient import TestClient

from main import app
from optimization.evaluation import build_default_vrp_fixture
from providers.data_providers import build_mashhad_shortage_fixture

client = TestClient(app)


def test_health_and_metrics_and_correlation_id():
    corr = "corr-test-12345"
    r = client.get("/health", headers={"X-Correlation-ID": corr})
    assert r.status_code == 200
    assert r.headers.get("X-Correlation-ID") == corr
    body = r.json()
    assert body["status"] == "UP"
    assert body["profile"] in ("DEMO", "LOCAL-AI", "TEST")
    assert body["allow_external_network"] is False
    for key in ("forecast", "anomaly", "optimization", "llm", "llm_model", "embedding", "vector_store"):
        assert key in body["providers"]

    m = client.get("/metrics")
    assert m.status_code == 200
    assert "pulseroute_ai_http_requests_total" in m.text
    assert m.headers.get("X-Correlation-ID")


def test_profile_switching_endpoint():
    r = client.post("/internal/v1/profile", json={"profile": "TEST"})
    assert r.status_code == 200
    body = r.json()
    assert body["profile"] == "TEST"
    assert body["providers"]["llm"] == "mock"
    assert body["providers"]["embedding"] == "deterministic_test"

    # External OpenAI host must be blocked with 403 when allow_external_network=false
    r_block = client.post(
        "/internal/v1/profile",
        json={"llm_provider": "openai_compatible", "openai_base_url": "https://api.openai.com"},
    )
    assert r_block.status_code == 403

    # Restore DEMO profile
    r_demo = client.post("/internal/v1/profile", json={"profile": "DEMO"})
    assert r_demo.status_code == 200
    assert r_demo.json()["profile"] == "DEMO"


def test_forecast_endpoints():
    # Train seasonal baseline quickly via contract endpoint
    r_train = client.post(
        "/internal/v1/forecast/train",
        json={"provider": "seasonal_baseline", "sales_records": [], "seed": 42},
    )
    assert r_train.status_code == 200
    train_body = r_train.json()
    assert train_body["provider"] == "seasonal_baseline"
    assert "mae" in train_body["metrics"]
    assert "wape" in train_body["metrics"]

    # Predict 24h, 7d, 30d
    r_pred = client.post(
        "/internal/v1/forecast/predict",
        json={
            "warehouse_codes": ["MSH"],
            "product_skus": ["PRD-001"],
            "horizons_days": [1, 7, 30],
            "reference_date": "2026-12-12",
            "demand_multiplier": 1.15,
        },
    )
    assert r_pred.status_code == 200
    pred_body = r_pred.json()
    assert len(pred_body["predictions"]) == 3
    assert {p["horizon_label"] for p in pred_body["predictions"]} == {"24h", "7d", "30d"}

    # Stockout risk
    r_risk = client.post(
        "/internal/v1/forecast/stockout-risk",
        json={
            "items": [
                {
                    "warehouse_code": "MSH",
                    "product_sku": "PRD-001",
                    "available_cartons": 800,
                    "inbound_cartons": 200,
                    "safety_stock_cartons": 500,
                    "lead_time_days": 2.5,
                    "predicted_7d_demand_cartons": 4200,
                }
            ]
        },
    )
    assert r_risk.status_code == 200
    risk_body = r_risk.json()
    assert risk_body["assessments"][0]["risk_level"] == "CRITICAL"
    assert risk_body["assessments"][0]["projected_shortage_cartons"] == 3200


def test_anomaly_detect_endpoint():
    r = client.post("/internal/v1/anomaly/detect", json={"shipment_records": []})
    assert r.status_code == 200
    body = r.json()
    assert body["provider"] in ("isolation_forest", "zscore_baseline")
    assert len(body["anomalies"]) > 0


def test_optimization_redistribute_and_routes_endpoints():
    mashhad_req = build_mashhad_shortage_fixture()
    r_opt = client.post("/internal/v1/optimization/redistribute", json=mashhad_req)
    assert r_opt.status_code == 200
    opt_body = r_opt.json()
    assert opt_body["solver_status"] == "OPTIMAL"
    assert opt_body["proven_optimal"] is True
    assert opt_body["recommended_scenario"]["total_cost_toman"] == 14_200_000
    assert opt_body["baseline_comparison"]["cost_difference_toman"] == 5_000_000

    vrp_req = build_default_vrp_fixture()
    r_vrp = client.post("/internal/v1/optimization/routes", json=vrp_req)
    assert r_vrp.status_code == 200
    vrp_body = r_vrp.json()
    assert vrp_body["solver_status"] in ("OPTIMAL", "FEASIBLE")
    assert len(vrp_body["routes"]) >= 1


def test_rag_ingest_retrieve_and_agent_assist_endpoints():
    r_ing = client.post(
        "/internal/v1/rag/ingest",
        json={
            "doc_code": "POL-TEST-999",
            "title": "Synthetic Test Corridor SOP",
            "language": "bilingual",
            "category": "TEST",
            "version": "1.0",
            "allowed_roles": ["ADMIN", "LOGISTICS_MANAGER"],
            "content": "Synthetic corridor test policy for Yazd and Kerman emergency dispatch.",
            "is_synthetic": True,
        },
    )
    assert r_ing.status_code == 200
    assert r_ing.json()["doc_code"] == "POL-TEST-999"

    r_ret = client.post(
        "/internal/v1/rag/retrieve",
        json={"query": "Yazd Kerman emergency dispatch", "user_role": "LOGISTICS_MANAGER", "top_k": 3},
    )
    assert r_ret.status_code == 200
    ret_body = r_ret.json()
    assert len(ret_body["chunks"]) > 0
    assert any(c["doc_code"] == "POL-TEST-999" for c in ret_body["chunks"])

    r_agent = client.post(
        "/internal/v1/agent/assist",
        json={
            "question": "What is the optimal redistribution plan for Mashhad shortage of PRD-001?",
            "language": "en",
            "user_id": "manager1",
            "user_role": "LOGISTICS_MANAGER",
            "context": {"warehouse_code": "MSH", "product_sku": "PRD-001"},
        },
    )
    assert r_agent.status_code == 200
    ag_body = r_agent.json()
    assert ag_body["trace_id"].startswith("TRC-")
    assert ag_body["intent"] == "SHORTAGE_OPTIMIZATION"
    assert ag_body["requires_human_approval"] is True
    assert ag_body["fact_validation"]["passed"] is True
    assert ag_body["proposed_recommendation"]["total_cost_toman"] == 14_200_000
    assert len(ag_body["tool_calls"]) > 0
    assert len(ag_body["citations"]) > 0
