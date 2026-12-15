"""Tests for the Synthetic Parsian Pakhsh Co. Data Engine & Pluggable Data Providers."""
from __future__ import annotations

import pytest

from providers.data_providers import (
    CsvInventoryDataProvider,
    CsvSalesDataProvider,
    CsvTransportDataProvider,
    GenericRestInventoryDataProvider,
    GenericRestSalesDataProvider,
    GenericRestTransportDataProvider,
    OfflineIranGeoJsonMapProvider,
    ParsianPakhshSimulator,
    SimulatedClockProvider,
    SyntheticIranMatrixRoutingProvider,
    SyntheticInventoryDataProvider,
    SyntheticSalesDataProvider,
    SyntheticTransportDataProvider,
)
from providers.network_guard import SovereignNetworkPolicyError


def test_default_dataset_dimensions_and_synthetic_flag():
    sim = ParsianPakhshSimulator(seed=42, profile="default")
    ds = sim.generate()

    warehouses = ds["warehouses"]
    assert len(warehouses) == 13
    central_dcs = [w for w in warehouses if w["warehouse_type"] == "CENTRAL_DC"]
    regional_whs = [w for w in warehouses if w["warehouse_type"] == "REGIONAL_WAREHOUSE"]
    assert len(central_dcs) == 1
    assert len(regional_whs) == 12
    assert central_dcs[0]["code"] == "THR-DC"

    assert len(ds["products"]) == 100
    assert len(ds["categories"]) == 20
    assert len(ds["customers"]) == 500
    assert len(ds["vehicles"]) == 50

    unique_dates = {row["date"] for row in ds["sales_history"]}
    assert len(unique_dates) >= 365
    assert all(w["is_synthetic"] is True for w in warehouses)
    assert all(p["is_synthetic"] is True for p in ds["products"])


def test_determinism_with_seed_42():
    ds1 = ParsianPakhshSimulator(seed=42, profile="ci").generate()
    ds2 = ParsianPakhshSimulator(seed=42, profile="ci").generate()

    assert ds1["warehouses"] == ds2["warehouses"]
    assert ds1["inventory_items"] == ds2["inventory_items"]
    assert ds1["sales_history"][:50] == ds2["sales_history"][:50]
    assert ds1["shipments"] == ds2["shipments"]


def test_inventory_conservation_and_non_negativity_invariants():
    ds = ParsianPakhshSimulator(seed=42, profile="ci").generate()
    for item in ds["inventory_items"]:
        on_hand = int(item["on_hand_cartons"])
        reserved = int(item["reserved_cartons"])
        available = int(item["available_cartons"])
        safety = int(item["safety_stock_cartons"])
        transferable = int(item["transferable_cartons"])
        assert on_hand >= 0
        assert reserved >= 0
        assert available == max(0, on_hand - reserved)
        assert transferable == max(0, on_hand - reserved - safety)

    # Verify ledger balance conservation (closing = opening + inbound - outbound)
    for row in ds["inventory_ledger"][:200]:
        assert int(row["closing_cartons"]) >= 0
        expected_closing = (
            int(row["opening_cartons"])
            + int(row["inbound_cartons"])
            - int(row["outbound_cartons"])
        )
        assert int(row["closing_cartons"]) == expected_closing


def test_csv_data_providers_roundtrip():
    sim = ParsianPakhshSimulator(seed=42, profile="ci")

    # Inventory CSV roundtrip
    syn_inv = SyntheticInventoryDataProvider(sim)
    inv_csv = syn_inv.export_csv()
    csv_inv = CsvInventoryDataProvider(inv_csv)
    assert len(csv_inv.get_inventory()) == len(syn_inv.get_inventory())
    assert len(csv_inv.get_inventory(warehouse_code="MSH")) > 0

    # Sales CSV roundtrip
    syn_sales = SyntheticSalesDataProvider(sim)
    sales_csv = syn_sales.export_csv(limit=120)
    csv_sales = CsvSalesDataProvider(sales_csv)
    assert len(csv_sales.get_sales_history()) == 120

    # Transport CSV import
    syn_tr = SyntheticTransportDataProvider(sim)
    assert len(syn_tr.get_shipments()) > 0
    assert len(syn_tr.get_vehicles()) == 15
    csv_tr = CsvTransportDataProvider(
        "shipment_code,source_warehouse_code,destination_warehouse_code,product_sku,quantity_cartons,distance_km,planned_transit_hours,actual_transit_hours,delay_hours,transport_cost_toman,cost_per_carton_toman\n"
        "SHP-9001,SMN,MSH,PRD-001,500,675,9.5,10.0,0.5,2000000,4000\n"
    )
    assert len(csv_tr.get_shipments(warehouse_code="MSH")) == 1


def test_rest_data_providers_enforce_sovereign_network_guard(monkeypatch):
    monkeypatch.setenv("APP_ALLOW_EXTERNAL_NETWORK", "false")
    inv_rest = GenericRestInventoryDataProvider(base_url="https://external-erp.example.com")
    sales_rest = GenericRestSalesDataProvider(base_url="https://external-erp.example.com")
    tr_rest = GenericRestTransportDataProvider(base_url="https://external-erp.example.com")

    with pytest.raises(SovereignNetworkPolicyError):
        inv_rest.get_inventory()
    with pytest.raises(SovereignNetworkPolicyError):
        sales_rest.get_sales_history()
    with pytest.raises(SovereignNetworkPolicyError):
        tr_rest.get_shipments()


def test_clock_map_and_routing_providers():
    clock = SimulatedClockProvider(seed=42)
    t0 = clock.now()
    t1 = clock.advance_hours(6.0)
    assert (t1 - t0).total_seconds() == 6 * 3600
    assert clock.replay_incident("MASHHAD_SHORTAGE")["active_crisis"] == "MASHHAD_SHORTAGE"

    geo = OfflineIranGeoJsonMapProvider().get_geojson()
    assert geo["type"] == "FeatureCollection"
    assert len(geo["features"]) >= 13

    route = SyntheticIranMatrixRoutingProvider().get_route("SMN", "MSH")
    assert route["distance_km"] == 675.0
    assert route["cost_per_carton_toman"] == 4000
