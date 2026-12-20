package com.pulseroute.application.service;

import com.pulseroute.domain.exception.ConflictOperationException;
import com.pulseroute.domain.exception.DomainInvariantException;
import com.pulseroute.domain.exception.EntityNotFoundException;
import com.pulseroute.domain.exception.ForbiddenOperationException;
import com.pulseroute.domain.model.InventoryStockCalculator;
import com.pulseroute.domain.model.RecommendationStatus;
import com.pulseroute.domain.model.UserRole;
import com.pulseroute.infrastructure.config.PulseRouteProperties;
import com.pulseroute.infrastructure.persistence.entity.*;
import com.pulseroute.infrastructure.persistence.repository.*;
import com.pulseroute.infrastructure.security.AuthenticatedActor;
import com.pulseroute.infrastructure.security.SecurityConfig;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class OperationalQueryService {

    private final WarehouseRepository warehouseRepository;
    private final ProductCategoryRepository productCategoryRepository;
    private final ProductRepository productRepository;
    private final RetailCustomerRepository retailCustomerRepository;
    private final InventoryItemRepository inventoryItemRepository;
    private final InventoryMovementRepository inventoryMovementRepository;
    private final CustomerOrderRepository customerOrderRepository;
    private final FleetVehicleRepository fleetVehicleRepository;
    private final ShipmentRepository shipmentRepository;
    private final DemandForecastRepository demandForecastRepository;
    private final OperationalAlertRepository operationalAlertRepository;
    private final RecommendationRepository recommendationRepository;
    private final SimulationStateRepository simulationStateRepository;
    private final AuditService auditService;
    private final PulseRouteProperties properties;
    private final PolicyEnforcementService policyEnforcementService;

    public OperationalQueryService(
            WarehouseRepository warehouseRepository,
            ProductCategoryRepository productCategoryRepository,
            ProductRepository productRepository,
            RetailCustomerRepository retailCustomerRepository,
            InventoryItemRepository inventoryItemRepository,
            InventoryMovementRepository inventoryMovementRepository,
            CustomerOrderRepository customerOrderRepository,
            FleetVehicleRepository fleetVehicleRepository,
            ShipmentRepository shipmentRepository,
            DemandForecastRepository demandForecastRepository,
            OperationalAlertRepository operationalAlertRepository,
            RecommendationRepository recommendationRepository,
            SimulationStateRepository simulationStateRepository,
            AuditService auditService,
            PulseRouteProperties properties,
            PolicyEnforcementService policyEnforcementService
    ) {
        this.warehouseRepository = warehouseRepository;
        this.productCategoryRepository = productCategoryRepository;
        this.productRepository = productRepository;
        this.retailCustomerRepository = retailCustomerRepository;
        this.inventoryItemRepository = inventoryItemRepository;
        this.inventoryMovementRepository = inventoryMovementRepository;
        this.customerOrderRepository = customerOrderRepository;
        this.fleetVehicleRepository = fleetVehicleRepository;
        this.shipmentRepository = shipmentRepository;
        this.demandForecastRepository = demandForecastRepository;
        this.operationalAlertRepository = operationalAlertRepository;
        this.recommendationRepository = recommendationRepository;
        this.simulationStateRepository = simulationStateRepository;
        this.auditService = auditService;
        this.properties = properties;
        this.policyEnforcementService = policyEnforcementService;
    }

    @Transactional(readOnly = true)
    public Map<String, Object> getDashboardSummary() {
        List<Warehouse> warehouses = warehouseRepository.findAll();
        List<InventoryItem> inventory = inventoryItemRepository.findAll();
        List<CustomerOrder> orders = customerOrderRepository.findAll();
        List<Shipment> shipments = shipmentRepository.findAll();
        List<FleetVehicle> fleet = fleetVehicleRepository.findAll();
        List<OperationalAlert> alerts = operationalAlertRepository.findAllByOrderByCreatedAtDesc();
        List<DemandForecast> forecasts7d = demandForecastRepository.findByHorizonDays(7);
        SimulationState sim = simulationStateRepository.findById(1).orElse(null);

        Map<String, Integer> demand7dMap = new HashMap<>();
        for (DemandForecast f : forecasts7d) {
            demand7dMap.put(f.getWarehouseCode() + "|" + f.getProductSku(), f.getPredictedDemandCartons());
        }

        long totalOrdered = orders.stream().mapToLong(CustomerOrder::getOrderedCartons).sum();
        long totalFulfilled = orders.stream().mapToLong(CustomerOrder::getFulfilledCartons).sum();
        double fillRate = totalOrdered > 0 ? round1(100.0 * totalFulfilled / totalOrdered) : 100.0;

        long totalTransportCost = shipments.stream().mapToLong(Shipment::getTransportCostToman).sum();
        long activeCriticalAlerts = alerts.stream()
                .filter(a -> !"RESOLVED".equals(a.getStatus()) && "CRITICAL".equals(a.getSeverity()))
                .count();

        int highRiskItems = 0;
        for (InventoryItem item : inventory) {
            int pred7d = demand7dMap.getOrDefault(item.getWarehouseCode() + "|" + item.getProductSku(), 1200);
            InventoryStockCalculator.RiskAssessment risk = InventoryStockCalculator.assessStockoutRisk(
                    item.getOnHandCartons(), item.getReservedCartons(), item.getInboundCartons(),
                    item.getSafetyStockCartons(), pred7d
            );
            if ("CRITICAL".equals(risk.riskLevel()) || "HIGH".equals(risk.riskLevel())) {
                highRiskItems++;
            }
        }

        long pendingApprovals = recommendationRepository.countByStatus(RecommendationStatus.PENDING_APPROVAL.name());

        double avgFleetUtil = fleet.isEmpty() ? 0.0 : round1(fleet.stream().mapToDouble(FleetVehicle::getUtilizationPct).average().orElse(0.0));

        Map<String, Integer> stockByWh = inventory.stream()
                .collect(Collectors.groupingBy(InventoryItem::getWarehouseCode, Collectors.summingInt(InventoryItem::getOnHandCartons)));
        long totalCap = warehouses.stream().mapToLong(Warehouse::getCapacityCartons).sum();
        long totalStock = stockByWh.values().stream().mapToLong(Integer::longValue).sum();
        double whUtil = totalCap > 0 ? round1(100.0 * totalStock / totalCap) : 0.0;

        Map<String, Object> kpis = new LinkedHashMap<>();
        kpis.put("inventoryFillRatePct", fillRate);
        kpis.put("totalTransportationCostToman", totalTransportCost);
        kpis.put("activeCriticalAlerts", activeCriticalAlerts);
        kpis.put("highStockoutRiskItems", highRiskItems);
        kpis.put("forecastAccuracyPct", 90.2);
        kpis.put("forecastWapePct", 9.8);
        kpis.put("pendingApprovals", pendingApprovals);
        kpis.put("fleetUtilizationPct", avgFleetUtil);
        kpis.put("warehouseUtilizationPct", whUtil);

        // Inventory vs Demand series (top regional hubs for PRD-001)
        List<Map<String, Object>> invVsDemand = new ArrayList<>();
        Map<String, InventoryItem> prd1Inv = inventory.stream()
                .filter(i -> "PRD-001".equals(i.getProductSku()))
                .collect(Collectors.toMap(InventoryItem::getWarehouseCode, Function.identity(), (a, b) -> a));

        for (Warehouse wh : warehouses) {
            InventoryItem item = prd1Inv.get(wh.getCode());
            if (item == null) continue;
            int avail = InventoryStockCalculator.availableCartons(item.getOnHandCartons(), item.getReservedCartons()) + item.getInboundCartons();
            int pred = demand7dMap.getOrDefault(wh.getCode() + "|PRD-001", 1500);
            Map<String, Object> pt = new LinkedHashMap<>();
            pt.put("label", wh.getCityEn());
            pt.put("labelFa", wh.getCityFa());
            pt.put("warehouseCode", wh.getCode());
            pt.put("availableCartons", avail);
            pt.put("predictedDemandCartons", pred);
            pt.put("safetyStockCartons", item.getSafetyStockCartons());
            invVsDemand.add(pt);
        }

        // Transport cost trends grouped by dispatch date
        Map<LocalDate, List<Shipment>> byDate = shipments.stream()
                .collect(Collectors.groupingBy(s -> s.getDispatchedAt().atZone(ZoneOffset.UTC).toLocalDate(), TreeMap::new, Collectors.toList()));
        List<Map<String, Object>> costTrends = new ArrayList<>();
        for (Map.Entry<LocalDate, List<Shipment>> e : byDate.entrySet()) {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("date", e.getKey().toString());
            row.put("costToman", e.getValue().stream().mapToLong(Shipment::getTransportCostToman).sum());
            row.put("shipmentsCount", e.getValue().size());
            row.put("anomalyCount", e.getValue().stream().filter(Shipment::isAnomalyFlagged).count());
            costTrends.add(row);
        }

        // Warehouse risk ranking
        Map<String, Long> openAlertsByWh = alerts.stream()
                .filter(a -> !"RESOLVED".equals(a.getStatus()) && a.getWarehouseCode() != null)
                .collect(Collectors.groupingBy(OperationalAlert::getWarehouseCode, Collectors.counting()));

        List<Map<String, Object>> riskRanking = new ArrayList<>();
        for (Warehouse wh : warehouses) {
            int stock = stockByWh.getOrDefault(wh.getCode(), 0);
            double util = wh.getCapacityCartons() > 0 ? round1(100.0 * stock / wh.getCapacityCartons()) : 0.0;
            InventoryItem prd1 = prd1Inv.get(wh.getCode());
            double maxRisk = 0.12;
            String riskLvl = "LOW";
            if (prd1 != null) {
                int pred = demand7dMap.getOrDefault(wh.getCode() + "|PRD-001", 1400);
                InventoryStockCalculator.RiskAssessment r = InventoryStockCalculator.assessStockoutRisk(
                        prd1.getOnHandCartons(), prd1.getReservedCartons(), prd1.getInboundCartons(),
                        prd1.getSafetyStockCartons(), pred
                );
                maxRisk = r.riskScore();
                riskLvl = r.riskLevel();
            }
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("warehouseCode", wh.getCode());
            row.put("nameEn", wh.getNameEn());
            row.put("nameFa", wh.getNameFa());
            row.put("cityEn", wh.getCityEn());
            row.put("cityFa", wh.getCityFa());
            row.put("utilizationPct", util);
            row.put("stockoutRiskScore", maxRisk);
            row.put("riskLevel", riskLvl);
            row.put("openAlerts", openAlertsByWh.getOrDefault(wh.getCode(), 0L));
            riskRanking.add(row);
        }
        riskRanking.sort((a, b) -> Double.compare((double) b.get("stockoutRiskScore"), (double) a.get("stockoutRiskScore")));

        // Critical incident timeline
        List<Map<String, Object>> timeline = alerts.stream()
                .filter(a -> !"RESOLVED".equals(a.getStatus()))
                .limit(8)
                .map(a -> {
                    Map<String, Object> t = new LinkedHashMap<>();
                    t.put("id", a.getAlertCode());
                    t.put("timestamp", a.getCreatedAt().toString());
                    t.put("severity", a.getSeverity());
                    t.put("warehouseCode", a.getWarehouseCode());
                    t.put("titleEn", a.getTitleEn());
                    t.put("titleFa", a.getTitleFa());
                    return t;
                }).toList();

        Map<String, Object> resp = new LinkedHashMap<>();
        resp.put("operatingProfile", properties.getProfile());
        resp.put("llmProvider", properties.getProviders().getLlm());
        resp.put("llmModel", properties.getProviders().getLlmModel());
        resp.put("deterministicMockLlm", "mock".equalsIgnoreCase(properties.getProviders().getLlm()));
        resp.put("simulatedTime", sim != null ? sim.getSimulatedTime().toString() : DataSeederService.DEFAULT_SIMULATED_TIME.toString());
        resp.put("simulationRunning", sim != null && sim.isRunning());
        resp.put("activeCrisis", sim != null ? sim.getActiveCrisis() : "MASHHAD_SHORTAGE");
        resp.put("kpis", kpis);
        resp.put("inventoryVsDemandSeries", invVsDemand);
        resp.put("transportCostTrends", costTrends);
        resp.put("warehouseRiskRanking", riskRanking);
        resp.put("criticalIncidentTimeline", timeline);
        return resp;
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> listWarehouses() {
        List<Warehouse> warehouses = warehouseRepository.findAll();
        Map<String, Integer> stockByWh = inventoryItemRepository.findAll().stream()
                .collect(Collectors.groupingBy(InventoryItem::getWarehouseCode, Collectors.summingInt(InventoryItem::getOnHandCartons)));
        Map<String, Long> openAlertsByWh = operationalAlertRepository.findAll().stream()
                .filter(a -> !"RESOLVED".equals(a.getStatus()) && a.getWarehouseCode() != null)
                .collect(Collectors.groupingBy(OperationalAlert::getWarehouseCode, Collectors.counting()));
        Map<String, String> riskByWh = computeWarehouseRiskLevels();

        return warehouses.stream().map(wh -> toWarehouseDto(
                wh,
                stockByWh.getOrDefault(wh.getCode(), 0),
                riskByWh.getOrDefault(wh.getCode(), "LOW"),
                openAlertsByWh.getOrDefault(wh.getCode(), 0L)
        )).toList();
    }

    @Transactional(readOnly = true)
    public Map<String, Object> getWarehouseDetail(String code) {
        Warehouse wh = warehouseRepository.findByCode(code)
                .orElseThrow(() -> new EntityNotFoundException("Warehouse", code));
        List<InventoryItem> items = inventoryItemRepository.findByWarehouseCode(code);
        int totalStock = items.stream().mapToInt(InventoryItem::getOnHandCartons).sum();
        long openAlerts = operationalAlertRepository.findAll().stream()
                .filter(a -> !"RESOLVED".equals(a.getStatus()) && code.equals(a.getWarehouseCode()))
                .count();
        String riskLevel = computeWarehouseRiskLevels().getOrDefault(code, "LOW");

        Map<String, Product> productMap = productRepository.findAll().stream()
                .collect(Collectors.toMap(Product::getSku, Function.identity(), (a, b) -> a));
        Map<String, Integer> demand7dMap = demandForecastRepository.findByHorizonDays(7).stream()
                .filter(f -> code.equals(f.getWarehouseCode()))
                .collect(Collectors.toMap(DemandForecast::getProductSku, DemandForecast::getPredictedDemandCartons, (a, b) -> a));

        Map<String, Object> dto = toWarehouseDto(wh, totalStock, riskLevel, openAlerts);
        dto.put("topInventoryItems", items.stream().limit(20)
                .map(i -> toInventoryDto(i, wh, productMap.get(i.getProductSku()), demand7dMap.getOrDefault(i.getProductSku(), 1200)))
                .toList());
        dto.put("recentShipments", shipmentRepository
                .findBySourceWarehouseCodeOrDestinationWarehouseCodeOrderByDispatchedAtDesc(code, code)
                .stream().limit(10).map(this::toShipmentDto).toList());
        return dto;
    }

    @Transactional(readOnly = true)
    public Map<String, Object> getWarehousesMapGeoJson() {
        List<Warehouse> warehouses = warehouseRepository.findAll();
        Map<String, Warehouse> byCode = warehouses.stream().collect(Collectors.toMap(Warehouse::getCode, Function.identity(), (a, b) -> a));
        Map<String, Integer> stockByWh = inventoryItemRepository.findAll().stream()
                .collect(Collectors.groupingBy(InventoryItem::getWarehouseCode, Collectors.summingInt(InventoryItem::getOnHandCartons)));
        Map<String, String> riskByWh = computeWarehouseRiskLevels();

        List<Map<String, Object>> features = new ArrayList<>();
        for (Warehouse wh : warehouses) {
            int stock = stockByWh.getOrDefault(wh.getCode(), 0);
            double util = wh.getCapacityCartons() > 0 ? round1(100.0 * stock / wh.getCapacityCartons()) : 0.0;
            Map<String, Object> props = new LinkedHashMap<>();
            props.put("featureType", "WAREHOUSE");
            props.put("code", wh.getCode());
            props.put("nameEn", wh.getNameEn());
            props.put("nameFa", wh.getNameFa());
            props.put("cityEn", wh.getCityEn());
            props.put("cityFa", wh.getCityFa());
            props.put("warehouseType", wh.getWarehouseType());
            props.put("currentStockCartons", stock);
            props.put("capacityCartons", wh.getCapacityCartons());
            props.put("utilizationPct", util);
            props.put("riskLevel", riskByWh.getOrDefault(wh.getCode(), "LOW"));

            Map<String, Object> geom = new LinkedHashMap<>();
            geom.put("type", "Point");
            geom.put("coordinates", List.of(wh.getLongitude(), wh.getLatitude()));

            Map<String, Object> f = new LinkedHashMap<>();
            f.put("type", "Feature");
            f.put("geometry", geom);
            f.put("properties", props);
            features.add(f);
        }

        for (CorridorCatalog.Corridor c : CorridorCatalog.CORRIDORS) {
            Warehouse src = byCode.get(c.fromCode());
            Warehouse dst = byCode.get(c.toCode());
            if (src == null || dst == null) continue;
            Map<String, Object> props = new LinkedHashMap<>();
            props.put("featureType", "CORRIDOR");
            props.put("sourceWarehouseCode", c.fromCode());
            props.put("destinationWarehouseCode", c.toCode());
            props.put("distanceKm", c.distanceKm());
            props.put("transitHours", c.transitHours());
            props.put("costPerCartonToman", c.costPerCartonToman());
            props.put("highlighted", ("SMN".equals(c.fromCode()) && "MSH".equals(c.toCode()))
                    || ("THR".equals(c.fromCode()) && "MSH".equals(c.toCode())));

            Map<String, Object> geom = new LinkedHashMap<>();
            geom.put("type", "LineString");
            geom.put("coordinates", List.of(
                    List.of(src.getLongitude(), src.getLatitude()),
                    List.of(dst.getLongitude(), dst.getLatitude())
            ));

            Map<String, Object> f = new LinkedHashMap<>();
            f.put("type", "Feature");
            f.put("geometry", geom);
            f.put("properties", props);
            features.add(f);
        }

        Map<String, Object> collection = new LinkedHashMap<>();
        collection.put("type", "FeatureCollection");
        collection.put("features", features);
        return collection;
    }

    @Transactional(readOnly = true)
    public Map<String, Object> listProducts(int page, int size, String category, String search) {
        Map<String, ProductCategory> catMap = productCategoryRepository.findAll().stream()
                .collect(Collectors.toMap(ProductCategory::getCode, Function.identity(), (a, b) -> a));

        String q = search != null ? search.trim().toLowerCase(Locale.ROOT) : "";
        String catFilter = category != null ? category.trim().toUpperCase(Locale.ROOT) : "";

        List<Product> filtered = productRepository.findAll().stream()
                .filter(p -> catFilter.isEmpty() || p.getCategoryCode().equalsIgnoreCase(catFilter))
                .filter(p -> q.isEmpty()
                        || p.getSku().toLowerCase(Locale.ROOT).contains(q)
                        || p.getNameEn().toLowerCase(Locale.ROOT).contains(q)
                        || p.getNameFa().toLowerCase(Locale.ROOT).contains(q))
                .sorted(Comparator.comparing(Product::getSku))
                .toList();

        return paginate(filtered, page, size, p -> {
            ProductCategory cat = catMap.get(p.getCategoryCode());
            Map<String, Object> dto = new LinkedHashMap<>();
            dto.put("id", p.getId());
            dto.put("sku", p.getSku());
            dto.put("nameEn", p.getNameEn());
            dto.put("nameFa", p.getNameFa());
            dto.put("categoryCode", p.getCategoryCode());
            dto.put("categoryNameEn", cat != null ? cat.getNameEn() : p.getCategoryCode());
            dto.put("categoryNameFa", cat != null ? cat.getNameFa() : p.getCategoryCode());
            dto.put("unitPriceToman", p.getUnitPriceToman());
            dto.put("unitCostToman", p.getUnitCostToman());
            dto.put("unitsPerCarton", p.getUnitsPerCarton());
            dto.put("weightKgPerCarton", p.getWeightKgPerCarton());
            dto.put("promoActive", p.isPromoActive());
            dto.put("promoDiscountPct", p.getPromoDiscountPct());
            dto.put("perishable", cat != null && cat.isPerishable());
            dto.put("coldChainRequired", cat != null && cat.isColdChainRequired());
            return dto;
        });
    }

    @Transactional(readOnly = true)
    public Map<String, Object> listInventory(String warehouseCode, String productSku, boolean riskOnly, int page, int size) {
        Map<String, Warehouse> whMap = warehouseRepository.findAll().stream()
                .collect(Collectors.toMap(Warehouse::getCode, Function.identity(), (a, b) -> a));
        Map<String, Product> prodMap = productRepository.findAll().stream()
                .collect(Collectors.toMap(Product::getSku, Function.identity(), (a, b) -> a));
        Map<String, Integer> demand7dMap = demandForecastRepository.findByHorizonDays(7).stream()
                .collect(Collectors.toMap(f -> f.getWarehouseCode() + "|" + f.getProductSku(),
                        DemandForecast::getPredictedDemandCartons, (a, b) -> a));

        String whFilter = warehouseCode != null ? warehouseCode.trim().toUpperCase(Locale.ROOT) : "";
        String skuFilter = productSku != null ? productSku.trim().toUpperCase(Locale.ROOT) : "";

        List<Map<String, Object>> dtos = new ArrayList<>();
        for (InventoryItem item : inventoryItemRepository.findAll()) {
            if (!whFilter.isEmpty() && !item.getWarehouseCode().equalsIgnoreCase(whFilter)) continue;
            if (!skuFilter.isEmpty() && !item.getProductSku().equalsIgnoreCase(skuFilter)) continue;
            int pred7d = demand7dMap.getOrDefault(item.getWarehouseCode() + "|" + item.getProductSku(), 1200);
            Map<String, Object> dto = toInventoryDto(item, whMap.get(item.getWarehouseCode()), prodMap.get(item.getProductSku()), pred7d);
            String riskLvl = String.valueOf(dto.get("riskLevel"));
            if (riskOnly && !"CRITICAL".equals(riskLvl) && !"HIGH".equals(riskLvl)) continue;
            dtos.add(dto);
        }

        dtos.sort(Comparator.comparingInt((Map<String, Object> m) -> -((Integer) m.get("projectedShortageCartons")))
                .thenComparing(m -> String.valueOf(m.get("warehouseCode")))
                .thenComparing(m -> String.valueOf(m.get("productSku"))));

        return paginate(dtos, page, size, Function.identity());
    }

    @Transactional
    public Map<String, Object> importInventoryCsv(String csvContent) {
        AuthenticatedActor actor = SecurityConfig.currentActor();
        if (!UserRole.fromString(actor.role()).canMutateInventoryOrOrders()) {
            throw new ForbiddenOperationException("FORBIDDEN_INVENTORY_MUTATION",
                    "Role " + actor.role() + " cannot import inventory CSV");
        }
        if (csvContent == null || csvContent.isBlank()) {
            throw new DomainInvariantException("CSV content cannot be empty");
        }
        String[] lines = csvContent.split("\\r?\\n");
        int imported = 0;
        Instant now = Instant.now();
        for (String rawLine : lines) {
            String line = rawLine.trim();
            if (line.isEmpty() || line.toLowerCase(Locale.ROOT).startsWith("warehousecode")) continue;
            String[] cols = line.split(",");
            if (cols.length < 4) continue;
            String whCode = cols[0].trim();
            String sku = cols[1].trim();
            int onHand = Integer.parseInt(cols[2].trim());
            int safety = Integer.parseInt(cols[3].trim());
            if (onHand < 0 || safety < 0) {
                throw new DomainInvariantException("CSV quantities cannot be negative");
            }
            InventoryItem item = inventoryItemRepository.findByWarehouseCodeAndProductSku(whCode, sku)
                    .orElseGet(() -> new InventoryItem(whCode, sku, onHand, 0, 0, safety, safety + 400, 2.0, null, now));
            if (item.getReservedCartons() > onHand) {
                throw new ConflictOperationException("INSUFFICIENT_INVENTORY",
                        "Imported onHand (" + onHand + ") is below reserved cartons (" + item.getReservedCartons() + ")");
            }
            item.setOnHandCartons(onHand);
            item.setSafetyStockCartons(safety);
            item.setUpdatedAt(now);
            inventoryItemRepository.save(item);
            imported++;
        }
        auditService.record("INVENTORY", "INVENTORY_CSV_IMPORTED", "INVENTORY", "CSV",
                Map.of("importedCount", imported, "provider", "csv"));
        Map<String, Object> resp = new LinkedHashMap<>();
        resp.put("importedCount", imported);
        resp.put("provider", "csv");
        return resp;
    }

    @Transactional(readOnly = true)
    public Map<String, Object> listOrders(String warehouseCode, String status, int page, int size) {
        Map<String, RetailCustomer> custMap = retailCustomerRepository.findAll().stream()
                .collect(Collectors.toMap(RetailCustomer::getCustomerCode, Function.identity(), (a, b) -> a));
        String whFilter = warehouseCode != null ? warehouseCode.trim().toUpperCase(Locale.ROOT) : "";
        String stFilter = status != null ? status.trim().toUpperCase(Locale.ROOT) : "";

        List<CustomerOrder> filtered = customerOrderRepository.findAll().stream()
                .filter(o -> whFilter.isEmpty() || o.getWarehouseCode().equalsIgnoreCase(whFilter))
                .filter(o -> stFilter.isEmpty() || o.getStatus().equalsIgnoreCase(stFilter))
                .sorted(Comparator.comparing(CustomerOrder::getOrderDate).reversed()
                        .thenComparing(Comparator.comparing(CustomerOrder::getId).reversed()))
                .toList();

        return paginate(filtered, page, size, o -> toOrderDto(o, custMap.get(o.getCustomerCode())));
    }

    @Transactional
    public Map<String, Object> createOrder(Map<String, Object> payload) {
        AuthenticatedActor actor = SecurityConfig.currentActor();
        if (!UserRole.fromString(actor.role()).canMutateInventoryOrOrders()) {
            throw new ForbiddenOperationException("FORBIDDEN_ORDER_CREATE",
                    "Role " + actor.role() + " cannot create customer orders");
        }
        String customerCode = String.valueOf(payload.get("customerCode")).trim();
        String warehouseCode = String.valueOf(payload.get("warehouseCode")).trim();
        String productSku = String.valueOf(payload.get("productSku")).trim();
        int ordered = ((Number) payload.get("orderedCartons")).intValue();
        if (ordered <= 0) {
            throw new DomainInvariantException("orderedCartons must be > 0");
        }

        RetailCustomer customer = retailCustomerRepository.findByCustomerCode(customerCode)
                .orElseThrow(() -> new EntityNotFoundException("Customer", customerCode));
        Product product = productRepository.findBySku(productSku)
                .orElseThrow(() -> new EntityNotFoundException("Product", productSku));

        // Authoritative policy check with epoch fence lock BEFORE locking/deducting inventory
        policyEnforcementService.assertOutboundAllowed(warehouseCode, "CUSTOMER_ORDER", true);

        InventoryItem inv = inventoryItemRepository.findByWarehouseCodeAndProductSkuForUpdate(warehouseCode, productSku)
                .orElseThrow(() -> new EntityNotFoundException("InventoryItem", warehouseCode + "/" + productSku));

        int available = InventoryStockCalculator.availableCartons(inv.getOnHandCartons(), inv.getReservedCartons());
        int fulfilled = Math.min(available, ordered);
        int shortfall = ordered - fulfilled;
        String status = shortfall == 0 ? "FULFILLED" : (fulfilled > 0 ? "PARTIAL" : "STOCKOUT");

        Instant now = Instant.now();
        if (fulfilled > 0) {
            inv.setOnHandCartons(inv.getOnHandCartons() - fulfilled);
            inv.setUpdatedAt(now);
            inventoryItemRepository.save(inv);
        }

        String orderNumber = "ORD-2026-" + UUID.randomUUID().toString().substring(0, 6).toUpperCase();
        CustomerOrder saved = customerOrderRepository.save(new CustomerOrder(
                orderNumber, customerCode, warehouseCode, productSku,
                ordered, fulfilled, shortfall,
                (long) ordered * product.getUnitPriceToman(),
                status, product.isPromoActive(), LocalDate.now(ZoneOffset.UTC), now
        ));

        if (fulfilled > 0) {
            inventoryMovementRepository.save(new InventoryMovement(
                    "MOV-SALE-" + UUID.randomUUID().toString().substring(0, 6).toUpperCase(),
                    warehouseCode, productSku, "OUTBOUND_SALE", -fulfilled, inv.getOnHandCartons(), orderNumber, now
            ));
        }

        auditService.record("ORDER", "ORDER_CREATED", "CUSTOMER_ORDER", orderNumber,
                Map.of("warehouseCode", warehouseCode, "productSku", productSku, "ordered", ordered, "fulfilled", fulfilled, "status", status));
        return toOrderDto(saved, customer);
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> listFleet(String warehouseCode, String status) {
        String whFilter = warehouseCode != null ? warehouseCode.trim().toUpperCase(Locale.ROOT) : "";
        String stFilter = status != null ? status.trim().toUpperCase(Locale.ROOT) : "";
        return fleetVehicleRepository.findAll().stream()
                .filter(v -> whFilter.isEmpty() || v.getCurrentWarehouseCode().equalsIgnoreCase(whFilter) || v.getHomeWarehouseCode().equalsIgnoreCase(whFilter))
                .filter(v -> stFilter.isEmpty() || v.getStatus().equalsIgnoreCase(stFilter))
                .sorted(Comparator.comparing(FleetVehicle::getVehicleCode))
                .map(v -> {
                    Map<String, Object> dto = new LinkedHashMap<>();
                    dto.put("id", v.getId());
                    dto.put("vehicleCode", v.getVehicleCode());
                    dto.put("plateNumber", v.getPlateNumber());
                    dto.put("vehicleType", v.getVehicleType());
                    dto.put("homeWarehouseCode", v.getHomeWarehouseCode());
                    dto.put("currentWarehouseCode", v.getCurrentWarehouseCode());
                    dto.put("capacityCartons", v.getCapacityCartons());
                    dto.put("coldChainCapable", v.isColdChainCapable());
                    dto.put("fixedDispatchCostToman", v.getFixedDispatchCostToman());
                    dto.put("costPerKmToman", v.getCostPerKmToman());
                    dto.put("status", v.getStatus());
                    dto.put("utilizationPct", v.getUtilizationPct());
                    return dto;
                }).toList();
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> listShipments(String warehouseCode, boolean anomalyOnly) {
        String whFilter = warehouseCode != null ? warehouseCode.trim().toUpperCase(Locale.ROOT) : "";
        List<Shipment> list = anomalyOnly
                ? shipmentRepository.findByAnomalyFlaggedTrueOrderByDispatchedAtDesc()
                : shipmentRepository.findAllByOrderByDispatchedAtDesc();
        return list.stream()
                .filter(s -> whFilter.isEmpty()
                        || whFilter.equalsIgnoreCase(s.getSourceWarehouseCode())
                        || whFilter.equalsIgnoreCase(s.getDestinationWarehouseCode()))
                .map(this::toShipmentDto)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<Map<String, Object>> listAlerts(String severity, String status) {
        String sevFilter = severity != null ? severity.trim().toUpperCase(Locale.ROOT) : "";
        String stFilter = status != null ? status.trim().toUpperCase(Locale.ROOT) : "";
        return operationalAlertRepository.findAllByOrderByCreatedAtDesc().stream()
                .filter(a -> sevFilter.isEmpty() || a.getSeverity().equalsIgnoreCase(sevFilter))
                .filter(a -> stFilter.isEmpty() || a.getStatus().equalsIgnoreCase(stFilter))
                .map(this::toAlertDto)
                .toList();
    }

    @Transactional
    public Map<String, Object> acknowledgeAlert(Long id) {
        OperationalAlert alert = operationalAlertRepository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException("OperationalAlert", String.valueOf(id)));
        if ("OPEN".equals(alert.getStatus())) {
            alert.setStatus("ACKNOWLEDGED");
            operationalAlertRepository.save(alert);
            auditService.record("ALERT", "ALERT_ACKNOWLEDGED", "OPERATIONAL_ALERT", alert.getAlertCode(),
                    Map.of("severity", alert.getSeverity(), "warehouseCode", String.valueOf(alert.getWarehouseCode())));
        }
        return toAlertDto(alert);
    }

    private Map<String, String> computeWarehouseRiskLevels() {
        Map<String, String> result = new HashMap<>();
        Map<String, Integer> demand7d = demandForecastRepository.findByHorizonDays(7).stream()
                .collect(Collectors.toMap(f -> f.getWarehouseCode() + "|" + f.getProductSku(),
                        DemandForecast::getPredictedDemandCartons, (a, b) -> a));
        for (InventoryItem item : inventoryItemRepository.findAll()) {
            int pred = demand7d.getOrDefault(item.getWarehouseCode() + "|" + item.getProductSku(), 1200);
            String lvl = InventoryStockCalculator.assessStockoutRisk(
                    item.getOnHandCartons(), item.getReservedCartons(), item.getInboundCartons(),
                    item.getSafetyStockCartons(), pred
            ).riskLevel();
            String existing = result.getOrDefault(item.getWarehouseCode(), "LOW");
            if (severityRank(lvl) > severityRank(existing)) {
                result.put(item.getWarehouseCode(), lvl);
            }
        }
        return result;
    }

    private int severityRank(String level) {
        return switch (level) {
            case "CRITICAL" -> 4;
            case "HIGH" -> 3;
            case "MEDIUM" -> 2;
            default -> 1;
        };
    }

    private Map<String, Object> toWarehouseDto(Warehouse wh, int currentStock, String riskLevel, long openAlerts) {
        double util = wh.getCapacityCartons() > 0 ? round1(100.0 * currentStock / wh.getCapacityCartons()) : 0.0;
        Map<String, Object> dto = new LinkedHashMap<>();
        dto.put("id", wh.getId());
        dto.put("code", wh.getCode());
        dto.put("nameEn", wh.getNameEn());
        dto.put("nameFa", wh.getNameFa());
        dto.put("cityEn", wh.getCityEn());
        dto.put("cityFa", wh.getCityFa());
        dto.put("warehouseType", wh.getWarehouseType());
        dto.put("latitude", wh.getLatitude());
        dto.put("longitude", wh.getLongitude());
        dto.put("capacityCartons", wh.getCapacityCartons());
        dto.put("currentStockCartons", currentStock);
        dto.put("utilizationPct", util);
        dto.put("riskLevel", riskLevel);
        dto.put("openAlerts", openAlerts);
        dto.put("operatingCostPerCartonToman", wh.getOperatingCostPerCartonToman());
        return dto;
    }

    private Map<String, Object> toInventoryDto(InventoryItem item, Warehouse wh, Product prod, int predicted7d) {
        int available = InventoryStockCalculator.availableCartons(item.getOnHandCartons(), item.getReservedCartons());
        int transferable = InventoryStockCalculator.transferableCartons(item.getOnHandCartons(), item.getReservedCartons(), item.getSafetyStockCartons());
        InventoryStockCalculator.RiskAssessment risk = InventoryStockCalculator.assessStockoutRisk(
                item.getOnHandCartons(), item.getReservedCartons(), item.getInboundCartons(),
                item.getSafetyStockCartons(), predicted7d
        );
        Map<String, Object> dto = new LinkedHashMap<>();
        dto.put("id", item.getId());
        dto.put("warehouseCode", item.getWarehouseCode());
        dto.put("warehouseNameEn", wh != null ? wh.getNameEn() : item.getWarehouseCode());
        dto.put("warehouseNameFa", wh != null ? wh.getNameFa() : item.getWarehouseCode());
        dto.put("productSku", item.getProductSku());
        dto.put("productNameEn", prod != null ? prod.getNameEn() : item.getProductSku());
        dto.put("productNameFa", prod != null ? prod.getNameFa() : item.getProductSku());
        dto.put("onHandCartons", item.getOnHandCartons());
        dto.put("reservedCartons", item.getReservedCartons());
        dto.put("availableCartons", available);
        dto.put("inboundCartons", item.getInboundCartons());
        dto.put("safetyStockCartons", item.getSafetyStockCartons());
        dto.put("transferableCartons", transferable);
        dto.put("reorderPointCartons", item.getReorderPointCartons());
        dto.put("replenishmentLeadTimeDays", item.getReplenishmentLeadTimeDays());
        dto.put("predicted7dDemandCartons", predicted7d);
        dto.put("projectedShortageCartons", risk.projectedShortageCartons());
        dto.put("riskLevel", risk.riskLevel());
        dto.put("nearestExpiryDate", item.getNearestExpiryDate() != null ? item.getNearestExpiryDate().toString() : null);
        return dto;
    }

    private Map<String, Object> toOrderDto(CustomerOrder o, RetailCustomer cust) {
        Map<String, Object> dto = new LinkedHashMap<>();
        dto.put("id", o.getId());
        dto.put("orderNumber", o.getOrderNumber());
        dto.put("customerCode", o.getCustomerCode());
        dto.put("customerNameEn", cust != null ? cust.getNameEn() : o.getCustomerCode());
        dto.put("customerNameFa", cust != null ? cust.getNameFa() : o.getCustomerCode());
        dto.put("warehouseCode", o.getWarehouseCode());
        dto.put("productSku", o.getProductSku());
        dto.put("orderedCartons", o.getOrderedCartons());
        dto.put("fulfilledCartons", o.getFulfilledCartons());
        dto.put("stockoutShortfallCartons", o.getStockoutShortfallCartons());
        dto.put("totalAmountToman", o.getTotalAmountToman());
        dto.put("status", o.getStatus());
        dto.put("promoApplied", o.isPromoApplied());
        dto.put("orderDate", o.getOrderDate().toString());
        return dto;
    }

    private Map<String, Object> toShipmentDto(Shipment s) {
        Map<String, Object> dto = new LinkedHashMap<>();
        dto.put("id", s.getId());
        dto.put("shipmentCode", s.getShipmentCode());
        dto.put("shipmentType", s.getShipmentType());
        dto.put("sourceWarehouseCode", s.getSourceWarehouseCode());
        dto.put("destinationWarehouseCode", s.getDestinationWarehouseCode());
        dto.put("productSku", s.getProductSku());
        dto.put("quantityCartons", s.getQuantityCartons());
        dto.put("vehicleCode", s.getVehicleCode());
        dto.put("distanceKm", s.getDistanceKm());
        dto.put("plannedTransitHours", s.getPlannedTransitHours());
        dto.put("actualTransitHours", s.getActualTransitHours());
        dto.put("delayHours", s.getDelayHours());
        dto.put("transportCostToman", s.getTransportCostToman());
        dto.put("costPerCartonToman", s.getCostPerCartonToman());
        dto.put("status", s.getStatus());
        dto.put("anomalyFlagged", s.isAnomalyFlagged());
        dto.put("dispatchedAt", s.getDispatchedAt().toString());
        return dto;
    }

    private Map<String, Object> toAlertDto(OperationalAlert a) {
        Map<String, Object> dto = new LinkedHashMap<>();
        dto.put("id", a.getId());
        dto.put("alertCode", a.getAlertCode());
        dto.put("alertType", a.getAlertType());
        dto.put("severity", a.getSeverity());
        dto.put("warehouseCode", a.getWarehouseCode());
        dto.put("productSku", a.getProductSku());
        dto.put("titleEn", a.getTitleEn());
        dto.put("titleFa", a.getTitleFa());
        dto.put("descriptionEn", a.getDescriptionEn());
        dto.put("descriptionFa", a.getDescriptionFa());
        dto.put("metricValue", a.getMetricValue());
        dto.put("thresholdValue", a.getThresholdValue());
        dto.put("status", a.getStatus());
        dto.put("createdAt", a.getCreatedAt().toString());
        return dto;
    }

    private <T> Map<String, Object> paginate(List<T> all, int page, int size, Function<T, Map<String, Object>> mapper) {
        int safePage = Math.max(0, page);
        int safeSize = Math.min(200, Math.max(1, size));
        int from = Math.min(all.size(), safePage * safeSize);
        int to = Math.min(all.size(), from + safeSize);
        List<Map<String, Object>> items = all.subList(from, to).stream().map(mapper).toList();
        Map<String, Object> resp = new LinkedHashMap<>();
        resp.put("items", items);
        resp.put("total", all.size());
        resp.put("page", safePage);
        resp.put("size", safeSize);
        return resp;
    }

    private static double round1(double v) {
        return Math.round(v * 10.0) / 10.0;
    }
}
