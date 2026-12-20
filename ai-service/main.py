"""
PulseRoute AI — Sovereign Python AI, ML, OR, RAG & Operational Agent Microservice.
Implements every endpoint and schema specified in `contracts/ai-service-contract.json`.
"""
from __future__ import annotations

import logging
import os
import sys
import time
import uuid
from pathlib import Path
from typing import Any, Dict, List, Optional

# Ensure ai-service/ is on sys.path regardless of invocation working directory
AI_SERVICE_DIR = Path(__file__).resolve().parent
if str(AI_SERVICE_DIR) not in sys.path:
    sys.path.insert(0, str(AI_SERVICE_DIR))

from fastapi import FastAPI, HTTPException, Request, Response
from fastapi.responses import JSONResponse
from prometheus_client import CONTENT_TYPE_LATEST, Counter, Histogram, generate_latest
from pydantic import BaseModel, Field

from agents.llm_providers import MockLlmProvider, OllamaLlmProvider, OpenAiCompatibleLlmProvider
from agents.orchestrator import OperationalAgentOrchestrator
from agents.tools import OperationalToolRegistry
from forecasting.anomaly import IsolationForestAnomalyProvider, StatisticalZScoreAnomalyProvider
from forecasting.models import LightGbmForecastProvider, SeasonalMovingAverageForecastProvider
from forecasting.risk import assess_stockout_risk
from optimization.solver import DeterministicBaselineOptimizationProvider, OrToolsOptimizationProvider
from policy.engine import (
    InMemoryPolicyRepository,
    PolicyRepositoryUnavailableError,
    PostgresPolicyRepository,
    detect_policy_conflicts,
    extract_candidate_policies,
)
from providers.data_providers import ParsianPakhshSimulator
from providers.network_guard import SovereignNetworkGuard, SovereignNetworkPolicyError, enforce_no_proxy_env
from rag.embeddings import DeterministicTestEmbeddingProvider, LocalMultilingualEmbeddingProvider
from rag.service import RagService
from rag.vector_store import InMemoryVectorStoreProvider, PgVectorStoreProvider

enforce_no_proxy_env()
logging.basicConfig(level=logging.INFO, format="%(asctime)s %(levelname)s [%(name)s] %(message)s")
logger = logging.getLogger("pulseroute.ai_service")

# ---------------------------------------------------------------------------
# Prometheus Metrics
# ---------------------------------------------------------------------------
HTTP_REQUESTS_TOTAL = Counter(
    "pulseroute_ai_http_requests_total",
    "Total HTTP requests handled by PulseRoute AI Service",
    ["method", "path", "status"],
)
HTTP_REQUEST_LATENCY = Histogram(
    "pulseroute_ai_http_request_duration_seconds",
    "HTTP request latency in seconds",
    ["method", "path"],
)
AGENT_QUERIES_TOTAL = Counter(
    "pulseroute_ai_agent_queries_total",
    "Total operational agent queries processed",
    ["intent", "profile"],
)
OPTIMIZATION_RUNS_TOTAL = Counter(
    "pulseroute_ai_optimization_runs_total",
    "Total optimization runs executed",
    ["kind", "solver_status"],
)


# ---------------------------------------------------------------------------
# Pydantic Request Schemas (matching contracts/ai-service-contract.json)
# ---------------------------------------------------------------------------
class ProfileSwitchRequest(BaseModel):
    profile: Optional[str] = Field(default=None, description="DEMO | LOCAL-AI | TEST")
    allow_external_network: Optional[bool] = None
    forecast_provider: Optional[str] = None
    anomaly_provider: Optional[str] = None
    optimization_provider: Optional[str] = None
    llm_provider: Optional[str] = None
    llm_model: Optional[str] = None
    ollama_base_url: Optional[str] = None
    openai_base_url: Optional[str] = None
    embedding_provider: Optional[str] = None
    vector_store_provider: Optional[str] = None


class ForecastTrainRequest(BaseModel):
    provider: Optional[str] = Field(default=None, description="lightgbm | seasonal_baseline")
    sales_records: List[Dict[str, Any]] = Field(default_factory=list)
    seed: int = 42


class ForecastPredictRequest(BaseModel):
    warehouse_codes: List[str] = Field(default_factory=lambda: ["MSH"])
    product_skus: List[str] = Field(default_factory=lambda: ["PRD-001"])
    horizons_days: List[int] = Field(default_factory=lambda: [1, 7, 30])
    reference_date: str = "2026-12-12"
    demand_multiplier: float = 1.0


class StockoutRiskItem(BaseModel):
    warehouse_code: str
    product_sku: str
    available_cartons: int
    inbound_cartons: int = 0
    safety_stock_cartons: int = 0
    lead_time_days: float = 2.0
    predicted_7d_demand_cartons: int = 0


class StockoutRiskRequest(BaseModel):
    items: List[StockoutRiskItem]


class AnomalyDetectRequest(BaseModel):
    shipment_records: List[Dict[str, Any]] = Field(default_factory=list)


class RedistributionSourceSpec(BaseModel):
    warehouse_code: str
    on_hand_cartons: int
    reserved_cartons: int = 0
    safety_stock_cartons: int = 0
    cost_per_carton_toman: int
    fixed_vehicle_cost_toman: int = 0
    vehicle_capacity_cartons: int = 1000
    available_vehicles: int = 10
    distance_km: float = 100.0
    transit_hours: float = 6.0
    cold_chain_capable: bool = True


class RedistributionRequest(BaseModel):
    destination_warehouse: str
    product_sku: str
    required_shortage_cartons: int
    destination_free_capacity_cartons: int = 100000
    max_delivery_hours: float = 48.0
    time_limit_seconds: float = 5.0
    cold_chain_required: bool = False
    sources: List[RedistributionSourceSpec]
    blocked_warehouses: List[str] = Field(default_factory=list)
    active_policies: List[Dict[str, Any]] = Field(default_factory=list)
    allow_partial_fulfillment: bool = True


class RoutesOptimizationRequest(BaseModel):
    depot_code: str = "THR-DC"
    vehicles: List[Dict[str, Any]]
    stops: List[Dict[str, Any]]
    time_limit_seconds: float = 5.0
    max_route_distance_km: float = 1200.0
    blocked_warehouses: List[str] = Field(default_factory=list)
    active_policies: List[Dict[str, Any]] = Field(default_factory=list)


class PolicyExtractRequest(BaseModel):
    text: str
    warehouses: List[Dict[str, Any]] = Field(default_factory=list)
    source_document_code: Optional[str] = None
    source_document_version: str = "1.0"
    existing_policies: List[Dict[str, Any]] = Field(default_factory=list)


class RagIngestRequest(BaseModel):
    doc_code: str
    title: str
    language: str = "bilingual"
    category: str = "OPERATIONS"
    version: str = "1.0"
    allowed_roles: List[str] = Field(
        default_factory=lambda: ["ADMIN", "LOGISTICS_MANAGER", "WAREHOUSE_OPERATOR", "ANALYST", "AUDITOR"]
    )
    content: str
    is_synthetic: bool = True
    title_fa: Optional[str] = None


class RagRetrieveRequest(BaseModel):
    query: str
    user_role: str = "LOGISTICS_MANAGER"
    top_k: int = 4


class AgentAssistRequest(BaseModel):
    question: str
    language: Optional[str] = None
    user_id: str = "anonymous"
    user_role: str = "LOGISTICS_MANAGER"
    context: Dict[str, Any] = Field(default_factory=dict)


# ---------------------------------------------------------------------------
# Runtime Service Container with Hot-Swappable Providers
# ---------------------------------------------------------------------------
class AiServiceRuntime:
    """Holds all active pluggable providers and supports runtime profile switching."""

    def __init__(self) -> None:
        seed = int(os.environ.get("SIMULATION_SEED", "42"))
        sim_profile = "ci" if os.environ.get("APP_PROFILE", "DEMO").upper() == "TEST" else "default"
        self.simulator = ParsianPakhshSimulator(seed=seed, profile=sim_profile)

        self.profile: str = os.environ.get("APP_PROFILE", "DEMO").strip().upper()
        if self.profile not in ("DEMO", "LOCAL-AI", "TEST"):
            self.profile = "DEMO"

        self.llm_model: str = os.environ.get("APP_LLM_MODEL", "qwen2.5:7b")
        self.ollama_base_url: str = os.environ.get("APP_OLLAMA_BASE_URL", "http://127.0.0.1:11434")

        # Initialize providers from environment
        self.forecast_provider = self._build_forecast_provider(os.environ.get("APP_FORECAST_PROVIDER", "lightgbm"))
        self.anomaly_provider = self._build_anomaly_provider(os.environ.get("APP_ANOMALY_PROVIDER", "isolation_forest"))
        self.optimization_provider = self._build_optimization_provider(os.environ.get("APP_OPTIMIZATION_PROVIDER", "ortools"))
        self.embedding_provider = self._build_embedding_provider(os.environ.get("APP_EMBEDDING_PROVIDER", "local_multilingual"))
        self.vector_store_provider = self._build_vector_store_provider(os.environ.get("APP_VECTOR_STORE_PROVIDER", "in_memory"))
        self.policy_repository = self._build_policy_repository(os.environ.get("APP_POLICY_STORE_PROVIDER", "in_memory"))

        default_llm = "ollama" if self.profile == "LOCAL-AI" else os.environ.get("APP_LLM_PROVIDER", "mock")
        self.llm_provider = self._build_llm_provider(default_llm, model_name=self.llm_model)

        # Pre-load sales history into forecast provider for immediate prediction readiness
        sales_history = self.simulator.generate()["sales_history"]
        self.forecast_provider.set_history(sales_history)

        self.rag_service = RagService(
            embedding_provider=self.embedding_provider,
            vector_store=self.vector_store_provider,
            auto_index_defaults=True,
        )
        self.tool_registry = OperationalToolRegistry(
            simulator=self.simulator,
            rag_service=self.rag_service,
            forecast_provider=self.forecast_provider,
            anomaly_provider=self.anomaly_provider,
            optimization_provider=self.optimization_provider,
            policy_repository=self.policy_repository,
        )
        self.orchestrator = OperationalAgentOrchestrator(
            tool_registry=self.tool_registry,
            llm_provider=self.llm_provider,
            operating_profile=self.profile,
        )

    def _build_forecast_provider(self, name: str):
        norm = name.strip().lower().replace("-", "_")
        if norm in ("seasonal_baseline", "seasonal", "baseline"):
            return SeasonalMovingAverageForecastProvider()
        return LightGbmForecastProvider()

    def _build_anomaly_provider(self, name: str):
        norm = name.strip().lower().replace("-", "_")
        if norm in ("zscore_baseline", "zscore", "statistical"):
            return StatisticalZScoreAnomalyProvider()
        return IsolationForestAnomalyProvider()

    def _build_optimization_provider(self, name: str):
        norm = name.strip().lower().replace("-", "_")
        if norm in ("greedy_baseline", "greedy", "baseline"):
            return DeterministicBaselineOptimizationProvider()
        return OrToolsOptimizationProvider()

    def _build_embedding_provider(self, name: str):
        norm = name.strip().lower().replace("-", "_")
        if norm in ("deterministic_test", "test"):
            return DeterministicTestEmbeddingProvider()
        return LocalMultilingualEmbeddingProvider()

    def _build_vector_store_provider(self, name: str):
        norm = name.strip().lower().replace("-", "_")
        if norm == "pgvector":
            return PgVectorStoreProvider()
        return InMemoryVectorStoreProvider()

    def _build_policy_repository(self, name: str):
        norm = name.strip().lower().replace("-", "_")
        if norm == "postgres":
            return PostgresPolicyRepository()
        return InMemoryPolicyRepository()

    def _build_llm_provider(
        self,
        name: str,
        model_name: Optional[str] = None,
        ollama_base_url: Optional[str] = None,
        openai_base_url: Optional[str] = None,
    ):
        norm = name.strip().lower().replace("-", "_")
        if norm == "ollama":
            return OllamaLlmProvider(
                base_url=ollama_base_url or self.ollama_base_url,
                model_name=model_name or self.llm_model,
            )
        if norm == "openai_compatible":
            return OpenAiCompatibleLlmProvider(
                base_url=openai_base_url or os.environ.get("APP_OPENAI_BASE_URL", "https://api.openai.com"),
                model_name=model_name or self.llm_model,
            )
        return MockLlmProvider()

    def health_payload(self) -> Dict[str, Any]:
        return {
            "status": "UP",
            "profile": self.profile,
            "allow_external_network": SovereignNetworkGuard.allow_external_network(),
            "providers": {
                "forecast": self.forecast_provider.metadata().name,
                "anomaly": self.anomaly_provider.metadata().name,
                "optimization": self.optimization_provider.metadata().name,
                "llm": self.llm_provider.metadata().name,
                "llm_model": getattr(self.llm_provider, "model_name", self.llm_model),
                "embedding": self.embedding_provider.metadata().name,
                "vector_store": self.vector_store_provider.metadata().name,
                "policy_store": "postgres" if isinstance(self.policy_repository, PostgresPolicyRepository) else "in_memory",
            },
        }

    def switch_profile(self, req: ProfileSwitchRequest) -> Dict[str, Any]:
        if req.allow_external_network is not None:
            os.environ["APP_ALLOW_EXTERNAL_NETWORK"] = "true" if req.allow_external_network else "false"

        if req.profile:
            new_profile = req.profile.strip().upper()
            if new_profile not in ("DEMO", "LOCAL-AI", "TEST"):
                raise ValueError(f"Unsupported operating profile: {req.profile}")
            self.profile = new_profile
            if new_profile == "LOCAL-AI" and not req.llm_provider:
                self.llm_provider = self._build_llm_provider("ollama", model_name=req.llm_model or self.llm_model, ollama_base_url=req.ollama_base_url)
            elif new_profile in ("DEMO", "TEST") and not req.llm_provider:
                self.llm_provider = self._build_llm_provider("mock")
            if new_profile == "TEST" and not req.embedding_provider:
                self.embedding_provider = self._build_embedding_provider("deterministic_test")
            elif new_profile in ("DEMO", "LOCAL-AI") and not req.embedding_provider:
                self.embedding_provider = self._build_embedding_provider("local_multilingual")

        if req.llm_model:
            self.llm_model = req.llm_model
        if req.ollama_base_url:
            self.ollama_base_url = req.ollama_base_url

        if req.forecast_provider:
            self.forecast_provider = self._build_forecast_provider(req.forecast_provider)
            self.forecast_provider.set_history(self.simulator.generate()["sales_history"])
        if req.anomaly_provider:
            self.anomaly_provider = self._build_anomaly_provider(req.anomaly_provider)
        if req.optimization_provider:
            self.optimization_provider = self._build_optimization_provider(req.optimization_provider)
        if req.llm_provider:
            self.llm_provider = self._build_llm_provider(
                req.llm_provider,
                model_name=req.llm_model or self.llm_model,
                ollama_base_url=req.ollama_base_url,
                openai_base_url=req.openai_base_url,
            )

        rag_changed = False
        if req.embedding_provider:
            self.embedding_provider = self._build_embedding_provider(req.embedding_provider)
            rag_changed = True
        if req.vector_store_provider:
            self.vector_store_provider = self._build_vector_store_provider(req.vector_store_provider)
            rag_changed = True
        if rag_changed or req.profile:
            self.rag_service.set_providers(
                embedding_provider=self.embedding_provider,
                vector_store=self.vector_store_provider,
                reindex=True,
            )

        # Synchronize tool registry & orchestrator
        self.tool_registry.forecast_provider = self.forecast_provider
        self.tool_registry.anomaly_provider = self.anomaly_provider
        self.tool_registry.optimization_provider = self.optimization_provider
        self.orchestrator.set_runtime(self.llm_provider, self.profile)
        return self.health_payload()


runtime = AiServiceRuntime()

# ---------------------------------------------------------------------------
# FastAPI Application & X-Correlation-ID Middleware
# ---------------------------------------------------------------------------
app = FastAPI(
    title="PulseRoute AI Service",
    version="1.0.0",
    description="Sovereign On-Premise ML Forecasting, OR-Tools Optimization, Bilingual RAG & Controlled Operational Agent.",
)


@app.middleware("http")
async def correlation_id_and_metrics_middleware(request: Request, call_next):
    corr_id = request.headers.get("X-Correlation-ID") or str(uuid.uuid4())
    request.state.correlation_id = corr_id
    t0 = time.perf_counter()
    response: Response = await call_next(request)
    elapsed = time.perf_counter() - t0
    response.headers["X-Correlation-ID"] = corr_id
    HTTP_REQUESTS_TOTAL.labels(
        method=request.method,
        path=request.url.path,
        status=str(response.status_code),
    ).inc()
    HTTP_REQUEST_LATENCY.labels(method=request.method, path=request.url.path).observe(elapsed)
    return response


# ---------------------------------------------------------------------------
# Endpoints (matching contracts/ai-service-contract.json)
# ---------------------------------------------------------------------------
@app.get("/health")
def health() -> Dict[str, Any]:
    return runtime.health_payload()


@app.get("/metrics")
def metrics() -> Response:
    return Response(content=generate_latest(), media_type=CONTENT_TYPE_LATEST)


@app.post("/internal/v1/profile")
def switch_profile(req: ProfileSwitchRequest) -> Dict[str, Any]:
    try:
        return runtime.switch_profile(req)
    except SovereignNetworkPolicyError as exc:
        raise HTTPException(status_code=403, detail=str(exc))
    except ValueError as exc:
        raise HTTPException(status_code=400, detail=str(exc))


@app.post("/internal/v1/forecast/train")
def forecast_train(req: ForecastTrainRequest) -> Dict[str, Any]:
    provider = (
        runtime._build_forecast_provider(req.provider)
        if req.provider
        else runtime.forecast_provider
    )
    sales_records = req.sales_records or runtime.simulator.generate()["sales_history"]
    report = provider.train_and_evaluate(sales_records, seed=req.seed)
    runtime.forecast_provider = provider
    runtime.tool_registry.forecast_provider = provider
    return report


@app.post("/internal/v1/forecast/predict")
def forecast_predict(req: ForecastPredictRequest) -> Dict[str, Any]:
    provider = runtime.forecast_provider
    if getattr(provider, "_clean_history", None) is None:
        provider.set_history(runtime.simulator.generate()["sales_history"])
    if isinstance(provider, LightGbmForecastProvider) and not provider.models_by_horizon:
        provider.train_and_evaluate(runtime.simulator.generate()["sales_history"], seed=42)
    return provider.predict(
        warehouse_codes=req.warehouse_codes,
        product_skus=req.product_skus,
        horizons_days=req.horizons_days,
        reference_date=req.reference_date,
        demand_multiplier=req.demand_multiplier,
    )


@app.post("/internal/v1/forecast/stockout-risk")
def forecast_stockout_risk(req: StockoutRiskRequest) -> Dict[str, Any]:
    assessments = assess_stockout_risk([item.model_dump() for item in req.items])
    return {"assessments": assessments}


@app.post("/internal/v1/anomaly/detect")
def anomaly_detect(req: AnomalyDetectRequest) -> Dict[str, Any]:
    records = req.shipment_records or runtime.simulator.generate()["shipments"]
    anomalies = runtime.anomaly_provider.detect(records)
    return {
        "provider": runtime.anomaly_provider.metadata().name,
        "anomalies": anomalies,
    }


def _merge_active_policies(caller_policies: Optional[List[Dict[str, Any]]]) -> List[Dict[str, Any]]:
    repo_policies = list(runtime.policy_repository.list_active_policies())
    merged: List[Dict[str, Any]] = []
    seen: set[tuple[str, int]] = set()
    for pol in (*repo_policies, *(caller_policies or [])):
        if not isinstance(pol, dict):
            continue
        code = str(pol.get("policy_code", ""))
        try:
            ver = int(pol.get("policy_version", pol.get("version", 1)) or 1)
        except (TypeError, ValueError):
            ver = 1
        key = (code, ver)
        if code and key in seen:
            continue
        if code:
            seen.add(key)
        merged.append(dict(pol))
    return merged


def _policy_unavailable_response(exc: PolicyRepositoryUnavailableError) -> JSONResponse:
    return JSONResponse(
        status_code=503,
        content={
            "code": "POLICY_REPOSITORY_UNAVAILABLE",
            "message": str(exc),
        },
    )


@app.post("/internal/v1/policies/extract")
def policies_extract(req: PolicyExtractRequest):
    warehouses = req.warehouses or runtime.simulator.generate()["warehouses"]
    candidates = extract_candidate_policies(
        text=req.text,
        warehouses=warehouses,
        source_document_code=req.source_document_code,
        source_document_version=req.source_document_version,
    )
    try:
        active_existing = _merge_active_policies(req.existing_policies)
    except PolicyRepositoryUnavailableError as exc:
        return _policy_unavailable_response(exc)
    conflicts = detect_policy_conflicts([*active_existing, *candidates])
    return {
        "candidates": candidates,
        "conflicts": conflicts,
        "auto_activated": False,
    }


@app.post("/internal/v1/optimization/redistribute")
def optimization_redistribute(req: RedistributionRequest):
    try:
        payload = req.model_dump()
        payload["active_policies"] = _merge_active_policies(req.active_policies)
    except PolicyRepositoryUnavailableError as exc:
        return _policy_unavailable_response(exc)
    res = runtime.optimization_provider.optimize_redistribution(payload)
    OPTIMIZATION_RUNS_TOTAL.labels(
        kind="redistribute",
        solver_status=str(res.get("solver_status", "UNKNOWN")),
    ).inc()
    return res


@app.post("/internal/v1/optimization/routes")
def optimization_routes(req: RoutesOptimizationRequest):
    try:
        payload = req.model_dump()
        payload["active_policies"] = _merge_active_policies(req.active_policies)
    except PolicyRepositoryUnavailableError as exc:
        return _policy_unavailable_response(exc)
    res = runtime.optimization_provider.optimize_routes(payload)
    OPTIMIZATION_RUNS_TOTAL.labels(
        kind="routes",
        solver_status=str(res.get("solver_status", "UNKNOWN")),
    ).inc()
    return res


@app.post("/internal/v1/rag/ingest")
def rag_ingest(req: RagIngestRequest) -> Dict[str, Any]:
    try:
        return runtime.rag_service.ingest(
            doc_code=req.doc_code,
            title=req.title,
            title_fa=req.title_fa,
            language=req.language,
            category=req.category,
            version=req.version,
            allowed_roles=req.allowed_roles,
            content=req.content,
            is_synthetic=req.is_synthetic,
        )
    except ValueError as exc:
        raise HTTPException(status_code=400, detail=str(exc))


@app.post("/internal/v1/rag/retrieve")
def rag_retrieve(req: RagRetrieveRequest) -> Dict[str, Any]:
    return runtime.rag_service.retrieve(
        query=req.query,
        user_role=req.user_role,
        top_k=req.top_k,
    )


@app.post("/internal/v1/agent/assist")
def agent_assist(req: AgentAssistRequest):
    try:
        merged_context = dict(req.context or {})
        merged_context["active_policies"] = _merge_active_policies(merged_context.get("active_policies"))
        res = runtime.orchestrator.assist(
            question=req.question,
            language=req.language,
            user_id=req.user_id,
            user_role=req.user_role,
            context=merged_context,
        )
    except PolicyRepositoryUnavailableError as exc:
        return _policy_unavailable_response(exc)
    AGENT_QUERIES_TOTAL.labels(
        intent=str(res.get("intent", "UNKNOWN")),
        profile=str(res.get("operating_profile", runtime.profile)),
    ).inc()
    return res
