"""
Pluggable Data, Clock, Map, Routing, Event, and Notification Providers.
Implements Hexagonal Adapters over the SYNTHETIC Parsian Pakhsh Co. simulator,
CSV import/export, and Generic REST integration with documented field mappings.
"""
from __future__ import annotations

import csv
import importlib.util
import io
import logging
import sys
from abc import ABC, abstractmethod
from datetime import datetime, timedelta, timezone
from pathlib import Path
from typing import Any, Dict, List, Optional

from .network_guard import SovereignNetworkGuard
from .ports import ClockProvider, ProviderMetadata

logger = logging.getLogger(__name__)

REPO_ROOT = Path(__file__).resolve().parents[2]
SIMULATOR_PATH = REPO_ROOT / "data-simulator" / "generator.py"


def _load_simulator_module():
    mod_name = "pulseroute_data_simulator_generator"
    if mod_name in sys.modules:
        return sys.modules[mod_name]
    spec = importlib.util.spec_from_file_location(mod_name, SIMULATOR_PATH)
    if spec is None or spec.loader is None:
        raise RuntimeError(f"Unable to load synthetic simulator from {SIMULATOR_PATH}")
    module = importlib.util.module_from_spec(spec)
    sys.modules[mod_name] = module
    spec.loader.exec_module(module)
    return module


_sim_mod = _load_simulator_module()
ParsianPakhshSimulator = _sim_mod.ParsianPakhshSimulator
build_mashhad_shortage_fixture = _sim_mod.build_mashhad_shortage_fixture
compute_corridor_metrics = _sim_mod.compute_corridor_metrics
IRAN_HUBS = _sim_mod.IRAN_HUBS
HUB_MAP = _sim_mod.HUB_MAP
SYNTHETIC_BANNER = _sim_mod.SYNTHETIC_BANNER


# Documented canonical field mapping for Generic REST / CSV ERP adapters
FIELD_MAPPING_SPEC: Dict[str, Dict[str, str]] = {
    "inventory": {
        "warehouseCode": "warehouse_code",
        "warehouse_code": "warehouse_code",
        "productSku": "product_sku",
        "product_sku": "product_sku",
        "onHandCartons": "on_hand_cartons",
        "on_hand_cartons": "on_hand_cartons",
        "reservedCartons": "reserved_cartons",
        "reserved_cartons": "reserved_cartons",
        "inboundCartons": "inbound_cartons",
        "inbound_cartons": "inbound_cartons",
        "safetyStockCartons": "safety_stock_cartons",
        "safety_stock_cartons": "safety_stock_cartons",
    },
    "sales": {
        "date": "date",
        "orderDate": "date",
        "warehouseCode": "warehouse_code",
        "warehouse_code": "warehouse_code",
        "productSku": "product_sku",
        "product_sku": "product_sku",
        "observedSalesCartons": "observed_sales_cartons",
        "observed_sales_cartons": "observed_sales_cartons",
        "trueLatentDemandCartons": "true_demand_cartons",
        "true_demand_cartons": "true_demand_cartons",
        "unitPriceToman": "unit_price_toman",
        "unit_price_toman": "unit_price_toman",
        "promoActive": "promo_active",
        "promo_active": "promo_active",
        "promoDiscountPct": "promo_discount_pct",
        "promo_discount_pct": "promo_discount_pct",
    },
    "transport": {
        "shipmentCode": "shipment_code",
        "shipment_code": "shipment_code",
        "sourceWarehouseCode": "source_warehouse_code",
        "source_warehouse_code": "source_warehouse_code",
        "destinationWarehouseCode": "destination_warehouse_code",
        "destination_warehouse_code": "destination_warehouse_code",
        "productSku": "product_sku",
        "product_sku": "product_sku",
        "quantityCartons": "quantity_cartons",
        "quantity_cartons": "quantity_cartons",
        "distanceKm": "distance_km",
        "distance_km": "distance_km",
        "plannedTransitHours": "planned_transit_hours",
        "planned_transit_hours": "planned_transit_hours",
        "actualTransitHours": "actual_transit_hours",
        "actual_transit_hours": "actual_transit_hours",
        "delayHours": "delay_hours",
        "delay_hours": "delay_hours",
        "transportCostToman": "transport_cost_toman",
        "transport_cost_toman": "transport_cost_toman",
        "costPerCartonToman": "cost_per_carton_toman",
        "cost_per_carton_toman": "cost_per_carton_toman",
    },
}


def normalize_external_record(entity_type: str, raw: Dict[str, Any]) -> Dict[str, Any]:
    mapping = FIELD_MAPPING_SPEC[entity_type]
    out: Dict[str, Any] = {}
    for k, v in raw.items():
        target = mapping.get(k, k)
        out[target] = v
    return out


class SimulatedClockProvider(ClockProvider):
    """Deterministic simulation clock supporting start, pause, advance_hours, replay_incident, reset, reseed."""

    def __init__(
        self,
        initial_time: Optional[datetime] = None,
        seed: int = 42,
        demo_profile: str = "default",
    ) -> None:
        self._initial_time = initial_time or datetime(2026, 12, 12, 14, 0, 0, tzinfo=timezone.utc)
        self._current_time = self._initial_time
        self.running = False
        self.speed_multiplier = 1.0
        self.random_seed = int(seed)
        self.demo_profile = demo_profile
        self.active_crisis: Optional[str] = "MASHHAD_SHORTAGE"
        self.tick_count = 0
        self.incident_history: List[Dict[str, Any]] = []

    def now(self) -> datetime:
        return self._current_time

    def start(self, speed_multiplier: float = 1.0) -> Dict[str, Any]:
        self.running = True
        self.speed_multiplier = max(0.1, float(speed_multiplier))
        return self.status()

    def pause(self) -> Dict[str, Any]:
        self.running = False
        return self.status()

    def advance_hours(self, hours: float) -> datetime:
        if hours < 0:
            raise ValueError("Cannot advance simulated clock by negative hours.")
        self._current_time = self._current_time + timedelta(hours=float(hours))
        self.tick_count += 1
        return self._current_time

    def trigger_mashhad_crisis(self) -> Dict[str, Any]:
        self.active_crisis = "MASHHAD_SHORTAGE"
        self.incident_history.append(
            {
                "incident_code": "INC-MSH-SHORTAGE",
                "triggered_at": self._current_time.isoformat(),
                "warehouse_code": "MSH",
                "product_sku": "PRD-001",
            }
        )
        return self.status()

    def replay_incident(self, incident_code: str = "MASHHAD_SHORTAGE") -> Dict[str, Any]:
        self._current_time = self._initial_time
        self.active_crisis = incident_code
        self.tick_count += 1
        self.incident_history.append(
            {
                "incident_code": incident_code,
                "replayed_at": self._current_time.isoformat(),
            }
        )
        return self.status()

    def reset(self) -> Dict[str, Any]:
        self._current_time = self._initial_time
        self.running = False
        self.tick_count = 0
        self.active_crisis = "MASHHAD_SHORTAGE"
        return self.status()

    def reseed(self, seed: int, demo_profile: Optional[str] = None) -> Dict[str, Any]:
        self.random_seed = int(seed)
        if demo_profile in ("default", "ci"):
            self.demo_profile = demo_profile
        self.reset()
        return self.status()

    def status(self) -> Dict[str, Any]:
        return {
            "demo_profile": self.demo_profile,
            "random_seed": self.random_seed,
            "simulated_time": self._current_time.isoformat(),
            "running": self.running,
            "speed_multiplier": self.speed_multiplier,
            "active_crisis": self.active_crisis,
            "tick_count": self.tick_count,
            "is_synthetic": True,
        }

    def metadata(self) -> ProviderMetadata:
        return ProviderMetadata(name="simulated", category="clock", is_deterministic_mock=False, requires_network=False)


class SystemUtcClockProvider(ClockProvider):
    def now(self) -> datetime:
        return datetime.now(timezone.utc)

    def advance_hours(self, hours: float) -> datetime:
        return datetime.now(timezone.utc) + timedelta(hours=float(hours))

    def metadata(self) -> ProviderMetadata:
        return ProviderMetadata(name="system_utc", category="clock", is_deterministic_mock=False, requires_network=False)


class InventoryDataProvider(ABC):
    @abstractmethod
    def get_inventory(self, warehouse_code: Optional[str] = None, product_sku: Optional[str] = None) -> List[Dict[str, Any]]: ...

    @abstractmethod
    def metadata(self) -> ProviderMetadata: ...


class SalesDataProvider(ABC):
    @abstractmethod
    def get_sales_history(self, warehouse_code: Optional[str] = None, product_sku: Optional[str] = None) -> List[Dict[str, Any]]: ...

    @abstractmethod
    def metadata(self) -> ProviderMetadata: ...


class TransportDataProvider(ABC):
    @abstractmethod
    def get_shipments(self, warehouse_code: Optional[str] = None) -> List[Dict[str, Any]]: ...

    @abstractmethod
    def get_vehicles(self, warehouse_code: Optional[str] = None) -> List[Dict[str, Any]]: ...

    @abstractmethod
    def metadata(self) -> ProviderMetadata: ...


class SyntheticInventoryDataProvider(InventoryDataProvider):
    def __init__(self, simulator: ParsianPakhshSimulator) -> None:
        self._simulator = simulator

    def get_inventory(self, warehouse_code: Optional[str] = None, product_sku: Optional[str] = None) -> List[Dict[str, Any]]:
        items = self._simulator.generate()["inventory_items"]
        return [
            row
            for row in items
            if (not warehouse_code or row["warehouse_code"] == warehouse_code)
            and (not product_sku or row["product_sku"] == product_sku)
        ]

    def export_csv(self) -> str:
        items = self.get_inventory()
        buf = io.StringIO()
        fields = [
            "warehouse_code",
            "product_sku",
            "on_hand_cartons",
            "reserved_cartons",
            "inbound_cartons",
            "safety_stock_cartons",
            "transferable_cartons",
        ]
        writer = csv.DictWriter(buf, fieldnames=fields, extrasaction="ignore")
        writer.writeheader()
        writer.writerows(items)
        return buf.getvalue()

    def metadata(self) -> ProviderMetadata:
        return ProviderMetadata(name="synthetic", category="inventory_data", requires_network=False)


class CsvInventoryDataProvider(InventoryDataProvider):
    def __init__(self, csv_content: str = "") -> None:
        self._records: List[Dict[str, Any]] = []
        if csv_content.strip():
            self.import_csv(csv_content)

    def import_csv(self, csv_content: str) -> int:
        reader = csv.DictReader(io.StringIO(csv_content.strip()))
        imported: List[Dict[str, Any]] = []
        for raw in reader:
            norm = normalize_external_record("inventory", raw)
            on_hand = int(norm.get("on_hand_cartons", 0))
            reserved = int(norm.get("reserved_cartons", 0))
            inbound = int(norm.get("inbound_cartons", 0))
            safety = int(norm.get("safety_stock_cartons", 0))
            imported.append(
                {
                    "warehouse_code": str(norm["warehouse_code"]).strip(),
                    "product_sku": str(norm["product_sku"]).strip(),
                    "on_hand_cartons": on_hand,
                    "reserved_cartons": reserved,
                    "available_cartons": max(0, on_hand - reserved),
                    "inbound_cartons": inbound,
                    "safety_stock_cartons": safety,
                    "transferable_cartons": max(0, on_hand - reserved - safety),
                    "is_synthetic": True,
                }
            )
        self._records = imported
        return len(imported)

    def get_inventory(self, warehouse_code: Optional[str] = None, product_sku: Optional[str] = None) -> List[Dict[str, Any]]:
        return [
            r
            for r in self._records
            if (not warehouse_code or r["warehouse_code"] == warehouse_code)
            and (not product_sku or r["product_sku"] == product_sku)
        ]

    def metadata(self) -> ProviderMetadata:
        return ProviderMetadata(name="csv", category="inventory_data", requires_network=False)


class GenericRestInventoryDataProvider(InventoryDataProvider):
    """Generic ERP/WMS REST adapter enforcing SovereignNetworkGuard and trust_env=False."""

    def __init__(self, base_url: str = "http://127.0.0.1:8080", endpoint_path: str = "/api/v1/inventory") -> None:
        self.base_url = base_url
        self.endpoint_path = endpoint_path

    def get_inventory(self, warehouse_code: Optional[str] = None, product_sku: Optional[str] = None) -> List[Dict[str, Any]]:
        params: Dict[str, Any] = {}
        if warehouse_code:
            params["warehouseCode"] = warehouse_code
        if product_sku:
            params["productSku"] = product_sku
        with SovereignNetworkGuard.create_http_client(self.base_url, timeout_seconds=10.0) as client:
            resp = client.get(self.endpoint_path, params=params)
            resp.raise_for_status()
            payload = resp.json()
            raw_items = payload.get("items", payload) if isinstance(payload, dict) else payload
            return [normalize_external_record("inventory", item) for item in raw_items]

    def metadata(self) -> ProviderMetadata:
        return ProviderMetadata(name="generic_rest", category="inventory_data", requires_network=True)


class SyntheticSalesDataProvider(SalesDataProvider):
    def __init__(self, simulator: ParsianPakhshSimulator) -> None:
        self._simulator = simulator

    def get_sales_history(self, warehouse_code: Optional[str] = None, product_sku: Optional[str] = None) -> List[Dict[str, Any]]:
        rows = self._simulator.generate()["sales_history"]
        return [
            r
            for r in rows
            if (not warehouse_code or r["warehouse_code"] == warehouse_code)
            and (not product_sku or r["product_sku"] == product_sku)
        ]

    def export_csv(self, limit: Optional[int] = None) -> str:
        rows = self.get_sales_history()
        if limit is not None:
            rows = rows[:limit]
        buf = io.StringIO()
        fields = [
            "date",
            "warehouse_code",
            "product_sku",
            "observed_sales_cartons",
            "true_demand_cartons",
            "unit_price_toman",
            "promo_active",
            "promo_discount_pct",
            "stockout_occurred",
        ]
        writer = csv.DictWriter(buf, fieldnames=fields, extrasaction="ignore")
        writer.writeheader()
        writer.writerows(rows)
        return buf.getvalue()

    def metadata(self) -> ProviderMetadata:
        return ProviderMetadata(name="synthetic", category="sales_data", requires_network=False)


class CsvSalesDataProvider(SalesDataProvider):
    def __init__(self, csv_content: str = "") -> None:
        self._records: List[Dict[str, Any]] = []
        if csv_content.strip():
            self.import_csv(csv_content)

    def import_csv(self, csv_content: str) -> int:
        reader = csv.DictReader(io.StringIO(csv_content.strip()))
        rows: List[Dict[str, Any]] = []
        for raw in reader:
            norm = normalize_external_record("sales", raw)
            obs = int(norm.get("observed_sales_cartons", 0))
            true_d = int(norm.get("true_demand_cartons", obs))
            rows.append(
                {
                    "date": str(norm["date"]).strip(),
                    "warehouse_code": str(norm["warehouse_code"]).strip(),
                    "product_sku": str(norm["product_sku"]).strip(),
                    "observed_sales_cartons": obs,
                    "true_demand_cartons": true_d,
                    "unit_price_toman": int(norm.get("unit_price_toman", 400_000)),
                    "promo_active": str(norm.get("promo_active", "false")).lower() in ("true", "1", "yes"),
                    "promo_discount_pct": float(norm.get("promo_discount_pct", 0.0)),
                    "stockout_occurred": obs < true_d,
                    "is_synthetic": True,
                }
            )
        self._records = rows
        return len(rows)

    def get_sales_history(self, warehouse_code: Optional[str] = None, product_sku: Optional[str] = None) -> List[Dict[str, Any]]:
        return [
            r
            for r in self._records
            if (not warehouse_code or r["warehouse_code"] == warehouse_code)
            and (not product_sku or r["product_sku"] == product_sku)
        ]

    def metadata(self) -> ProviderMetadata:
        return ProviderMetadata(name="csv", category="sales_data", requires_network=False)


class GenericRestSalesDataProvider(SalesDataProvider):
    def __init__(self, base_url: str = "http://127.0.0.1:8080", endpoint_path: str = "/api/v1/orders") -> None:
        self.base_url = base_url
        self.endpoint_path = endpoint_path

    def get_sales_history(self, warehouse_code: Optional[str] = None, product_sku: Optional[str] = None) -> List[Dict[str, Any]]:
        params: Dict[str, Any] = {}
        if warehouse_code:
            params["warehouseCode"] = warehouse_code
        with SovereignNetworkGuard.create_http_client(self.base_url, timeout_seconds=10.0) as client:
            resp = client.get(self.endpoint_path, params=params)
            resp.raise_for_status()
            payload = resp.json()
            raw_items = payload.get("items", payload) if isinstance(payload, dict) else payload
            rows = [normalize_external_record("sales", item) for item in raw_items]
            if product_sku:
                rows = [r for r in rows if r.get("product_sku") == product_sku]
            return rows

    def metadata(self) -> ProviderMetadata:
        return ProviderMetadata(name="generic_rest", category="sales_data", requires_network=True)


class SyntheticTransportDataProvider(TransportDataProvider):
    def __init__(self, simulator: ParsianPakhshSimulator) -> None:
        self._simulator = simulator

    def get_shipments(self, warehouse_code: Optional[str] = None) -> List[Dict[str, Any]]:
        rows = self._simulator.generate()["shipments"]
        if not warehouse_code:
            return rows
        return [
            r
            for r in rows
            if r["source_warehouse_code"] == warehouse_code or r["destination_warehouse_code"] == warehouse_code
        ]

    def get_vehicles(self, warehouse_code: Optional[str] = None) -> List[Dict[str, Any]]:
        rows = self._simulator.generate()["vehicles"]
        if not warehouse_code:
            return rows
        return [r for r in rows if r["current_warehouse_code"] == warehouse_code or r["home_warehouse_code"] == warehouse_code]

    def metadata(self) -> ProviderMetadata:
        return ProviderMetadata(name="synthetic", category="transport_data", requires_network=False)


class CsvTransportDataProvider(TransportDataProvider):
    def __init__(self, shipments_csv: str = "") -> None:
        self._shipments: List[Dict[str, Any]] = []
        if shipments_csv.strip():
            self.import_shipments_csv(shipments_csv)

    def import_shipments_csv(self, csv_content: str) -> int:
        reader = csv.DictReader(io.StringIO(csv_content.strip()))
        rows: List[Dict[str, Any]] = []
        for raw in reader:
            norm = normalize_external_record("transport", raw)
            rows.append(
                {
                    "shipment_code": str(norm["shipment_code"]).strip(),
                    "source_warehouse_code": str(norm["source_warehouse_code"]).strip(),
                    "destination_warehouse_code": str(norm["destination_warehouse_code"]).strip(),
                    "product_sku": str(norm.get("product_sku", "PRD-001")).strip(),
                    "quantity_cartons": int(norm.get("quantity_cartons", 100)),
                    "distance_km": float(norm.get("distance_km", 100.0)),
                    "planned_transit_hours": float(norm.get("planned_transit_hours", 2.0)),
                    "actual_transit_hours": float(norm.get("actual_transit_hours", 2.0)),
                    "delay_hours": float(norm.get("delay_hours", 0.0)),
                    "transport_cost_toman": int(norm.get("transport_cost_toman", 400_000)),
                    "cost_per_carton_toman": int(norm.get("cost_per_carton_toman", 4000)),
                    "is_synthetic": True,
                }
            )
        self._shipments = rows
        return len(rows)

    def get_shipments(self, warehouse_code: Optional[str] = None) -> List[Dict[str, Any]]:
        if not warehouse_code:
            return self._shipments
        return [
            r
            for r in self._shipments
            if r["source_warehouse_code"] == warehouse_code or r["destination_warehouse_code"] == warehouse_code
        ]

    def get_vehicles(self, warehouse_code: Optional[str] = None) -> List[Dict[str, Any]]:
        return []

    def metadata(self) -> ProviderMetadata:
        return ProviderMetadata(name="csv", category="transport_data", requires_network=False)


class GenericRestTransportDataProvider(TransportDataProvider):
    def __init__(self, base_url: str = "http://127.0.0.1:8080") -> None:
        self.base_url = base_url

    def get_shipments(self, warehouse_code: Optional[str] = None) -> List[Dict[str, Any]]:
        params = {"warehouseCode": warehouse_code} if warehouse_code else {}
        with SovereignNetworkGuard.create_http_client(self.base_url, timeout_seconds=10.0) as client:
            resp = client.get("/api/v1/shipments", params=params)
            resp.raise_for_status()
            return [normalize_external_record("transport", r) for r in resp.json()]

    def get_vehicles(self, warehouse_code: Optional[str] = None) -> List[Dict[str, Any]]:
        params = {"warehouseCode": warehouse_code} if warehouse_code else {}
        with SovereignNetworkGuard.create_http_client(self.base_url, timeout_seconds=10.0) as client:
            resp = client.get("/api/v1/fleet", params=params)
            resp.raise_for_status()
            return list(resp.json())

    def metadata(self) -> ProviderMetadata:
        return ProviderMetadata(name="generic_rest", category="transport_data", requires_network=True)


class OfflineIranGeoJsonMapProvider:
    """100% offline GeoJSON FeatureCollection of 13 Parsian Pakhsh hubs and major highway corridors."""

    MAJOR_CORRIDORS = [
        ("THR-DC", "THR"),
        ("THR-DC", "KRJ"),
        ("KRJ", "RSH"),
        ("KRJ", "TBZ"),
        ("THR-DC", "QOM"),
        ("QOM", "ISF"),
        ("ISF", "SHZ"),
        ("ISF", "YZD"),
        ("YZD", "KRM"),
        ("QOM", "AHV"),
        ("THR-DC", "SMN"),
        ("SMN", "MSH"),
        ("THR", "MSH"),
    ]

    def get_geojson(self) -> Dict[str, Any]:
        hub_lookup = {h.code: h for h in IRAN_HUBS}
        features: List[Dict[str, Any]] = []
        for h in IRAN_HUBS:
            features.append(
                {
                    "type": "Feature",
                    "geometry": {"type": "Point", "coordinates": [h.longitude, h.latitude]},
                    "properties": {
                        "feature_kind": "WAREHOUSE",
                        "code": h.code,
                        "name_en": h.name_en,
                        "name_fa": h.name_fa,
                        "city_en": h.city_en,
                        "city_fa": h.city_fa,
                        "warehouse_type": h.warehouse_type,
                        "capacity_cartons": h.capacity_cartons,
                        "is_synthetic": True,
                    },
                }
            )
        for src_code, dst_code in self.MAJOR_CORRIDORS:
            s, d = hub_lookup[src_code], hub_lookup[dst_code]
            metrics = compute_corridor_metrics(src_code, dst_code)
            features.append(
                {
                    "type": "Feature",
                    "geometry": {
                        "type": "LineString",
                        "coordinates": [[s.longitude, s.latitude], [d.longitude, d.latitude]],
                    },
                    "properties": {
                        "feature_kind": "TRANSPORT_CORRIDOR",
                        "source_code": src_code,
                        "destination_code": dst_code,
                        "distance_km": metrics["distance_km"],
                        "transit_hours": metrics["transit_hours"],
                        "cost_per_carton_toman": metrics["cost_per_carton_toman"],
                        "is_synthetic": True,
                    },
                }
            )
        return {
            "type": "FeatureCollection",
            "metadata": {"provider": "offline_iran_geojson", "is_synthetic": True, "disclaimer": SYNTHETIC_BANNER},
            "features": features,
        }

    def metadata(self) -> ProviderMetadata:
        return ProviderMetadata(name="offline_iran_geojson", category="map", requires_network=False)


class SyntheticIranMatrixRoutingProvider:
    """Deterministic road distance, transit hours, and integer Toman cost matrix across all 13 hubs."""

    def get_route(self, source_code: str, destination_code: str) -> Dict[str, Any]:
        return compute_corridor_metrics(source_code, destination_code)

    def get_all_corridors(self) -> List[Dict[str, Any]]:
        out: List[Dict[str, Any]] = []
        for s in IRAN_HUBS:
            for d in IRAN_HUBS:
                if s.code != d.code:
                    out.append(compute_corridor_metrics(s.code, d.code))
        return out

    def metadata(self) -> ProviderMetadata:
        return ProviderMetadata(name="synthetic_iran_matrix", category="routing", requires_network=False)


class InMemoryDomainEventPublisher:
    def __init__(self) -> None:
        self.events: List[Dict[str, Any]] = []

    def publish(self, event_type: str, payload: Dict[str, Any], correlation_id: str = "") -> Dict[str, Any]:
        envelope = {
            "event_type": event_type,
            "correlation_id": correlation_id,
            "published_at": datetime.now(timezone.utc).isoformat(),
            "payload": payload,
        }
        self.events.append(envelope)
        return envelope

    def metadata(self) -> ProviderMetadata:
        return ProviderMetadata(name="in_memory", category="event_publisher", requires_network=False)


class InAppAlertNotificationProvider:
    def __init__(self) -> None:
        self.notifications: List[Dict[str, Any]] = []

    def notify(self, severity: str, title: str, message: str, metadata: Optional[Dict[str, Any]] = None) -> Dict[str, Any]:
        record = {
            "severity": severity,
            "title": title,
            "message": message,
            "metadata": metadata or {},
            "sent_at": datetime.now(timezone.utc).isoformat(),
        }
        self.notifications.append(record)
        return record

    def metadata(self) -> ProviderMetadata:
        return ProviderMetadata(name="in_app", category="notification", requires_network=False)


class LoggingWebhookNotificationProvider(InAppAlertNotificationProvider):
    def notify(self, severity: str, title: str, message: str, metadata: Optional[Dict[str, Any]] = None) -> Dict[str, Any]:
        rec = super().notify(severity, title, message, metadata)
        logger.info("PulseRoute notification [%s] %s: %s", severity, title, message)
        return rec

    def metadata(self) -> ProviderMetadata:
        return ProviderMetadata(name="logging_webhook", category="notification", requires_network=False)
