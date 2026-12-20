package com.pulseroute.application.service;

import com.pulseroute.domain.model.InventoryStockCalculator;
import com.pulseroute.infrastructure.config.PulseRouteProperties;
import com.pulseroute.infrastructure.persistence.entity.*;
import com.pulseroute.infrastructure.persistence.repository.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.*;

@Service
public class DataSeederService {

    private static final Logger log = LoggerFactory.getLogger(DataSeederService.class);
    public static final Instant DEFAULT_SIMULATED_TIME = Instant.parse("2026-12-12T14:00:00Z");

    private final AppUserRepository appUserRepository;
    private final WarehouseRepository warehouseRepository;
    private final ProductCategoryRepository productCategoryRepository;
    private final ProductRepository productRepository;
    private final RetailCustomerRepository retailCustomerRepository;
    private final InventoryItemRepository inventoryItemRepository;
    private final InventoryReservationRepository inventoryReservationRepository;
    private final InventoryMovementRepository inventoryMovementRepository;
    private final CustomerOrderRepository customerOrderRepository;
    private final FleetVehicleRepository fleetVehicleRepository;
    private final ShipmentRepository shipmentRepository;
    private final DemandForecastRepository demandForecastRepository;
    private final OperationalAlertRepository operationalAlertRepository;
    private final OptimizationScenarioRepository optimizationScenarioRepository;
    private final RecommendationRepository recommendationRepository;
    private final ApprovalRecordRepository approvalRecordRepository;
    private final KnowledgeDocumentRepository knowledgeDocumentRepository;
    private final SimulationStateRepository simulationStateRepository;
    private final AuditLogRepository auditLogRepository;
    private final OrganizationalPolicyRepository organizationalPolicyRepository;
    private final OrganizationalPolicyVersionRepository organizationalPolicyVersionRepository;
    private final PolicyEpochFenceRepository policyEpochFenceRepository;
    private final OrganizationalPolicyService organizationalPolicyService;
    private final PolicyCacheService policyCacheService;
    private final PasswordEncoder passwordEncoder;
    private final PulseRouteProperties properties;

    public DataSeederService(
            AppUserRepository appUserRepository,
            WarehouseRepository warehouseRepository,
            ProductCategoryRepository productCategoryRepository,
            ProductRepository productRepository,
            RetailCustomerRepository retailCustomerRepository,
            InventoryItemRepository inventoryItemRepository,
            InventoryReservationRepository inventoryReservationRepository,
            InventoryMovementRepository inventoryMovementRepository,
            CustomerOrderRepository customerOrderRepository,
            FleetVehicleRepository fleetVehicleRepository,
            ShipmentRepository shipmentRepository,
            DemandForecastRepository demandForecastRepository,
            OperationalAlertRepository operationalAlertRepository,
            OptimizationScenarioRepository optimizationScenarioRepository,
            RecommendationRepository recommendationRepository,
            ApprovalRecordRepository approvalRecordRepository,
            KnowledgeDocumentRepository knowledgeDocumentRepository,
            SimulationStateRepository simulationStateRepository,
            AuditLogRepository auditLogRepository,
            OrganizationalPolicyRepository organizationalPolicyRepository,
            OrganizationalPolicyVersionRepository organizationalPolicyVersionRepository,
            PolicyEpochFenceRepository policyEpochFenceRepository,
            OrganizationalPolicyService organizationalPolicyService,
            PolicyCacheService policyCacheService,
            PasswordEncoder passwordEncoder,
            PulseRouteProperties properties
    ) {
        this.appUserRepository = appUserRepository;
        this.warehouseRepository = warehouseRepository;
        this.productCategoryRepository = productCategoryRepository;
        this.productRepository = productRepository;
        this.retailCustomerRepository = retailCustomerRepository;
        this.inventoryItemRepository = inventoryItemRepository;
        this.inventoryReservationRepository = inventoryReservationRepository;
        this.inventoryMovementRepository = inventoryMovementRepository;
        this.customerOrderRepository = customerOrderRepository;
        this.fleetVehicleRepository = fleetVehicleRepository;
        this.shipmentRepository = shipmentRepository;
        this.demandForecastRepository = demandForecastRepository;
        this.operationalAlertRepository = operationalAlertRepository;
        this.optimizationScenarioRepository = optimizationScenarioRepository;
        this.recommendationRepository = recommendationRepository;
        this.approvalRecordRepository = approvalRecordRepository;
        this.knowledgeDocumentRepository = knowledgeDocumentRepository;
        this.simulationStateRepository = simulationStateRepository;
        this.auditLogRepository = auditLogRepository;
        this.organizationalPolicyRepository = organizationalPolicyRepository;
        this.organizationalPolicyVersionRepository = organizationalPolicyVersionRepository;
        this.policyEpochFenceRepository = policyEpochFenceRepository;
        this.organizationalPolicyService = organizationalPolicyService;
        this.policyCacheService = policyCacheService;
        this.passwordEncoder = passwordEncoder;
        this.properties = properties;
    }

    @EventListener(ApplicationReadyEvent.class)
    @Transactional
    public void seedOnStartup() {
        seedIfEmpty(properties.getSimulation().getSeed());
    }

    @Transactional
    public void seedIfEmpty(int seed) {
        if (warehouseRepository.count() > 0 && appUserRepository.count() > 0) {
            log.info("PulseRoute operational database already seeded ({} warehouses, {} users); verifying policy engine initialization.",
                    warehouseRepository.count(), appUserRepository.count());
            ensureDemoEmbargoPolicyInitialized();
            return;
        }
        seedAll(seed);
    }

    @Transactional
    public void resetAndReseed(int seed) {
        approvalRecordRepository.deleteAllInBatch();
        inventoryReservationRepository.deleteAllInBatch();
        inventoryMovementRepository.deleteAllInBatch();
        recommendationRepository.deleteAllInBatch();
        optimizationScenarioRepository.deleteAllInBatch();
        operationalAlertRepository.deleteAllInBatch();
        demandForecastRepository.deleteAllInBatch();
        shipmentRepository.deleteAllInBatch();
        customerOrderRepository.deleteAllInBatch();
        inventoryItemRepository.deleteAllInBatch();
        fleetVehicleRepository.deleteAllInBatch();
        retailCustomerRepository.deleteAllInBatch();
        productRepository.deleteAllInBatch();
        productCategoryRepository.deleteAllInBatch();
        warehouseRepository.deleteAllInBatch();
        knowledgeDocumentRepository.deleteAllInBatch();
        organizationalPolicyVersionRepository.deleteAllInBatch();
        organizationalPolicyRepository.deleteAllInBatch();
        policyCacheService.evict();
        simulationStateRepository.deleteAllInBatch();
        seedAll(seed);
    }

    @Transactional
    public void triggerMashhadCrisis() {
        Instant now = Instant.now();
        InventoryItem msh = inventoryItemRepository.findByWarehouseCodeAndProductSku("MSH", "PRD-001")
                .orElseThrow();
        msh.setOnHandCartons(1800);
        msh.setReservedCartons(0);
        msh.setInboundCartons(0);
        msh.setSafetyStockCartons(600);
        msh.setUpdatedAt(now);
        inventoryItemRepository.save(msh);

        InventoryItem smn = inventoryItemRepository.findByWarehouseCodeAndProductSku("SMN", "PRD-001")
                .orElseThrow();
        smn.setOnHandCartons(3500);
        smn.setReservedCartons(0);
        smn.setSafetyStockCartons(1000);
        smn.setUpdatedAt(now);
        inventoryItemRepository.save(smn);

        InventoryItem thr = inventoryItemRepository.findByWarehouseCodeAndProductSku("THR", "PRD-001")
                .orElseThrow();
        thr.setOnHandCartons(6000);
        thr.setReservedCartons(0);
        thr.setSafetyStockCartons(1500);
        thr.setUpdatedAt(now);
        inventoryItemRepository.save(thr);

        operationalAlertRepository.findByAlertCode("ALT-MSH-001").ifPresentOrElse(alert -> {
            alert.setStatus("OPEN");
            alert.setMetricValue(3200.0);
            alert.setResolvedAt(null);
            operationalAlertRepository.save(alert);
        }, () -> operationalAlertRepository.save(buildMashhadAlert(DEFAULT_SIMULATED_TIME)));

        simulationStateRepository.findById(1).ifPresent(state -> {
            state.setActiveCrisis("MASHHAD_SHORTAGE");
            state.setUpdatedAt(now);
            simulationStateRepository.save(state);
        });
    }

    private void seedAll(int seed) {
        log.info("Seeding PulseRoute AI synthetic Iranian FMCG operational dataset (seed={})...", seed);
        Random rng = new Random(seed);
        Instant simTime = DEFAULT_SIMULATED_TIME;

        seedUsers(simTime);
        List<Warehouse> warehouses = seedWarehouses(simTime);
        List<ProductCategory> categories = seedCategories();
        List<Product> products = seedProducts(categories, rng);
        List<RetailCustomer> customers = seedCustomers(warehouses, rng);
        List<FleetVehicle> vehicles = seedFleet(warehouses, rng);
        seedInventory(warehouses, products, rng, simTime);
        seedOrders(customers, products, rng, simTime);
        seedShipments(warehouses, products, vehicles, rng, simTime);
        seedForecasts(warehouses, products, rng, simTime);
        seedAlerts(simTime);
        seedKnowledgeDocuments(simTime);
        seedSimulationState(seed, simTime);
        seedInitialScenarioAndRecommendation(simTime);
        seedPolicyEpochAndInitialEmbargo(simTime);

        auditLogRepository.save(new AuditLog(
                "corr-seed-init",
                "system",
                "ADMIN",
                "SYSTEM",
                "DATABASE_SEEDED",
                "SYSTEM",
                "SEED-" + seed,
                "{\"warehouses\":13,\"products\":100,\"customers\":500,\"vehicles\":50,\"crisis\":\"MASHHAD_SHORTAGE\"}",
                simTime
        ));
        log.info("PulseRoute AI operational dataset seeded successfully.");
    }

    private void seedUsers(Instant now) {
        if (appUserRepository.count() > 0) {
            return;
        }
        List<AppUser> users = List.of(
                new AppUser("admin", passwordEncoder.encode("Admin@1234"),
                        "Ali Rezaei", "علی رضایی", "ADMIN", null, true, now),
                new AppUser("manager", passwordEncoder.encode("Manager@1234"),
                        "Sara Mohammadi", "سارا محمدی", "LOGISTICS_MANAGER", null, true, now),
                new AppUser("operator", passwordEncoder.encode("Operator@1234"),
                        "Reza Karimi", "رضا کریمی", "WAREHOUSE_OPERATOR", "MSH", true, now),
                new AppUser("analyst", passwordEncoder.encode("Analyst@1234"),
                        "Neda Hosseini", "ندا حسینی", "ANALYST", null, true, now),
                new AppUser("auditor", passwordEncoder.encode("Auditor@1234"),
                        "Mehdi Ahmadi", "مهدی احمدی", "AUDITOR", null, true, now)
        );
        appUserRepository.saveAll(users);
    }

    private List<Warehouse> seedWarehouses(Instant now) {
        List<Warehouse> list = List.of(
                new Warehouse("THR-DC", "Tehran Central DC", "مرکز توزیع مرکزی تهران", "Tehran", "تهران", "CENTRAL_DC", 35.6892, 51.3890, 120000, 1200L, now),
                new Warehouse("THR", "Tehran Regional Hub", "مرکز منطقه‌ای تهران", "Tehran", "تهران", "REGIONAL_WAREHOUSE", 35.7219, 51.3347, 75000, 1400L, now),
                new Warehouse("MSH", "Mashhad Regional Hub", "مرکز منطقه‌ای مشهد", "Mashhad", "مشهد", "REGIONAL_WAREHOUSE", 36.2605, 59.6168, 55000, 1350L, now),
                new Warehouse("ISF", "Isfahan Regional Hub", "مرکز منطقه‌ای اصفهان", "Isfahan", "اصفهان", "REGIONAL_WAREHOUSE", 32.6546, 51.6680, 52000, 1300L, now),
                new Warehouse("SHZ", "Shiraz Regional Hub", "مرکز منطقه‌ای شیراز", "Shiraz", "شیراز", "REGIONAL_WAREHOUSE", 29.5918, 52.5837, 48000, 1320L, now),
                new Warehouse("TBZ", "Tabriz Regional Hub", "مرکز منطقه‌ای تبریز", "Tabriz", "تبریز", "REGIONAL_WAREHOUSE", 38.0962, 46.2738, 46000, 1380L, now),
                new Warehouse("AHW", "Ahvaz Regional Hub", "مرکز منطقه‌ای اهواز", "Ahvaz", "اهواز", "REGIONAL_WAREHOUSE", 31.3183, 48.6706, 44000, 1450L, now),
                new Warehouse("KRM", "Kerman Regional Hub", "مرکز منطقه‌ای کرمان", "Kerman", "کرمان", "REGIONAL_WAREHOUSE", 30.2839, 57.0834, 38000, 1280L, now),
                new Warehouse("RSH", "Rasht Regional Hub", "مرکز منطقه‌ای رشت", "Rasht", "رشت", "REGIONAL_WAREHOUSE", 37.2808, 49.5832, 36000, 1360L, now),
                new Warehouse("QOM", "Qom Regional Hub", "مرکز منطقه‌ای قم", "Qom", "قم", "REGIONAL_WAREHOUSE", 34.6416, 50.8746, 40000, 1250L, now),
                new Warehouse("SMN", "Semnan Regional Hub", "مرکز منطقه‌ای سمنان", "Semnan", "سمنان", "REGIONAL_WAREHOUSE", 35.5769, 53.3953, 42000, 1180L, now),
                new Warehouse("YZD", "Yazd Regional Hub", "مرکز منطقه‌ای یزد", "Yazd", "یزد", "REGIONAL_WAREHOUSE", 31.8974, 54.3569, 35000, 1220L, now),
                new Warehouse("KSH", "Kermanshah Regional Hub", "مرکز منطقه‌ای کرمانشاه", "Kermanshah", "کرمانشاه", "REGIONAL_WAREHOUSE", 34.3142, 47.0650, 38000, 1310L, now)
        );
        return warehouseRepository.saveAll(list);
    }

    private List<ProductCategory> seedCategories() {
        String[][] defs = {
                {"CAT-01", "Cooking Oils", "روغن خوراکی", "false", "365", "false"},
                {"CAT-02", "Rice & Grains", "برنج و غلات", "false", "540", "false"},
                {"CAT-03", "Dairy & Milk", "لبنیات و شیر", "true", "21", "true"},
                {"CAT-04", "Beverages & Juices", "نوشیدنی و آبمیوه", "false", "270", "false"},
                {"CAT-05", "Pasta & Noodles", "ماکارونی و پاستا", "false", "540", "false"},
                {"CAT-06", "Tea & Coffee", "چای و قهوه", "false", "730", "false"},
                {"CAT-07", "Canned Foods", "کنسرویجات", "false", "540", "false"},
                {"CAT-08", "Snacks & Biscuits", "تنقلات و بیسکویت", "false", "240", "false"},
                {"CAT-09", "Detergents & Laundry", "شوینده و پودر لباسشویی", "false", "900", "false"},
                {"CAT-10", "Personal Care", "بهداشت فردی", "false", "730", "false"},
                {"CAT-11", "Baby Care", "محصولات کودک", "false", "730", "false"},
                {"CAT-12", "Paper & Tissue", "دستمال کاغذی", "false", "1095", "false"},
                {"CAT-13", "Frozen Foods", "مواد غذایی منجمد", "true", "180", "true"},
                {"CAT-14", "Sauces & Condiments", "سس و چاشنی", "false", "365", "false"},
                {"CAT-15", "Sugar & Confectionery", "قند و شیرینی", "false", "540", "false"},
                {"CAT-16", "Mineral Water", "آب معدنی", "false", "365", "false"},
                {"CAT-17", "Breakfast Cereals", "غلات صبحانه", "false", "300", "false"},
                {"CAT-18", "Spices & Seasonings", "ادویه و طعم‌دهنده", "false", "730", "false"},
                {"CAT-19", "Dried Fruits & Nuts", "خشکبار و آجیل", "false", "365", "false"},
                {"CAT-20", "Household Cleaners", "تمیزکننده خانگی", "false", "900", "false"}
        };
        List<ProductCategory> list = new ArrayList<>();
        for (String[] d : defs) {
            list.add(new ProductCategory(d[0], d[1], d[2], Boolean.parseBoolean(d[3]), Integer.parseInt(d[4]), Boolean.parseBoolean(d[5])));
        }
        return productCategoryRepository.saveAll(list);
    }

    private List<Product> seedProducts(List<ProductCategory> categories, Random rng) {
        List<Product> list = new ArrayList<>();
        // PRD-001 is the hero FMCG SKU for the Mashhad shortage scenario
        list.add(new Product("PRD-001", "Sunflower Cooking Oil 1.5L (12-Pack)", "روغن آفتابگردان ۱.۵ لیتری (بسته ۱۲ عددی)",
                "CAT-01", 480000L, 360000L, 12, 18.0, true, 15.0));
        list.add(new Product("PRD-002", "Hashemi Premium Rice 10kg Bag", "برنج ممتاز هاشمی ۱۰ کیلویی",
                "CAT-02", 950000L, 740000L, 4, 40.0, false, 0.0));
        list.add(new Product("PRD-003", "UHT Low-Fat Milk 1L (12-Pack)", "شیر کم‌چرب فرادما ۱ لیتری (کارتن ۱۲ عددی)",
                "CAT-03", 320000L, 245000L, 12, 12.6, false, 0.0));
        list.add(new Product("PRD-004", "Ceylon Black Tea 500g (24-Pack)", "چای سیاه سیلان ۵۰۰ گرمی (کارتن ۲۴ عددی)",
                "CAT-06", 620000L, 470000L, 24, 13.0, true, 10.0));
        list.add(new Product("PRD-005", "Tomato Paste 800g Tin (12-Pack)", "رب گوجه‌فرنگی ۸۰۰ گرمی (کارتن ۱۲ عددی)",
                "CAT-07", 410000L, 310000L, 12, 10.5, false, 0.0));

        for (int i = 6; i <= 100; i++) {
            ProductCategory cat = categories.get((i - 1) % categories.size());
            String sku = String.format("PRD-%03d", i);
            long basePrice = 180000L + (rng.nextInt(45) * 15000L);
            long cost = Math.round(basePrice * 0.74);
            int units = (i % 3 == 0) ? 24 : 12;
            double weight = 4.5 + (rng.nextInt(15));
            boolean promo = (i % 7 == 0);
            double discount = promo ? (5.0 + (i % 3) * 5.0) : 0.0;
            list.add(new Product(
                    sku,
                    cat.getNameEn() + " SKU #" + i,
                    cat.getNameFa() + " کد " + i,
                    cat.getCode(),
                    basePrice,
                    cost,
                    units,
                    weight,
                    promo,
                    discount
            ));
        }
        return productRepository.saveAll(list);
    }

    private List<RetailCustomer> seedCustomers(List<Warehouse> warehouses, Random rng) {
        String[] tiers = {"HYPERMARKET", "SUPERMARKET", "REGIONAL_CHAIN", "CONVENIENCE"};
        List<RetailCustomer> list = new ArrayList<>();
        for (int i = 1; i <= 500; i++) {
            Warehouse wh = warehouses.get(1 + ((i - 1) % (warehouses.size() - 1)));
            String code = String.format("CUST-%03d", i);
            String tier = tiers[i % tiers.length];
            double latOffset = (rng.nextDouble() - 0.5) * 0.35;
            double lonOffset = (rng.nextDouble() - 0.5) * 0.35;
            list.add(new RetailCustomer(
                    code,
                    wh.getCityEn() + " Retail Partner #" + i,
                    "فروشگاه زنجیره‌ای " + wh.getCityFa() + " #" + i,
                    wh.getCityEn(),
                    wh.getCode(),
                    tier,
                    Math.round((wh.getLatitude() + latOffset) * 10000.0) / 10000.0,
                    Math.round((wh.getLongitude() + lonOffset) * 10000.0) / 10000.0
            ));
        }
        return retailCustomerRepository.saveAll(list);
    }

    private List<FleetVehicle> seedFleet(List<Warehouse> warehouses, Random rng) {
        String[] types = {"HEAVY_TRUCK", "MEDIUM_TRUCK", "REFRIGERATED_TRUCK", "VAN"};
        int[] caps = {1000, 650, 800, 350};
        long[] fixedCosts = {2500000L, 1800000L, 2900000L, 1100000L};
        long[] perKmCosts = {28000L, 21000L, 32000L, 14000L};

        List<FleetVehicle> list = new ArrayList<>();
        for (int i = 1; i <= 50; i++) {
            Warehouse home = warehouses.get((i - 1) % warehouses.size());
            int tIdx = (i - 1) % types.length;
            String status = (i % 11 == 0) ? "MAINTENANCE" : ((i % 4 == 0) ? "IN_TRANSIT" : "AVAILABLE");
            double util = "MAINTENANCE".equals(status) ? 0.0 : (55.0 + rng.nextInt(40));
            list.add(new FleetVehicle(
                    String.format("VEH-%03d", i),
                    String.format("%02d-A-%03d-IR%02d", 10 + (i % 80), 100 + i * 7 % 899, 11 + (i % 77)),
                    types[tIdx],
                    home.getCode(),
                    home.getCode(),
                    caps[tIdx],
                    "REFRIGERATED_TRUCK".equals(types[tIdx]),
                    fixedCosts[tIdx],
                    perKmCosts[tIdx],
                    status,
                    Math.round(util * 10.0) / 10.0
            ));
        }
        return fleetVehicleRepository.saveAll(list);
    }

    private void seedInventory(List<Warehouse> warehouses, List<Product> products, Random rng, Instant simTime) {
        List<InventoryItem> items = new ArrayList<>();
        LocalDate baseDate = LocalDate.of(2026, 12, 12);
        // Seed top 20 SKUs across all 13 warehouses = 260 items
        int skuCount = Math.min(20, products.size());
        for (Warehouse wh : warehouses) {
            for (int pIdx = 0; pIdx < skuCount; pIdx++) {
                Product p = products.get(pIdx);
                if ("MSH".equals(wh.getCode()) && "PRD-001".equals(p.getSku())) {
                    // Exact Mashhad crisis fixture
                    items.add(new InventoryItem("MSH", "PRD-001", 1800, 0, 0, 600, 1500, 2.0, baseDate.plusDays(185), simTime));
                    continue;
                }
                if ("SMN".equals(wh.getCode()) && "PRD-001".equals(p.getSku())) {
                    // Exact Semnan surplus fixture (transferable = 2500)
                    items.add(new InventoryItem("SMN", "PRD-001", 3500, 0, 0, 1000, 1400, 1.5, baseDate.plusDays(210), simTime));
                    continue;
                }
                if ("THR".equals(wh.getCode()) && "PRD-001".equals(p.getSku())) {
                    // Exact Tehran hub surplus fixture (transferable = 4500)
                    items.add(new InventoryItem("THR", "PRD-001", 6000, 0, 0, 1500, 2200, 1.0, baseDate.plusDays(240), simTime));
                    continue;
                }

                boolean isCentral = "CENTRAL_DC".equals(wh.getWarehouseType());
                int onHand = isCentral ? (3800 + rng.nextInt(3200)) : (1100 + rng.nextInt(2600));
                int safety = isCentral ? (900 + rng.nextInt(400)) : (400 + rng.nextInt(350));
                int inbound = (rng.nextInt(5) == 0) ? (200 + rng.nextInt(400)) : 0;
                int reorder = safety + 400;
                double lead = isCentral ? 1.0 : (1.5 + rng.nextInt(3) * 0.5);
                items.add(new InventoryItem(
                        wh.getCode(),
                        p.getSku(),
                        onHand,
                        0,
                        inbound,
                        safety,
                        reorder,
                        lead,
                        baseDate.plusDays(90 + rng.nextInt(240)),
                        simTime
                ));
            }
        }
        inventoryItemRepository.saveAll(items);
    }

    private void seedOrders(List<RetailCustomer> customers, List<Product> products, Random rng, Instant simTime) {
        List<CustomerOrder> orders = new ArrayList<>();
        LocalDate endDate = LocalDate.of(2026, 12, 12);
        for (int i = 1; i <= 520; i++) {
            RetailCustomer cust = customers.get((i - 1) % customers.size());
            Product prod = products.get(rng.nextInt(Math.min(20, products.size())));
            int ordered = 30 + rng.nextInt(180);
            boolean partial = (i % 19 == 0);
            int fulfilled = partial ? Math.max(10, ordered - (15 + rng.nextInt(30))) : ordered;
            int shortfall = ordered - fulfilled;
            String status = shortfall == 0 ? "FULFILLED" : (fulfilled > 0 ? "PARTIAL" : "STOCKOUT");
            long total = (long) ordered * prod.getUnitPriceToman();
            LocalDate orderDate = endDate.minusDays(rng.nextInt(30));
            orders.add(new CustomerOrder(
                    String.format("ORD-2026-%04d", i),
                    cust.getCustomerCode(),
                    cust.getAssignedWarehouseCode(),
                    prod.getSku(),
                    ordered,
                    fulfilled,
                    shortfall,
                    total,
                    status,
                    prod.isPromoActive(),
                    orderDate,
                    simTime.minus(rng.nextInt(720), ChronoUnit.HOURS)
            ));
        }
        customerOrderRepository.saveAll(orders);
    }

    private void seedShipments(List<Warehouse> warehouses, List<Product> products, List<FleetVehicle> vehicles, Random rng, Instant simTime) {
        List<Shipment> shipments = new ArrayList<>();
        List<CorridorCatalog.Corridor> corridors = CorridorCatalog.CORRIDORS;
        for (int i = 1; i <= 36; i++) {
            CorridorCatalog.Corridor c = corridors.get((i - 1) % corridors.size());
            Product prod = products.get((i - 1) % 10);
            FleetVehicle veh = vehicles.get((i - 1) % vehicles.size());
            int qty = 400 + (i % 5) * 150;
            boolean anomaly = (i == 7 || i == 19 || i == 29);
            long costPerCarton = anomaly ? (long) (c.costPerCartonToman() * 1.85) : c.costPerCartonToman();
            long totalCost = costPerCarton * qty;
            double delay = anomaly ? 4.5 : (i % 6 == 0 ? 1.2 : 0.0);
            boolean delivered = i <= 28;
            Instant dispatched = simTime.minus((long) (37 - i) * 5, ChronoUnit.HOURS);
            Instant deliveredAt = delivered ? dispatched.plus((long) (c.transitHours() + delay), ChronoUnit.HOURS) : null;
            shipments.add(new Shipment(
                    String.format("SHP-%03d", i),
                    "INTER_WAREHOUSE_TRANSFER",
                    c.fromCode(),
                    c.toCode(),
                    prod.getSku(),
                    qty,
                    veh.getVehicleCode(),
                    c.distanceKm(),
                    c.transitHours(),
                    delivered ? c.transitHours() + delay : null,
                    delay,
                    totalCost,
                    costPerCarton,
                    delivered ? "DELIVERED" : (delay > 0 ? "DELAYED" : "IN_TRANSIT"),
                    anomaly,
                    dispatched,
                    deliveredAt
            ));
        }
        shipmentRepository.saveAll(shipments);
    }

    private void seedForecasts(List<Warehouse> warehouses, List<Product> products, Random rng, Instant simTime) {
        List<DemandForecast> forecasts = new ArrayList<>();
        LocalDate forecastDate = LocalDate.of(2026, 12, 12);
        Map<String, InventoryItem> invMap = new HashMap<>();
        for (InventoryItem item : inventoryItemRepository.findAll()) {
            invMap.put(item.getWarehouseCode() + "|" + item.getProductSku(), item);
        }

        int[][] horizons = {{1, 0}, {7, 1}, {30, 2}};
        String[] labels = {"24h", "7d", "30d"};

        for (Warehouse wh : warehouses) {
            for (int pIdx = 0; pIdx < 5; pIdx++) {
                Product p = products.get(pIdx);
                InventoryItem inv = invMap.get(wh.getCode() + "|" + p.getSku());
                int onHand = inv != null ? inv.getOnHandCartons() : 2000;
                int reserved = inv != null ? inv.getReservedCartons() : 0;
                int inbound = inv != null ? inv.getInboundCartons() : 0;
                int safety = inv != null ? inv.getSafetyStockCartons() : 500;

                for (int h = 0; h < horizons.length; h++) {
                    int days = horizons[h][0];
                    String label = labels[h];
                    int predicted;
                    if ("MSH".equals(wh.getCode()) && "PRD-001".equals(p.getSku())) {
                        predicted = switch (days) {
                            case 1 -> 740;
                            case 7 -> 5000;
                            default -> 19500;
                        };
                    } else {
                        int dailyBase = "CENTRAL_DC".equals(wh.getWarehouseType()) ? 380 : (140 + rng.nextInt(140));
                        predicted = dailyBase * days;
                    }
                    int lower = (int) Math.round(predicted * 0.89);
                    int upper = (int) Math.round(predicted * 1.116);
                    int demandForRisk = days == 7 ? predicted : (int) Math.round(predicted * (7.0 / days));
                    InventoryStockCalculator.RiskAssessment risk = InventoryStockCalculator.assessStockoutRisk(
                            onHand, reserved, inbound, safety, demandForRisk
                    );
                    forecasts.add(new DemandForecast(
                            wh.getCode(),
                            p.getSku(),
                            days,
                            label,
                            predicted,
                            lower,
                            upper,
                            risk.riskScore(),
                            risk.riskLevel(),
                            risk.projectedShortageCartons(),
                            "lightgbm",
                            "lgbm-v1.0",
                            forecastDate,
                            simTime
                    ));
                }
            }
        }
        demandForecastRepository.saveAll(forecasts);
    }

    private void seedAlerts(Instant simTime) {
        List<OperationalAlert> alerts = List.of(
                buildMashhadAlert(simTime),
                new OperationalAlert(
                        "ALT-ANM-002",
                        "TRANSPORT_COST_ANOMALY",
                        "CRITICAL",
                        "AHW",
                        "PRD-002",
                        "Abnormal Freight Tariff Spike on Isfahan-Ahvaz Corridor",
                        "جهش غیرعادی هزینه حمل در مسیر اصفهان-اهواز",
                        "Isolation Forest detected 85% transport cost deviation on shipment SHP-007 (7,955 Toman/carton vs 4,300 baseline).",
                        "الگوریتم تشخیص ناهنجاری افزایش ۸۵ درصدی هزینه حمل در محموله SHP-007 را شناسایی کرد.",
                        7955.0,
                        4300.0,
                        "OPEN",
                        simTime.minus(3, ChronoUnit.HOURS)
                ),
                new OperationalAlert(
                        "ALT-CAP-003",
                        "CAPACITY_THRESHOLD",
                        "HIGH",
                        "THR-DC",
                        "PRD-004",
                        "Tehran Central DC Approaching Peak Seasonal Utilization",
                        "نزدیک شدن مرکز توزیع تهران به سقف ظرفیت فصلی",
                        "Storage utilization crossed 82% ahead of Yalda seasonal demand surge.",
                        "ضریب اشغال انبار مرکزی تهران در آستانه شب یلدا از ۸۲ درصد عبور کرده است.",
                        82.4,
                        80.0,
                        "OPEN",
                        simTime.minus(5, ChronoUnit.HOURS)
                ),
                new OperationalAlert(
                        "ALT-DLY-004",
                        "DELAY_DISRUPTION",
                        "WARNING",
                        "TBZ",
                        "PRD-003",
                        "Winter Weather Delay on Tehran-Tabriz Highway",
                        "تاخیر ناشی از شرایط جوی در محور تهران-تبریز",
                        "Average transit duration increased by 4.5 hours due to snow along Zanjan pass.",
                        "میانگین زمان حمل در گردنه زنجان به دلیل بارش برف ۴.۵ ساعت افزایش یافته است.",
                        4.5,
                        2.0,
                        "OPEN",
                        simTime.minus(6, ChronoUnit.HOURS)
                )
        );
        operationalAlertRepository.saveAll(alerts);
    }

    private OperationalAlert buildMashhadAlert(Instant simTime) {
        return new OperationalAlert(
                "ALT-MSH-001",
                "STOCKOUT_RISK",
                "CRITICAL",
                "MSH",
                "PRD-001",
                "Critical 7-Day Stockout Risk in Mashhad (3,200 Cartons Shortage)",
                "ریسک بحرانی کمبود موجودی ۷ روزه در انبار مشهد (کسری ۳,۲۰۰ کارتن)",
                "Mashhad Regional Hub holds 1,800 cartons of Sunflower Cooking Oil (PRD-001) against 5,000 cartons predicted 7-day demand (shortage = 3,200 cartons). Immediate multi-source redistribution recommended.",
                "مرکز منطقه‌ای مشهد تنها ۱,۸۰۰ کارتن روغن آفتابگردان (PRD-001) در برابر پیش‌بینی تقاضای ۵,۰۰۰ کارتنی ۷ روز آینده دارد (کسری ۳,۲۰۰ کارتن). انتقال فوری موجودی از سمنان و تهران توصیه می‌شود.",
                3200.0,
                600.0,
                "OPEN",
                simTime.minus(2, ChronoUnit.HOURS)
        );
    }

    private void seedKnowledgeDocuments(Instant simTime) {
        List<KnowledgeDocument> docs = List.of(
                new KnowledgeDocument("POL-TRF-001",
                        "Inter-Warehouse Emergency Redistribution SOP",
                        "دستورالعمل انتقال اضطراری موجودی بین انبارها",
                        "INVENTORY_POLICY", "bilingual", "1.0",
                        "ADMIN,LOGISTICS_MANAGER,WAREHOUSE_OPERATOR,ANALYST,AUDITOR", true,
                        "SOP POL-TRF-001: Whenever any regional hub faces a projected 7-day stockout exceeding safety stock, prioritize lowest-cost neighboring hubs (e.g. Semnan to Mashhad at 4,000 Toman/carton) before Tehran DC (6,000 Toman/carton). Source hubs must never breach their safety stock floor without executive override. دستورالعمل: اولویت انتقال با نزدیک‌ترین انبار دارای مازاد بالای موجودی اطمینان است.",
                        4, simTime),
                new KnowledgeDocument("POL-HITL-002",
                        "Human-in-the-Loop Approval & Segregation of Duties Policy",
                        "سیاست تایید انسانی و تفکیک وظایف در تصمیمات هوش مصنوعی",
                        "GOVERNANCE", "bilingual", "1.0",
                        "ADMIN,LOGISTICS_MANAGER,WAREHOUSE_OPERATOR,ANALYST,AUDITOR", true,
                        "SOP POL-HITL-002: AI agents may only propose PENDING_APPROVAL recommendations and can never self-approve or directly mutate warehouse inventory. Only LOGISTICS_MANAGER or ADMIN roles may approve or reject transfers. Every decision is immutably logged in audit_logs.",
                        4, simTime),
                new KnowledgeDocument("POL-SAF-003",
                        "Safety Stock Protection & Service Level Standards",
                        "استاندارد حفاظت از موجودی اطمینان و سطح خدمت",
                        "INVENTORY_POLICY", "bilingual", "1.0",
                        "ADMIN,LOGISTICS_MANAGER,WAREHOUSE_OPERATOR,ANALYST,AUDITOR", true,
                        "SOP POL-SAF-003: Regional hubs must maintain minimum safety stock equal to 2.5 days of peak demand (e.g. 600 cartons in Mashhad, 1,000 in Semnan, 1,500 in Tehran). Target inventory fill rate is >= 95%.",
                        4, simTime),
                new KnowledgeDocument("POL-FLT-004",
                        "Fleet Dispatch & Heavy Truck Capacity Guidelines",
                        "راهنمای اعزام ناوگان و ظرفیت کامیون‌های سنگین",
                        "TRANSPORTATION", "bilingual", "1.0",
                        "ADMIN,LOGISTICS_MANAGER,WAREHOUSE_OPERATOR,ANALYST,AUDITOR", true,
                        "SOP POL-FLT-004: Heavy trucks carry up to 1,000 cartons per dispatch on inter-city corridors. Transfers over 600 km require dual-driver compliance and transit SLA under 24 hours.",
                        4, simTime),
                new KnowledgeDocument("POL-CLD-005",
                        "Cold Chain Handling for Dairy & Frozen FMCG",
                        "پروتکل زنجیره سرد برای لبنیات و محصولات منجمد",
                        "QUALITY", "bilingual", "1.0",
                        "ADMIN,LOGISTICS_MANAGER,WAREHOUSE_OPERATOR,ANALYST,AUDITOR", true,
                        "SOP POL-CLD-005: Dairy (CAT-03) and Frozen (CAT-13) SKUs must exclusively use REFRIGERATED_TRUCK vehicles maintaining 2-4°C telemetry.",
                        4, simTime),
                new KnowledgeDocument("POL-ANM-006",
                        "Transport Cost Anomaly Escalation Procedure",
                        "فرآیند رسیدگی به ناهنجاری هزینه حمل‌ونقل",
                        "FINANCE_AUDIT", "bilingual", "1.0",
                        "ADMIN,LOGISTICS_MANAGER,ANALYST,AUDITOR", true,
                        "SOP POL-ANM-006: Any shipment exceeding corridor baseline tariff by >35% is flagged by Isolation Forest and requires Logistics Manager or Auditor review within 24 hours.",
                        4, simTime),
                new KnowledgeDocument("POL-FOR-007",
                        "Demand Forecasting Accuracy & Drift Governance",
                        "حاکمیت دقت پیش‌بینی تقاضا و پایش انحراف مدل",
                        "ANALYTICS", "bilingual", "1.0",
                        "ADMIN,LOGISTICS_MANAGER,ANALYST,AUDITOR", true,
                        "SOP POL-FOR-007: LightGBM models are evaluated via WAPE, MAE, and RMSE against seasonal baselines. If WAPE exceeds 18%, a MODEL_DEGRADATION alert is raised and retraining is scheduled.",
                        4, simTime),
                new KnowledgeDocument("POL-SEC-008",
                        "Sovereign Offline Air-Gapped Operations Policy",
                        "سیاست عملیات بومی و آفلاین بدون خروج داده",
                        "SECURITY", "bilingual", "1.0",
                        "ADMIN,AUDITOR", true,
                        "SOP POL-SEC-008: When APP_ALLOW_EXTERNAL_NETWORK=false, all LLM, embedding, map, and solver traffic must remain strictly within the local sovereign allowlist.",
                        4, simTime),
                new KnowledgeDocument("POL-YLD-009",
                        "Seasonal Peak Readiness (Yalda & Nowruz Playbook)",
                        "راهنمای آمادگی پیک تقاضای فصلی (یلدا و نوروز)",
                        "OPERATIONS", "bilingual", "1.0",
                        "ADMIN,LOGISTICS_MANAGER,WAREHOUSE_OPERATOR,ANALYST,AUDITOR", true,
                        "SOP POL-YLD-009: During Yalda and Nowruz peaks, Mashhad and Shiraz hubs experience 35-60% demand surges in cooking oil, rice, and tea. Pre-position surplus stock in Semnan and Qom staging hubs.",
                        4, simTime),
                new KnowledgeDocument("POL-EMB-010",
                        "Tehran and Semnan Outbound Embargo",
                        "ممنوعیت خروج کالا از انبارهای تهران و سمنان",
                        "POLICY", "fa", "1.0",
                        "ADMIN,LOGISTICS_MANAGER,WAREHOUSE_OPERATOR,ANALYST,AUDITOR", true,
                        "از انبارهای تهران و سمنان هیچ کالایی خارج نشود.",
                        1, simTime)
        );
        knowledgeDocumentRepository.saveAll(docs);
    }

    private void seedSimulationState(int seed, Instant simTime) {
        simulationStateRepository.save(new SimulationState(
                1,
                properties.getSimulation().getDemoProfile(),
                seed,
                simTime,
                false,
                1.0,
                "MASHHAD_SHORTAGE",
                12,
                simTime
        ));
    }

    private void seedInitialScenarioAndRecommendation(Instant simTime) {
        String mashhadAllocationsJson = """
                [
                  {"sourceWarehouseCode":"SMN","destinationWarehouseCode":"MSH","productSku":"PRD-001","quantityCartons":2500,"vehiclesUsed":3,"costToman":10000000,"transitHours":9.5},
                  {"sourceWarehouseCode":"THR","destinationWarehouseCode":"MSH","productSku":"PRD-001","quantityCartons":700,"vehiclesUsed":1,"costToman":4200000,"transitHours":11.5}
                ]
                """.trim();

        String baselineAllocationsJson = """
                [
                  {"sourceWarehouseCode":"THR","destinationWarehouseCode":"MSH","productSku":"PRD-001","quantityCartons":3200,"vehiclesUsed":4,"costToman":19200000,"transitHours":11.5}
                ]
                """.trim();

        optimizationScenarioRepository.saveAll(List.of(
                new OptimizationScenario(
                        "SCN-MSH-OPT-001",
                        "Optimal Multi-Source Mashhad Replenishment (SMN + THR)",
                        "MIN_COST",
                        "MSH",
                        "PRD-001",
                        3200,
                        3200,
                        0,
                        14200000L,
                        19200000L,
                        5000000L,
                        4,
                        11.5,
                        "ortools",
                        "OPTIMAL",
                        true,
                        14.2,
                        mashhadAllocationsJson,
                        simTime.minus(1, ChronoUnit.HOURS)
                ),
                new OptimizationScenario(
                        "SCN-MSH-BASE-001",
                        "Single-Source Tehran Baseline",
                        "BASELINE",
                        "MSH",
                        "PRD-001",
                        3200,
                        3200,
                        0,
                        19200000L,
                        19200000L,
                        0L,
                        4,
                        11.5,
                        "ortools",
                        "OPTIMAL",
                        false,
                        4.1,
                        baselineAllocationsJson,
                        simTime.minus(1, ChronoUnit.HOURS)
                )
        ));

        Recommendation rec = new Recommendation();
        rec.setRecommendationCode("REC-MSH-001");
        rec.setRecommendationType("INVENTORY_REDISTRIBUTION");
        rec.setStatus("PENDING_APPROVAL");
        rec.setSourceWarehouseCode("SMN");
        rec.setDestinationWarehouseCode("MSH");
        rec.setProductSku("PRD-001");
        rec.setTotalTransferCartons(3200);
        rec.setEstimatedCostToman(14200000L);
        rec.setBaselineCostToman(19200000L);
        rec.setEstimatedSavingsToman(5000000L);
        rec.setScenarioCode("SCN-MSH-OPT-001");
        rec.setAllocationsJson(mashhadAllocationsJson);
        rec.setRationaleEn("OR-Tools proven optimal redistribution: transfer 2,500 cartons from Semnan (4,000 Toman/carton) and 700 cartons from Tehran (6,000 Toman/carton) to Mashhad to cover the 3,200-carton shortage at 14,200,000 Toman total cost, saving 5,000,000 Toman (26.04%) vs single-source Tehran baseline while preserving all safety stock floors.");
        rec.setRationaleFa("سناریوی بهینه OR-Tools: انتقال ۲,۵۰۰ کارتن از سمنان (۴,۰۰۰ تومان/کارتن) و ۷۰۰ کارتن از تهران (۶,۰۰۰ تومان/کارتن) به مشهد جهت پوشش کامل کسری ۳,۲۰۰ کارتنی با هزینه کل ۱۴,۲۰۰,۰۰۰ تومان و صرفه‌جویی ۵,۰۰۰,۰۰۰ تومان (۲۶.۰۴٪) نسبت به ارسال تک‌مبدا از تهران با حفظ کامل موجودی اطمینان.");
        rec.setPolicyCitationsJson("[{\"docCode\":\"POL-TRF-001\",\"titleEn\":\"Inter-Warehouse Emergency Redistribution SOP\",\"titleFa\":\"دستورالعمل انتقال اضطراری موجودی بین انبارها\",\"version\":\"1.0\"},{\"docCode\":\"POL-HITL-002\",\"titleEn\":\"Human-in-the-Loop Approval Policy\",\"titleFa\":\"سیاست تایید انسانی\",\"version\":\"1.0\"}]");
        rec.setCreatedBy("ai-agent");
        rec.setCreatedByAi(true);
        rec.setCreatedAt(simTime.minus(45, ChronoUnit.MINUTES));
        rec.setUpdatedAt(simTime.minus(45, ChronoUnit.MINUTES));
        recommendationRepository.save(rec);
    }

    private void ensureDemoEmbargoPolicyInitialized() {
        Instant now = Instant.now();
        if (policyEpochFenceRepository.findById(PolicyEnforcementService.EPOCH_FENCE_ID).isEmpty()) {
            policyEpochFenceRepository.saveAndFlush(
                    new PolicyEpochFence(PolicyEnforcementService.EPOCH_FENCE_ID, 1L, now)
            );
        }

        if (knowledgeDocumentRepository.findByDocCode("POL-EMB-010").isEmpty()) {
            knowledgeDocumentRepository.saveAndFlush(new KnowledgeDocument(
                    "POL-EMB-010",
                    "Tehran and Semnan Outbound Embargo",
                    "ممنوعیت خروج کالا از انبارهای تهران و سمنان",
                    "POLICY", "fa", "1.0",
                    "ADMIN,LOGISTICS_MANAGER,WAREHOUSE_OPERATOR,ANALYST,AUDITOR", true,
                    "از انبارهای تهران و سمنان هیچ کالایی خارج نشود.",
                    1, now
            ));
            log.info("Inserted missing POL-EMB-010 knowledge document for v1.0.1 upgrade.");
        }

        List<OrganizationalPolicy> existing = organizationalPolicyRepository
                .findBySourceDocumentCodeOrderByPolicyCodeAsc("POL-EMB-010");
        if (existing.isEmpty()) {
            organizationalPolicyService.extractFromDocument("POL-EMB-010");
            existing = organizationalPolicyRepository
                    .findBySourceDocumentCodeOrderByPolicyCodeAsc("POL-EMB-010");
            log.info("Extracted {} candidate policy record(s) from POL-EMB-010.", existing.size());
        }

        if (properties.getPolicy().isDemoEmbargoActive()) {
            for (OrganizationalPolicy policy : existing) {
                if ("DRAFT".equalsIgnoreCase(policy.getStatus())) {
                    organizationalPolicyService.activateSeededPolicyAsSystem(
                            policy.getPolicyCode(),
                            "admin",
                            "Controlled demo initialization of POL-EMB-010 mandatory embargo"
                    );
                    log.info("Activated seeded policy {} traceably as admin for controlled demo profile.",
                            policy.getPolicyCode());
                }
            }
        }
    }

    private void seedPolicyEpochAndInitialEmbargo(Instant simTime) {
        if (policyEpochFenceRepository.findById(PolicyEnforcementService.EPOCH_FENCE_ID).isEmpty()) {
            policyEpochFenceRepository.saveAndFlush(
                    new PolicyEpochFence(PolicyEnforcementService.EPOCH_FENCE_ID, 1L, simTime)
            );
        } else {
            PolicyEpochFence fence = policyEpochFenceRepository.findById(PolicyEnforcementService.EPOCH_FENCE_ID).orElseThrow();
            fence.setPolicyEpoch(1L);
            fence.setUpdatedAt(simTime);
            policyEpochFenceRepository.saveAndFlush(fence);
        }

        List<Map<String, Object>> extracted = organizationalPolicyService.extractFromDocument("POL-EMB-010");
        if (properties.getPolicy().isDemoEmbargoActive() && !extracted.isEmpty()) {
            String policyCode = String.valueOf(extracted.get(0).get("policyCode"));
            organizationalPolicyService.activateSeededPolicyAsSystem(
                    policyCode,
                    "admin",
                    "Controlled demo initialization of POL-EMB-010 mandatory embargo"
            );
        }
    }
}
