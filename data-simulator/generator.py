"""
SYNTHETIC DATA ENGINE — Parsian Pakhsh Co. (شرکت پخش پارسیان)
Explicitly SYNTHETIC Iranian FMCG distribution network simulator.
Contains ZERO real corporate or Golrang data.
"""
from __future__ import annotations

import math
from dataclasses import dataclass
from datetime import date, datetime, timedelta, timezone
from typing import Any, Dict, List, Optional, Tuple

import numpy as np

PARSIAN_PAKHSH_COMPANY_EN = "Parsian Pakhsh Co. (SYNTHETIC)"
PARSIAN_PAKHSH_COMPANY_FA = "شرکت پخش پارسیان (داده‌های آزمایشی و مصنوعی)"
SYNTHETIC_BANNER = (
    "SYNTHETIC DATASET — Fictional Parsian Pakhsh Co. (شرکت پخش پارسیان) "
    "Iranian FMCG Distribution Network. Contains zero real corporate data."
)

DEFAULT_REFERENCE_DATE = date(2026, 12, 12)


@dataclass(frozen=True)
class HubSpec:
    code: str
    name_en: str
    name_fa: str
    city_en: str
    city_fa: str
    warehouse_type: str
    latitude: float
    longitude: float
    capacity_cartons: int
    operating_cost_per_carton_toman: int
    population_weight: float
    lead_time_days: float


IRAN_HUBS: List[HubSpec] = [
    HubSpec("THR-DC", "Tehran Central DC", "مرکز توزیع مرکزی تهران", "Tehran", "تهران", "CENTRAL_DC", 35.6892, 51.3890, 140000, 1200, 2.10, 1.5),
    HubSpec("THR", "Tehran Regional Hub", "مرکز منطقه‌ای تهران", "Tehran", "تهران", "REGIONAL_WAREHOUSE", 35.7219, 51.3347, 68000, 1350, 1.95, 1.5),
    HubSpec("KRJ", "Karaj Regional Hub", "مرکز منطقه‌ای کرج", "Karaj", "کرج", "REGIONAL_WAREHOUSE", 35.8400, 50.9391, 42000, 1250, 1.30, 1.5),
    HubSpec("QOM", "Qom Regional Hub", "مرکز منطقه‌ای قم", "Qom", "قم", "REGIONAL_WAREHOUSE", 34.6416, 50.8746, 34000, 1150, 0.95, 1.8),
    HubSpec("SMN", "Semnan Regional Hub", "مرکز منطقه‌ای سمنان", "Semnan", "سمنان", "REGIONAL_WAREHOUSE", 35.5769, 53.3970, 32000, 1100, 0.78, 2.0),
    HubSpec("MSH", "Mashhad Regional Hub", "مرکز منطقه‌ای مشهد", "Mashhad", "مشهد", "REGIONAL_WAREHOUSE", 36.2972, 59.6067, 58000, 1300, 1.68, 2.5),
    HubSpec("ISF", "Isfahan Regional Hub", "مرکز منطقه‌ای اصفهان", "Isfahan", "اصفهان", "REGIONAL_WAREHOUSE", 32.6539, 51.6660, 52000, 1250, 1.48, 2.0),
    HubSpec("SHZ", "Shiraz Regional Hub", "مرکز منطقه‌ای شیراز", "Shiraz", "شیراز", "REGIONAL_WAREHOUSE", 29.5926, 52.5836, 46000, 1250, 1.32, 2.5),
    HubSpec("TBZ", "Tabriz Regional Hub", "مرکز منطقه‌ای تبریز", "Tabriz", "تبریز", "REGIONAL_WAREHOUSE", 38.0962, 46.2738, 45000, 1280, 1.28, 2.2),
    HubSpec("KRM", "Kerman Regional Hub", "مرکز منطقه‌ای کرمان", "Kerman", "کرمان", "REGIONAL_WAREHOUSE", 30.2839, 57.0834, 34000, 1200, 0.92, 2.8),
    HubSpec("RSH", "Rasht Regional Hub", "مرکز منطقه‌ای رشت", "Rasht", "رشت", "REGIONAL_WAREHOUSE", 37.2808, 49.5832, 36000, 1220, 1.04, 1.8),
    HubSpec("AHV", "Ahvaz Regional Hub", "مرکز منطقه‌ای اهواز", "Ahvaz", "اهواز", "REGIONAL_WAREHOUSE", 31.3183, 48.6706, 40000, 1260, 1.18, 2.5),
    HubSpec("YZD", "Yazd Regional Hub", "مرکز منطقه‌ای یزد", "Yazd", "یزد", "REGIONAL_WAREHOUSE", 31.8974, 54.3569, 30000, 1150, 0.86, 2.2),
]

HUB_MAP: Dict[str, HubSpec] = {h.code: h for h in IRAN_HUBS}

# Explicit highway corridor overrides: (src, dst) -> (distance_km, transit_hours, cost_per_carton_toman)
CORRIDOR_OVERRIDES: Dict[Tuple[str, str], Tuple[float, float, int]] = {
    ("SMN", "MSH"): (675.0, 9.5, 4000),
    ("MSH", "SMN"): (675.0, 9.5, 4000),
    ("THR", "MSH"): (895.0, 11.5, 6000),
    ("MSH", "THR"): (895.0, 11.5, 6000),
    ("THR-DC", "MSH"): (905.0, 11.8, 6000),
    ("MSH", "THR-DC"): (905.0, 11.8, 6000),
    ("THR-DC", "SMN"): (220.0, 3.2, 2100),
    ("SMN", "THR-DC"): (220.0, 3.2, 2100),
    ("THR-DC", "THR"): (24.0, 1.0, 900),
    ("THR", "THR-DC"): (24.0, 1.0, 900),
    ("THR-DC", "KRJ"): (48.0, 1.3, 1200),
    ("THR-DC", "QOM"): (148.0, 2.2, 1800),
    ("THR-DC", "ISF"): (445.0, 5.8, 3200),
    ("THR-DC", "SHZ"): (925.0, 12.2, 6200),
    ("THR-DC", "TBZ"): (630.0, 8.2, 4300),
    ("THR-DC", "RSH"): (328.0, 4.6, 2700),
    ("THR-DC", "AHV"): (820.0, 10.8, 5600),
    ("THR-DC", "YZD"): (625.0, 8.0, 4200),
    ("THR-DC", "KRM"): (985.0, 13.0, 6600),
    ("ISF", "YZD"): (320.0, 4.2, 2600),
    ("YZD", "KRM"): (365.0, 4.8, 2900),
    ("ISF", "SHZ"): (485.0, 6.4, 3500),
}

CATEGORIES_SPEC: List[Dict[str, Any]] = [
    {"code": "CAT-01", "name_en": "Edible Oils", "name_fa": "روغن‌های خوراکی", "perishable": False, "shelf_life_days": 365, "cold_chain_required": False, "nowruz": 1.45, "summer": 1.00, "autumn": 1.20},
    {"code": "CAT-02", "name_en": "Chilled Dairy", "name_fa": "لبنیات تازه یخچالی", "perishable": True, "shelf_life_days": 21, "cold_chain_required": True, "nowruz": 1.15, "summer": 1.28, "autumn": 1.05},
    {"code": "code_placeholder", "name_en": "", "name_fa": "", "perishable": False, "shelf_life_days": 365, "cold_chain_required": False, "nowruz": 1.0, "summer": 1.0, "autumn": 1.0},
]

# Full 20 FMCG categories for Parsian Pakhsh Co. (SYNTHETIC)
PRODUCT_CATEGORIES: List[Dict[str, Any]] = [
    {"code": "CAT-01", "name_en": "Edible Oils", "name_fa": "روغن‌های خوراکی", "perishable": False, "shelf_life_days": 365, "cold_chain_required": False, "nowruz": 1.45, "summer": 1.02, "autumn": 1.22},
    {"code": "CAT-02", "name_en": "Chilled Dairy", "name_fa": "لبنیات تازه یخچالی", "perishable": True, "shelf_life_days": 21, "cold_chain_required": True, "nowruz": 1.12, "summer": 1.28, "autumn": 1.05},
    {"code": "CAT-03", "name_en": "Beverages & Juices", "name_fa": "نوشیدنی و آبمیوه", "perishable": False, "shelf_life_days": 270, "cold_chain_required": False, "nowruz": 1.38, "summer": 1.48, "autumn": 0.95},
    {"code": "CAT-04", "name_en": "Tea & Infusions", "name_fa": "چای و دمنوش", "perishable": False, "shelf_life_days": 540, "cold_chain_required": False, "nowruz": 1.42, "summer": 0.92, "autumn": 1.25},
    {"code": "CAT-05", "name_en": "Rice, Pasta & Grains", "name_fa": "برنج، ماکارونی و غلات", "perishable": False, "shelf_life_days": 365, "cold_chain_required": False, "nowruz": 1.35, "summer": 1.00, "autumn": 1.24},
    {"code": "CAT-06", "name_en": "Frozen Ready Meals", "name_fa": "غذاهای منجمد آماده", "perishable": True, "shelf_life_days": 90, "cold_chain_required": True, "nowruz": 1.08, "summer": 1.15, "autumn": 1.18},
    {"code": "CAT-07", "name_en": "Canned Foods", "name_fa": "کنسروجات", "perishable": False, "shelf_life_days": 730, "cold_chain_required": False, "nowruz": 1.20, "summer": 1.18, "autumn": 1.15},
    {"code": "CAT-08", "name_en": "Laundry Detergents", "name_fa": "شوینده‌های لباس", "perishable": False, "shelf_life_days": 730, "cold_chain_required": False, "nowruz": 1.50, "summer": 1.05, "autumn": 1.08},
    {"code": "CAT-09", "name_en": "Household Cleaners", "name_fa": "پاک‌کننده‌های خانگی", "perishable": False, "shelf_life_days": 730, "cold_chain_required": False, "nowruz": 1.55, "summer": 1.02, "autumn": 1.05},
    {"code": "CAT-10", "name_en": "Personal Care & Soap", "name_fa": "بهداشت فردی و صابون", "perishable": False, "shelf_life_days": 540, "cold_chain_required": False, "nowruz": 1.22, "summer": 1.25, "autumn": 1.06},
    {"code": "CAT-11", "name_en": "Paper & Hygiene", "name_fa": "محصولات سلولزی و دستمال", "perishable": False, "shelf_life_days": 730, "cold_chain_required": False, "nowruz": 1.32, "summer": 1.04, "autumn": 1.16},
    {"code": "CAT-12", "name_en": "Confectionery & Sweets", "name_fa": "شیرینی و شکلات", "perishable": False, "shelf_life_days": 240, "cold_chain_required": False, "nowruz": 1.60, "summer": 0.90, "autumn": 1.14},
    {"code": "CAT-13", "name_en": "Savory Snacks & Nuts", "name_fa": "اسنک و خشکبار", "perishable": False, "shelf_life_days": 180, "cold_chain_required": False, "nowruz": 1.52, "summer": 1.10, "autumn": 1.10},
    {"code": "CAT-14", "name_en": "Tomato Paste & Sauces", "name_fa": "رب گوجه‌فرنگی و سس‌ها", "perishable": False, "shelf_life_days": 365, "cold_chain_required": False, "nowruz": 1.28, "summer": 1.08, "autumn": 1.20},
    {"code": "CAT-15", "name_en": "Artisanal Cheese & Butter", "name_fa": "پنیر و کره یخچالی", "perishable": True, "shelf_life_days": 45, "cold_chain_required": True, "nowruz": 1.18, "summer": 1.10, "autumn": 1.15},
    {"code": "CAT-16", "name_en": "UHT Milk & Cream", "name_fa": "شیر و خامه استریل", "perishable": False, "shelf_life_days": 180, "cold_chain_required": False, "nowruz": 1.25, "summer": 1.12, "autumn": 1.18},
    {"code": "CAT-17", "name_en": "Spices & Condiments", "name_fa": "ادویه و چاشنی", "perishable": False, "shelf_life_days": 540, "cold_chain_required": False, "nowruz": 1.34, "summer": 1.02, "autumn": 1.22},
    {"code": "CAT-18", "name_en": "Baby Care", "name_fa": "محصولات کودک", "perishable": False, "shelf_life_days": 540, "cold_chain_required": False, "nowruz": 1.10, "summer": 1.08, "autumn": 1.08},
    {"code": "CAT-19", "name_en": "Legumes & Pulses", "name_fa": "حبوبات بسته‌بندی", "perishable": False, "shelf_life_days": 540, "cold_chain_required": False, "nowruz": 1.24, "summer": 0.94, "autumn": 1.28},
    {"code": "CAT-20", "name_en": "Mineral Water", "name_fa": "آب معدنی", "perishable": False, "shelf_life_days": 365, "cold_chain_required": False, "nowruz": 1.22, "summer": 1.55, "autumn": 0.96},
]


def _haversine_km(lat1: float, lon1: float, lat2: float, lon2: float) -> float:
    r = 6371.0
    p1, p2 = math.radians(lat1), math.radians(lat2)
    dp = math.radians(lat2 - lat1)
    dl = math.radians(lon2 - lon1)
    a = math.sin(dp / 2) ** 2 + math.cos(p1) * math.cos(p2) * math.sin(dl / 2) ** 2
    return 2 * r * math.asin(math.sqrt(a))


def compute_corridor_metrics(src_code: str, dst_code: str) -> Dict[str, Any]:
    """Deterministic road distance (km), transit hours, and integer Toman shipping costs."""
    if src_code == dst_code:
        return {
            "source_warehouse_code": src_code,
            "destination_warehouse_code": dst_code,
            "distance_km": 0.0,
            "transit_hours": 0.0,
            "cost_per_carton_toman": 0,
            "fixed_vehicle_cost_toman": 0,
        }
    override = CORRIDOR_OVERRIDES.get((src_code, dst_code)) or CORRIDOR_OVERRIDES.get((dst_code, src_code))
    if override is not None:
        dist_km, transit_h, cost_per_carton = override
    else:
        s, d = HUB_MAP[src_code], HUB_MAP[dst_code]
        dist_km = round(_haversine_km(s.latitude, s.longitude, d.latitude, d.longitude) * 1.28, 1)
        transit_h = round(max(1.2, dist_km / 72.0 + 0.6), 1)
        cost_per_carton = int(round((950 + dist_km * 5.6) / 100.0) * 100)
    fixed_vehicle_cost = int(round((1_800_000 + dist_km * 12_500) / 50_000.0) * 50_000)
    return {
        "source_warehouse_code": src_code,
        "destination_warehouse_code": dst_code,
        "distance_km": float(dist_km),
        "transit_hours": float(transit_h),
        "cost_per_carton_toman": int(cost_per_carton),
        "fixed_vehicle_cost_toman": int(fixed_vehicle_cost),
    }


def build_mashhad_shortage_fixture() -> Dict[str, Any]:
    """
    Canonical Section 22 Mashhad Shortage Acceptance Fixture (SYNTHETIC).
    - Forecast demand: 5,000 cartons; Available: 1,800 cartons; Inbound: 0 -> Shortage: 3,200 cartons.
    - Semnan (SMN): 2,500 transferable cartons @ 4,000 Toman/carton.
    - Tehran (THR): 4,000 transferable cartons @ 6,000 Toman/carton.
    - Expected CP-SAT OPTIMAL: 2,500 SMN + 700 THR = 14,200,000 Toman (saves 5,000,000 Toman vs 19,200,000 Toman).
    """
    return {
        "is_synthetic": True,
        "company": PARSIAN_PAKHSH_COMPANY_EN,
        "destination_warehouse": "MSH",
        "product_sku": "PRD-001",
        "forecast_demand_cartons": 5000,
        "available_cartons": 1800,
        "inbound_cartons": 0,
        "required_shortage_cartons": 3200,
        "destination_free_capacity_cartons": 22000,
        "max_delivery_hours": 24.0,
        "time_limit_seconds": 5.0,
        "sources": [
            {
                "warehouse_code": "SMN",
                "on_hand_cartons": 3100,
                "reserved_cartons": 0,
                "safety_stock_cartons": 600,
                "cost_per_carton_toman": 4000,
                "fixed_vehicle_cost_toman": 0,
                "vehicle_capacity_cartons": 1000,
                "available_vehicles": 4,
                "distance_km": 675.0,
                "transit_hours": 9.5,
                "cold_chain_capable": True,
            },
            {
                "warehouse_code": "THR",
                "on_hand_cartons": 5000,
                "reserved_cartons": 0,
                "safety_stock_cartons": 1000,
                "cost_per_carton_toman": 6000,
                "fixed_vehicle_cost_toman": 0,
                "vehicle_capacity_cartons": 1000,
                "available_vehicles": 6,
                "distance_km": 895.0,
                "transit_hours": 11.5,
                "cold_chain_capable": True,
            },
        ],
    }


class ParsianPakhshSimulator:
    """
    Deterministic, seed-reproducible synthetic FMCG data generator for Parsian Pakhsh Co.
    Supports 'default' (13 hubs, 100 products, 500 customers, 50 vehicles, 365 days)
    and 'ci' (13 hubs, 20 products, 60 customers, 15 vehicles, 365 days).
    """

    def __init__(
        self,
        profile: str = "default",
        seed: int = 42,
        reference_date: date = DEFAULT_REFERENCE_DATE,
    ) -> None:
        if profile not in ("default", "ci"):
            raise ValueError(f"Unsupported simulation profile: {profile!r}. Expected 'default' or 'ci'.")
        self.profile = profile
        self.seed = int(seed)
        self.reference_date = reference_date
        self.mashhad_crisis_active = True
        self._cache: Optional[Dict[str, Any]] = None

    def reseed(self, seed: int, profile: Optional[str] = None) -> Dict[str, Any]:
        self.seed = int(seed)
        if profile is not None:
            if profile not in ("default", "ci"):
                raise ValueError(f"Unsupported simulation profile: {profile!r}")
            self.profile = profile
        self._cache = None
        return self.generate()

    def set_mashhad_crisis(self, active: bool = True) -> Dict[str, Any]:
        self.mashhad_crisis_active = active
        self._cache = None
        return self.generate()

    def generate(self) -> Dict[str, Any]:
        if self._cache is not None:
            return self._cache

        rng = np.random.default_rng(self.seed)
        num_products = 100 if self.profile == "default" else 20
        num_customers = 500 if self.profile == "default" else 60
        num_vehicles = 50 if self.profile == "default" else 15
        history_days = 365

        warehouses = self._build_warehouses()
        categories = [dict(c, is_synthetic=True) for c in PRODUCT_CATEGORIES]
        products = self._build_products(num_products, rng)
        customers = self._build_customers(num_customers, rng)
        vehicles = self._build_vehicles(num_vehicles, rng)
        routing_matrix = self._build_routing_matrix()

        (
            sales_history,
            inventory_ledger,
            inventory_items,
            inventory_movements,
            customer_orders,
        ) = self._simulate_365d_operations(products, customers, history_days, rng)

        shipments = self._build_shipments(products, vehicles, rng)

        dataset = {
            "metadata": {
                "is_synthetic": True,
                "company_en": PARSIAN_PAKHSH_COMPANY_EN,
                "company_fa": PARSIAN_PAKHSH_COMPANY_FA,
                "disclaimer": SYNTHETIC_BANNER,
                "profile": self.profile,
                "seed": self.seed,
                "reference_date": self.reference_date.isoformat(),
                "history_days": history_days,
                "mashhad_crisis_active": self.mashhad_crisis_active,
                "counts": {
                    "warehouses": len(warehouses),
                    "categories": len(categories),
                    "products": len(products),
                    "customers": len(customers),
                    "vehicles": len(vehicles),
                    "sales_history_rows": len(sales_history),
                    "inventory_items": len(inventory_items),
                    "shipments": len(shipments),
                },
            },
            "warehouses": warehouses,
            "categories": categories,
            "products": products,
            "customers": customers,
            "vehicles": vehicles,
            "routing_matrix": routing_matrix,
            "sales_history": sales_history,
            "inventory_ledger": inventory_ledger,
            "inventory_items": inventory_items,
            "inventory_movements": inventory_movements,
            "customer_orders": customer_orders,
            "shipments": shipments,
            "mashhad_shortage_fixture": build_mashhad_shortage_fixture(),
        }
        self._cache = dataset
        return dataset

    def _build_warehouses(self) -> List[Dict[str, Any]]:
        rows: List[Dict[str, Any]] = []
        for idx, h in enumerate(IRAN_HUBS, start=1):
            rows.append(
                {
                    "id": idx,
                    "code": h.code,
                    "name_en": h.name_en,
                    "name_fa": h.name_fa,
                    "city_en": h.city_en,
                    "city_fa": h.city_fa,
                    "warehouse_type": h.warehouse_type,
                    "latitude": h.latitude,
                    "longitude": h.longitude,
                    "capacity_cartons": h.capacity_cartons,
                    "operating_cost_per_carton_toman": h.operating_cost_per_carton_toman,
                    "population_weight": h.population_weight,
                    "lead_time_days": h.lead_time_days,
                    "is_synthetic": True,
                }
            )
        return rows

    def _build_products(self, num_products: int, rng: np.random.Generator) -> List[Dict[str, Any]]:
        variant_labels_en = ["Classic", "Family Pack", "Premium", "Gold", "Economy"]
        variant_labels_fa = ["کلاسیک", "خانواده", "ویژه", "طلایی", "اقتصادی"]
        products: List[Dict[str, Any]] = []

        for idx in range(1, num_products + 1):
            cat = PRODUCT_CATEGORIES[(idx - 1) % len(PRODUCT_CATEGORIES)]
            variant_idx = ((idx - 1) // len(PRODUCT_CATEGORIES)) % len(variant_labels_en)
            sku = f"PRD-{idx:03d}"
            if idx == 1:
                name_en = "Parsian Canola Cooking Oil 1.8L (SYNTHETIC)"
                name_fa = "روغن کانولا پارسیان ۱.۸ لیتری (آزمایشی)"
                unit_price = 480_000
                unit_cost = 360_000
                base_daily_cartons = 36.0
                promo_active = True
                promo_discount = 15.0
            else:
                v_en = variant_labels_en[variant_idx]
                v_fa = variant_labels_fa[variant_idx]
                name_en = f"Parsian {cat['name_en']} {v_en} #{idx:03d}"
                name_fa = f"{cat['name_fa']} پارسیان مدل {v_fa} کد {idx:03d}"
                unit_price = int(rng.integers(180, 960)) * 1000
                unit_cost = int(round(unit_price * float(rng.uniform(0.68, 0.80)) / 1000.0)) * 1000
                base_daily_cartons = float(np.round(rng.uniform(14.0, 42.0), 2))
                promo_active = bool(rng.random() < 0.22)
                promo_discount = float(rng.choice([10.0, 15.0, 20.0])) if promo_active else 0.0

            products.append(
                {
                    "id": idx,
                    "sku": sku,
                    "name_en": name_en,
                    "name_fa": name_fa,
                    "category_code": cat["code"],
                    "category_name_en": cat["name_en"],
                    "category_name_fa": cat["name_fa"],
                    "unit_price_toman": unit_price,
                    "unit_cost_toman": unit_cost,
                    "units_per_carton": 12 if not cat["perishable"] else 8,
                    "weight_kg_per_carton": float(np.round(rng.uniform(4.5, 11.5), 1)),
                    "perishable": bool(cat["perishable"]),
                    "shelf_life_days": int(cat["shelf_life_days"]),
                    "cold_chain_required": bool(cat["cold_chain_required"]),
                    "promo_active": promo_active,
                    "promo_discount_pct": promo_discount,
                    "base_daily_cartons": base_daily_cartons,
                    "is_synthetic": True,
                }
            )
        return products

    def _build_customers(self, num_customers: int, rng: np.random.Generator) -> List[Dict[str, Any]]:
        tiers = ["HYPERMARKET", "SUPERMARKET", "REGIONAL_CHAIN", "CONVENIENCE"]
        tier_probs = [0.12, 0.34, 0.22, 0.32]
        weights = np.array([h.population_weight for h in IRAN_HUBS], dtype=float)
        weights /= weights.sum()
        customers: List[Dict[str, Any]] = []
        for idx in range(1, num_customers + 1):
            hub = IRAN_HUBS[int(rng.choice(len(IRAN_HUBS), p=weights))]
            tier = str(rng.choice(tiers, p=tier_probs))
            lat = round(hub.latitude + float(rng.normal(0.0, 0.06)), 5)
            lon = round(hub.longitude + float(rng.normal(0.0, 0.06)), 5)
            code = f"CUST-{idx:04d}"
            customers.append(
                {
                    "id": idx,
                    "customer_code": code,
                    "name_en": f"Parsian Retail Partner {hub.city_en} #{idx:04d}",
                    "name_fa": f"فروشگاه طرف قرارداد پارسیان {hub.city_fa} {idx:04d}",
                    "city_en": hub.city_en,
                    "city_fa": hub.city_fa,
                    "assigned_warehouse_code": hub.code,
                    "tier": tier,
                    "latitude": lat,
                    "longitude": lon,
                    "is_synthetic": True,
                }
            )
        return customers

    def _build_vehicles(self, num_vehicles: int, rng: np.random.Generator) -> List[Dict[str, Any]]:
        specs = [
            ("HEAVY_TRUCK", 1000, False, 2_500_000, 28_000),
            ("MEDIUM_TRUCK", 600, False, 1_800_000, 21_000),
            ("REFRIGERATED_TRUCK", 750, True, 3_100_000, 34_000),
            ("VAN", 250, False, 950_000, 13_000),
        ]
        vehicles: List[Dict[str, Any]] = []
        for idx in range(1, num_vehicles + 1):
            hub = IRAN_HUBS[(idx - 1) % len(IRAN_HUBS)]
            v_type, cap, cold, fixed_cost, km_cost = specs[(idx - 1) % len(specs)]
            status = "AVAILABLE" if idx % 7 != 0 else "IN_TRANSIT"
            vehicles.append(
                {
                    "id": idx,
                    "vehicle_code": f"VEH-{idx:03d}",
                    "plate_number": f"{11 + (idx % 77)}-A-{310 + idx}-IR{10 + (idx % 80)}",
                    "vehicle_type": v_type,
                    "home_warehouse_code": hub.code,
                    "current_warehouse_code": hub.code,
                    "capacity_cartons": cap,
                    "cold_chain_capable": cold,
                    "fixed_dispatch_cost_toman": fixed_cost,
                    "cost_per_km_toman": km_cost,
                    "status": status,
                    "utilization_pct": round(float(rng.uniform(62.0, 89.0)), 1),
                    "is_synthetic": True,
                }
            )
        return vehicles

    def _build_routing_matrix(self) -> List[Dict[str, Any]]:
        matrix: List[Dict[str, Any]] = []
        for s in IRAN_HUBS:
            for d in IRAN_HUBS:
                if s.code != d.code:
                    matrix.append(compute_corridor_metrics(s.code, d.code))
        return matrix

    def _select_active_assortment(self, products: List[Dict[str, Any]]) -> List[Tuple[HubSpec, Dict[str, Any]]]:
        """
        In 'ci' profile (20 SKUs): top 8 core SKUs across all 13 hubs + remaining 12 distributed -> ~182 series.
        In 'default' profile (100 SKUs): top 12 national SKUs across all 13 hubs + remaining 88 across 3 regional hubs each -> 420 series.
        Every single warehouse and every single product has full 365-day sales & inventory conservation history!
        """
        pairs: List[Tuple[HubSpec, Dict[str, Any]]] = []
        seen = set()
        core_count = 12 if self.profile == "default" else 8
        for p_idx, prod in enumerate(products):
            if p_idx < core_count:
                for hub in IRAN_HUBS:
                    key = (hub.code, prod["sku"])
                    if key not in seen:
                        seen.add(key)
                        pairs.append((hub, prod))
            else:
                # Always stocked at THR-DC plus 2 deterministic regional hubs
                assigned_hubs = [
                    IRAN_HUBS[0],
                    IRAN_HUBS[1 + (p_idx % 12)],
                    IRAN_HUBS[1 + ((p_idx + 5) % 12)],
                ]
                for hub in assigned_hubs:
                    key = (hub.code, prod["sku"])
                    if key not in seen:
                        seen.add(key)
                        pairs.append((hub, prod))
        return pairs

    def _simulate_365d_operations(
        self,
        products: List[Dict[str, Any]],
        customers: List[Dict[str, Any]],
        history_days: int,
        rng: np.random.Generator,
    ) -> Tuple[
        List[Dict[str, Any]],
        List[Dict[str, Any]],
        List[Dict[str, Any]],
        List[Dict[str, Any]],
        List[Dict[str, Any]],
    ]:
        start_date = self.reference_date - timedelta(days=history_days - 1)
        dates = [start_date + timedelta(days=d) for d in range(history_days)]
        date_strs = [d.isoformat() for d in dates]
        doy_arr = np.array([d.timetuple().tm_yday for d in dates], dtype=float)
        # Python weekday(): Monday=0 ... Wednesday=2, Thursday=3, Friday=4, Saturday=5, Sunday=6
        dow_arr = np.array([d.weekday() for d in dates], dtype=int)
        # Iranian retail replenishment cycle: Sat(5)=1.15, Sun(6)=1.02, Mon(0)=0.98, Tue(1)=1.04, Wed(2)=1.26, Thu(3)=1.32, Fri(4)=0.63
        iran_dow_weights = np.array([0.98, 1.04, 1.26, 1.32, 0.63, 1.15, 1.02], dtype=float)
        dow_mult = iran_dow_weights[dow_arr]

        is_nowruz = ((doy_arr >= 64) & (doy_arr <= 92)).astype(float)
        is_summer = ((doy_arr >= 165) & (doy_arr <= 245)).astype(float)
        is_autumn = ((doy_arr >= 255) & (doy_arr <= 305)).astype(float)
        annual_harmonic = 1.0 + 0.08 * np.sin(2.0 * np.pi * doy_arr / 365.25)

        cat_lookup = {c["code"]: c for c in PRODUCT_CATEGORIES}
        pairs = self._select_active_assortment(products)

        sales_history: List[Dict[str, Any]] = []
        inventory_ledger: List[Dict[str, Any]] = []
        inventory_items: List[Dict[str, Any]] = []
        inventory_movements: List[Dict[str, Any]] = []
        customer_orders: List[Dict[str, Any]] = []

        customers_by_wh: Dict[str, List[Dict[str, Any]]] = {}
        for c in customers:
            customers_by_wh.setdefault(c["assigned_warehouse_code"], []).append(c)

        movement_seq = 1
        order_seq = 1

        for item_idx, (hub, prod) in enumerate(pairs, start=1):
            cat = cat_lookup[prod["category_code"]]
            seasonal = (
                annual_harmonic
                * (1.0 + (cat["nowruz"] - 1.0) * is_nowruz)
                * (1.0 + (cat["summer"] - 1.0) * is_summer)
                * (1.0 + (cat["autumn"] - 1.0) * is_autumn)
            )

            # Scheduled 7-day promotional campaigns every ~50 days with deterministic phase
            phase = (item_idx * 11) % 45
            promo_flags = (((np.arange(history_days) + phase) % 48) < 7)
            discount_pct = np.where(promo_flags, float(rng.choice([12.0, 15.0, 20.0, 25.0])), 0.0)
            # Slight quarterly inflation drift + promo discount
            inflation_drift = 1.0 + 0.10 * (np.arange(history_days) / float(history_days))
            daily_price = np.round((prod["unit_price_toman"] * inflation_drift * (1.0 - discount_pct / 100.0)) / 1000.0) * 1000
            daily_price_int = daily_price.astype(int)

            # Promo lift + price elasticity
            promo_lift = 1.0 + (discount_pct / 100.0) * 2.35
            base_scale = prod["base_daily_cartons"] * hub.population_weight
            expected_demand = base_scale * dow_mult * seasonal * promo_lift

            # Autoregressive AR(1) operational momentum + Gaussian noise so lag/rolling features carry true predictive value
            ar_shock = np.zeros(history_days, dtype=float)
            eps = rng.normal(0.0, 0.085, size=history_days)
            for t in range(1, history_days):
                ar_shock[t] = 0.45 * ar_shock[t - 1] + eps[t]
            true_demand = np.maximum(1, np.rint(expected_demand * (1.0 + ar_shock))).astype(int)

            # Per-SKU warehouse capacity allocation & safety stock
            max_sku_cap = max(600, int(hub.capacity_cartons // 14))
            mean_daily = max(10, int(np.mean(true_demand)))
            safety_stock = max(40, int(round(mean_daily * 2.2)))
            reorder_point = safety_stock + int(round(mean_daily * (hub.lead_time_days + 1.2)))
            order_up_to = min(max_sku_cap, reorder_point + int(round(mean_daily * 5.0)))

            # Simulate strict daily inventory conservation: opening + inbound - outbound == closing
            opening = int(min(max_sku_cap, reorder_point + mean_daily * 2))
            pending_replenishment_day = -1
            pending_replenishment_qty = 0
            # Inject 3 supplier disruption windows so genuine stockouts occur (~5-8% of days)
            disruption_starts = {95 + (item_idx % 20), 205 + (item_idx % 25), 315 + (item_idx % 18)}

            last_closing = opening
            for t in range(history_days):
                in_disruption = any(ds <= t <= ds + 4 for ds in disruption_starts)
                inbound = 0
                if pending_replenishment_day == t:
                    if not in_disruption:
                        inbound = min(pending_replenishment_qty, max(0, max_sku_cap - opening))
                    pending_replenishment_day = -1
                    pending_replenishment_qty = 0

                available_today = opening + inbound
                req_demand = int(true_demand[t])
                if available_today < req_demand:
                    observed_sales = available_today
                    stockout_occurred = True
                else:
                    observed_sales = req_demand
                    stockout_occurred = False

                shortfall = req_demand - observed_sales
                outbound = observed_sales
                closing = opening + inbound - outbound
                # Strict conservation invariant check
                assert opening + inbound - outbound == closing and closing >= 0

                if closing <= reorder_point and pending_replenishment_day < 0:
                    lead_days = max(1, int(round(hub.lead_time_days))) + (2 if in_disruption else 0)
                    if t + lead_days < history_days:
                        pending_replenishment_day = t + lead_days
                        pending_replenishment_qty = max(mean_daily * 4, order_up_to - closing)

                rec_date = date_strs[t]
                sales_history.append(
                    {
                        "date": rec_date,
                        "warehouse_code": hub.code,
                        "product_sku": prod["sku"],
                        "category_code": prod["category_code"],
                        "perishable": prod["perishable"],
                        "unit_price_toman": int(daily_price_int[t]),
                        "promo_active": bool(promo_flags[t]),
                        "promo_discount_pct": float(discount_pct[t]),
                        "observed_sales_cartons": int(observed_sales),
                        "true_demand_cartons": int(req_demand),
                        "stockout_shortfall_cartons": int(shortfall),
                        "stockout_occurred": stockout_occurred,
                        "opening_cartons": int(opening),
                        "inbound_cartons": int(inbound),
                        "outbound_cartons": int(outbound),
                        "closing_cartons": int(closing),
                        "safety_stock_cartons": int(safety_stock),
                        "is_synthetic": True,
                    }
                )

                # Keep last 14 days of detailed ledger & sample orders to keep memory crisp while full 365d conservation is in sales_history
                if t >= history_days - 14:
                    inventory_ledger.append(
                        {
                            "date": rec_date,
                            "warehouse_code": hub.code,
                            "product_sku": prod["sku"],
                            "opening_cartons": int(opening),
                            "inbound_cartons": int(inbound),
                            "outbound_cartons": int(outbound),
                            "closing_cartons": int(closing),
                        }
                    )
                    if inbound > 0 and len(inventory_movements) < 400:
                        inventory_movements.append(
                            {
                                "movement_code": f"MOV-{movement_seq:05d}",
                                "warehouse_code": hub.code,
                                "product_sku": prod["sku"],
                                "movement_type": "INBOUND_REPLENISHMENT",
                                "delta_cartons": int(inbound),
                                "balance_after_cartons": int(opening + inbound),
                                "occurred_at": f"{rec_date}T08:00:00Z",
                            }
                        )
                        movement_seq += 1
                    if outbound > 0 and len(inventory_movements) < 400:
                        inventory_movements.append(
                            {
                                "movement_code": f"MOV-{movement_seq:05d}",
                                "warehouse_code": hub.code,
                                "product_sku": prod["sku"],
                                "movement_type": "OUTBOUND_SALE",
                                "delta_cartons": -int(outbound),
                                "balance_after_cartons": int(closing),
                                "occurred_at": f"{rec_date}T17:00:00Z",
                            }
                        )
                        movement_seq += 1
                    if len(customer_orders) < 500 and (t == history_days - 1 or stockout_occurred):
                        wh_custs = customers_by_wh.get(hub.code) or customers
                        cust = wh_custs[order_seq % len(wh_custs)]
                        status = "FULFILLED" if shortfall == 0 else ("STOCKOUT" if observed_sales == 0 else "PARTIAL")
                        customer_orders.append(
                            {
                                "order_number": f"ORD-2026-{order_seq:05d}",
                                "customer_code": cust["customer_code"],
                                "warehouse_code": hub.code,
                                "product_sku": prod["sku"],
                                "ordered_cartons": int(req_demand),
                                "fulfilled_cartons": int(observed_sales),
                                "stockout_shortfall_cartons": int(shortfall),
                                "total_amount_toman": int(observed_sales) * int(daily_price_int[t]),
                                "status": status,
                                "promo_applied": bool(promo_flags[t]),
                                "order_date": rec_date,
                                "is_synthetic": True,
                            }
                        )
                        order_seq += 1

                last_closing = closing
                opening = closing

            expiry_days = int(rng.integers(9, max(12, prod["shelf_life_days"]))) if prod["perishable"] else int(rng.integers(150, 360))
            nearest_expiry = (self.reference_date + timedelta(days=expiry_days)).isoformat()
            on_hand_now = int(last_closing)
            reserved_now = 0
            inbound_now = int(pending_replenishment_qty) if pending_replenishment_day >= history_days else 0
            safety_now = int(safety_stock)
            pred_7d = int(round(mean_daily * 7))

            # Apply canonical Mashhad Shortage Crisis state on PRD-001 across MSH, SMN, THR when active
            if self.mashhad_crisis_active and prod["sku"] == "PRD-001":
                if hub.code == "MSH":
                    on_hand_now = 1800
                    reserved_now = 0
                    inbound_now = 0
                    safety_now = 600
                    pred_7d = 5000
                elif hub.code == "SMN":
                    on_hand_now = 3100
                    reserved_now = 0
                    inbound_now = 0
                    safety_now = 600
                elif hub.code == "THR":
                    on_hand_now = 5000
                    reserved_now = 0
                    inbound_now = 0
                    safety_now = 1000

            available_now = max(0, on_hand_now - reserved_now)
            transferable_now = max(0, on_hand_now - reserved_now - safety_now)
            projected_shortage = max(0, pred_7d - (available_now + inbound_now))

            inventory_items.append(
                {
                    "id": item_idx,
                    "warehouse_code": hub.code,
                    "warehouse_name_en": hub.name_en,
                    "warehouse_name_fa": hub.name_fa,
                    "product_sku": prod["sku"],
                    "product_name_en": prod["name_en"],
                    "product_name_fa": prod["name_fa"],
                    "perishable": prod["perishable"],
                    "cold_chain_required": prod["cold_chain_required"],
                    "on_hand_cartons": on_hand_now,
                    "reserved_cartons": reserved_now,
                    "available_cartons": available_now,
                    "inbound_cartons": inbound_now,
                    "safety_stock_cartons": safety_now,
                    "transferable_cartons": transferable_now,
                    "reorder_point_cartons": int(reorder_point),
                    "replenishment_lead_time_days": hub.lead_time_days,
                    "predicted_7d_demand_cartons": pred_7d,
                    "projected_shortage_cartons": projected_shortage,
                    "nearest_expiry_date": nearest_expiry,
                    "is_synthetic": True,
                }
            )

        return sales_history, inventory_ledger, inventory_items, inventory_movements, customer_orders

    def _build_shipments(
        self,
        products: List[Dict[str, Any]],
        vehicles: List[Dict[str, Any]],
        rng: np.random.Generator,
    ) -> List[Dict[str, Any]]:
        shipments: List[Dict[str, Any]] = []
        total_shipments = 140 if self.profile == "default" else 60
        regional_hubs = [h for h in IRAN_HUBS if h.code != "THR-DC"]

        for idx in range(1, total_shipments + 1):
            src = IRAN_HUBS[0] if idx % 3 != 0 else regional_hubs[idx % len(regional_hubs)]
            dst = regional_hubs[(idx * 3) % len(regional_hubs)]
            if dst.code == src.code:
                dst = regional_hubs[(idx + 1) % len(regional_hubs)]
            prod = products[(idx - 1) % len(products)]
            veh = vehicles[(idx - 1) % len(vehicles)]
            corridor = compute_corridor_metrics(src.code, dst.code)

            qty = int(rng.integers(250, min(950, veh["capacity_cartons"] + 1)))
            planned_h = corridor["transit_hours"]
            base_cpc = corridor["cost_per_carton_toman"]

            # Inject genuine anomalies (~7% of shipments): winter mountain pass delay or emergency spot-rate surge
            is_injected_anomaly = (idx % 15 == 0)
            if is_injected_anomaly:
                delay_h = round(float(rng.uniform(5.5, 11.5)), 1)
                cpc = int(round(base_cpc * float(rng.uniform(2.35, 3.20)) / 100.0) * 100)
                status = "DELAYED"
            else:
                delay_h = round(max(0.0, float(rng.normal(0.35, 0.45))), 1)
                cpc = int(round(base_cpc * float(rng.uniform(0.94, 1.08)) / 100.0) * 100)
                status = "DELIVERED" if idx % 5 != 0 else "IN_TRANSIT"

            actual_h = round(planned_h + delay_h, 1)
            total_cost = int(qty * cpc)
            disp_date = self.reference_date - timedelta(days=int(idx % 30))

            shipments.append(
                {
                    "id": idx,
                    "shipment_code": f"SHP-{idx:04d}",
                    "shipment_type": "INTER_WAREHOUSE_TRANSFER",
                    "source_warehouse_code": src.code,
                    "destination_warehouse_code": dst.code,
                    "product_sku": prod["sku"],
                    "quantity_cartons": qty,
                    "vehicle_code": veh["vehicle_code"],
                    "distance_km": corridor["distance_km"],
                    "planned_transit_hours": planned_h,
                    "actual_transit_hours": actual_h,
                    "delay_hours": delay_h,
                    "transport_cost_toman": total_cost,
                    "cost_per_carton_toman": cpc,
                    "status": status,
                    "anomaly_flagged": is_injected_anomaly,
                    "dispatched_at": f"{disp_date.isoformat()}T07:30:00Z",
                    "is_synthetic": True,
                }
            )
        return shipments
