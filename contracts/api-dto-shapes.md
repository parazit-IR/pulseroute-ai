# PulseRoute AI — Canonical REST DTO Field Shapes (`/api/v1/*`)

All Spring Boot `/api/v1/*` endpoints use **JSON `camelCase`** keys and return UTF-8 responses with `X-Correlation-ID` response header.
All Python FastAPI `/internal/v1/*` endpoints use **JSON `snake_case`** keys as defined in `contracts/ai-service-contract.json`.

## 1. Authentication (`/api/v1/auth`)
- **Demo Users** (seeded automatically with BCrypt):
  - `admin` / `Admin@1234` -> role `ADMIN`
  - `manager` / `Manager@1234` -> role `LOGISTICS_MANAGER`
  - `operator` / `Operator@1234` -> role `WAREHOUSE_OPERATOR`
  - `analyst` / `Analyst@1234` -> role `ANALYST`
  - `auditor` / `Auditor@1234` -> role `AUDITOR`
- `POST /api/v1/auth/login`
  - Request: `{ "username": "manager", "password": "Manager@1234" }`
  - Response: `{ "token": "<jwt>", "username": "manager", "fullNameEn": "Sara Mohammadi", "fullNameFa": "سارا محمدی", "role": "LOGISTICS_MANAGER", "expiresInSeconds": 28800 }`
- `GET /api/v1/auth/me`
  - Response: `{ "username": "...", "fullNameEn": "...", "fullNameFa": "...", "role": "..." }`

## 2. Executive Dashboard (`/api/v1/dashboard/summary`)
- `GET /api/v1/dashboard/summary`
  - Response:
  ```json
  {
    "operatingProfile": "DEMO",
    "llmProvider": "mock",
    "llmModel": "qwen2.5:7b",
    "deterministicMockLlm": true,
    "simulatedTime": "2026-12-12T14:00:00Z",
    "simulationRunning": false,
    "activeCrisis": "MASHHAD_SHORTAGE",
    "kpis": {
      "inventoryFillRatePct": 94.2,
      "totalTransportationCostToman": 485200000,
      "activeCriticalAlerts": 3,
      "highStockoutRiskItems": 8,
      "forecastAccuracyPct": 89.4,
      "forecastWapePct": 10.6,
      "pendingApprovals": 2,
      "fleetUtilizationPct": 76.0,
      "warehouseUtilizationPct": 71.5
    },
    "inventoryVsDemandSeries": [
      { "label": "Mashhad", "labelFa": "مشهد", "availableCartons": 1800, "predictedDemandCartons": 5000, "safetyStockCartons": 900 }
    ],
    "transportCostTrends": [
      { "date": "2026-12-06", "costToman": 68400000, "shipmentsCount": 14, "anomalyCount": 0 }
    ],
    "warehouseRiskRanking": [
      { "warehouseCode": "MSH", "nameEn": "Mashhad Regional Hub", "nameFa": "مرکز منطقه‌ای مشهد", "cityEn": "Mashhad", "cityFa": "مشهد", "utilizationPct": 64.2, "stockoutRiskScore": 0.88, "riskLevel": "CRITICAL", "openAlerts": 2 }
    ],
    "criticalIncidentTimeline": [
      { "id": "ALT-001", "timestamp": "2026-12-12T12:00:00Z", "severity": "CRITICAL", "warehouseCode": "MSH", "titleEn": "...", "titleFa": "..." }
    ]
  }
  ```

## 3. Warehouses (`/api/v1/warehouses`)
- `GET /api/v1/warehouses` -> `Array<WarehouseDto>`:
  `{ "id": 1, "code": "THR-DC", "nameEn": "Tehran Central DC", "nameFa": "مرکز توزیع مرکزی تهران", "cityEn": "Tehran", "cityFa": "تهران", "warehouseType": "CENTRAL_DC", "latitude": 35.6892, "longitude": 51.3890, "capacityCartons": 120000, "currentStockCartons": 84500, "utilizationPct": 70.4, "riskLevel": "LOW", "openAlerts": 0, "operatingCostPerCartonToman": 1200 }`
- `GET /api/v1/warehouses/{code}` -> single `WarehouseDetailDto` (includes `topInventoryItems`, `recentShipments`).
- `GET /api/v1/warehouses/map-geojson` -> GeoJSON `FeatureCollection` with warehouse `Point` features and transport corridor `LineString` features (100% offline!).

## 4. Products (`/api/v1/products`)
- `GET /api/v1/products?page=0&size=50&category=&search=`
  - Response: `{ "items": [ { "id": 1, "sku": "PRD-001", "nameEn": "...", "nameFa": "...", "categoryCode": "CAT-01", "categoryNameEn": "...", "categoryNameFa": "...", "unitPriceToman": 480000, "unitCostToman": 360000, "unitsPerCarton": 12, "weightKgPerCarton": 6.5, "promoActive": true, "promoDiscountPct": 15.0, "perishable": false, "coldChainRequired": false } ], "total": 100, "page": 0, "size": 50 }`

## 5. Inventory (`/api/v1/inventory`)
- `GET /api/v1/inventory?warehouseCode=&productSku=&riskOnly=false&page=0&size=50`
  - Response: `{ "items": [ { "id": 1, "warehouseCode": "MSH", "warehouseNameEn": "...", "warehouseNameFa": "...", "productSku": "PRD-001", "productNameEn": "...", "productNameFa": "...", "onHandCartons": 1800, "reservedCartons": 0, "availableCartons": 1800, "inboundCartons": 0, "safetyStockCartons": 600, "transferableCartons": 1200, "reorderPointCartons": 1500, "replenishmentLeadTimeDays": 2.0, "predicted7dDemandCartons": 5000, "projectedShortageCartons": 3200, "riskLevel": "CRITICAL", "nearestExpiryDate": "2027-06-15" } ], "total": 260, "page": 0, "size": 50 }`
- `POST /api/v1/inventory/import-csv` -> `{ "csvContent": "warehouseCode,productSku,onHandCartons,safetyStockCartons\n..." }` -> `{ "importedCount": 2, "provider": "csv" }`

## 6. Sales and Orders (`/api/v1/orders`)
- `GET /api/v1/orders?warehouseCode=&status=&page=0&size=50`
  - Response: `{ "items": [ { "id": 1, "orderNumber": "ORD-2026-0001", "customerCode": "CUST-001", "customerNameEn": "...", "customerNameFa": "...", "warehouseCode": "MSH", "productSku": "PRD-001", "orderedCartons": 120, "fulfilledCartons": 120, "stockoutShortfallCartons": 0, "totalAmountToman": 57600000, "status": "FULFILLED", "promoApplied": false, "orderDate": "2026-12-11" } ], "total": 500, "page": 0, "size": 50 }`
- `POST /api/v1/orders` -> `{ "customerCode": "CUST-001", "warehouseCode": "THR", "productSku": "PRD-001", "orderedCartons": 50 }`

## 7. Fleet (`/api/v1/fleet`) & Shipments (`/api/v1/shipments`)
- `GET /api/v1/fleet?warehouseCode=&status=` -> `Array<FleetVehicleDto>`:
  `{ "id": 1, "vehicleCode": "VEH-001", "plateNumber": "12-A-489-IR11", "vehicleType": "HEAVY_TRUCK", "homeWarehouseCode": "THR-DC", "currentWarehouseCode": "THR-DC", "capacityCartons": 1000, "coldChainCapable": false, "fixedDispatchCostToman": 2500000, "costPerKmToman": 28000, "status": "AVAILABLE", "utilizationPct": 78.5 }`
- `GET /api/v1/shipments?warehouseCode=&anomalyOnly=false` -> `Array<ShipmentDto>`:
  `{ "id": 1, "shipmentCode": "SHP-001", "shipmentType": "INTER_WAREHOUSE_TRANSFER", "sourceWarehouseCode": "SMN", "destinationWarehouseCode": "MSH", "productSku": "PRD-001", "quantityCartons": 800, "vehicleCode": "VEH-008", "distanceKm": 675.0, "plannedTransitHours": 9.5, "actualTransitHours": 10.0, "delayHours": 0.5, "transportCostToman": 3200000, "costPerCartonToman": 4000, "status": "DELIVERED", "anomalyFlagged": false, "dispatchedAt": "2026-12-11T08:00:00Z" }`

## 8. Demand Forecasting (`/api/v1/forecasts`)
- `GET /api/v1/forecasts?warehouseCode=&productSku=`
  - Response: `{ "activeProvider": "lightgbm", "modelVersion": "lgbm-v1.0", "evaluation": { "mae": 11.4, "rmse": 15.8, "wape": 0.098, "baselineMae": 16.2, "baselineRmse": 21.5, "baselineWape": 0.142, "outperformsBaseline": true, "degradationDetected": false, "trainedAt": "..." }, "items": [ { "warehouseCode": "MSH", "productSku": "PRD-001", "horizonDays": 7, "horizonLabel": "7d", "predictedDemandCartons": 5000, "lowerBoundCartons": 4450, "upperBoundCartons": 5580, "stockoutRiskScore": 0.89, "stockoutRiskLevel": "CRITICAL", "projectedShortageCartons": 3200, "modelProvider": "lightgbm", "modelVersion": "lgbm-v1.0" } ] }`
- `POST /api/v1/forecasts/train` -> triggers training & backtesting via `ForecastProvider` and returns updated evaluation report.

## 9. Risk and Alerts (`/api/v1/alerts`)
- `GET /api/v1/alerts?severity=&status=` -> `Array<AlertDto>`:
  `{ "id": 1, "alertCode": "ALT-MSH-001", "alertType": "STOCKOUT_RISK", "severity": "CRITICAL", "warehouseCode": "MSH", "productSku": "PRD-001", "titleEn": "...", "titleFa": "...", "descriptionEn": "...", "descriptionFa": "...", "metricValue": 3200, "thresholdValue": 600, "status": "OPEN", "createdAt": "..." }`
- `POST /api/v1/alerts/{id}/acknowledge` -> returns updated `AlertDto`.

## 10. Optimization & Scenarios (`/api/v1/optimization`, `/api/v1/scenarios`)
- `POST /api/v1/optimization/redistribute`
  - Request: `{ "destinationWarehouseCode": "MSH", "productSku": "PRD-001", "requiredShortageCartons": 3200, "maxDeliveryHours": 24.0, "createRecommendation": false }`
  - Response: `{ "provider": "ortools", "solverStatus": "OPTIMAL", "provenOptimal": true, "solveDurationMs": 18.4, "recommendedScenario": ScenarioDto, "alternativeScenarios": [ScenarioDto], "baselineComparison": { "baselineName": "Single-Source Tehran Baseline", "baselineCostToman": 19200000, "costDifferenceToman": 5000000, "savingsPercent": 26.04 }, "constraintViolations": [] }`
- `POST /api/v1/optimization/mashhad-fixture` -> runs exact Section 22 Mashhad fixture (`2500 Semnan + 700 Tehran = 14,200,000 Toman` vs `19,200,000 Toman`, saving `5,000,000 Toman`).
- `POST /api/v1/optimization/routes` -> runs OR-Tools VRP demonstration (`{ "depotCode": "THR-DC", "vehicleCount": 4 }` -> routes, stops, totalDistanceKm, totalCostToman, solverStatus).
- `GET /api/v1/scenarios` -> `Array<ScenarioDto>` persisted in `optimization_scenarios`.

## 11. AI Assistant (`/api/v1/agent`) & Knowledge Base (`/api/v1/knowledge`)
- `POST /api/v1/agent/query`
  - Request: `{ "question": "تحلیل کمبود انبار مشهد و بهترین سناریوی انتقال موجودی چیست؟", "language": "fa", "warehouseCode": "MSH", "productSku": "PRD-001", "createPendingRecommendation": true }`
  - Response: `{ "traceId": "TRC-...", "operatingProfile": "DEMO", "llmProvider": "mock", "llmModel": "qwen2.5:7b", "deterministicMock": true, "intent": "SHORTAGE_OPTIMIZATION", "answer": "...", "toolCalls": [ { "toolName": "get_inventory", "durationMs": 4, "status": "SUCCESS", "summary": "..." } ], "citations": [ { "docCode": "POL-TRF-001", "titleEn": "...", "titleFa": "...", "version": "1.0", "snippet": "...", "score": 0.91 } ], "factValidationPassed": true, "createdRecommendationCode": "REC-..." }`
- `GET /api/v1/agent/traces` -> `Array<AgentTraceDto>`
- `GET /api/v1/knowledge/documents` -> `Array<KnowledgeDocDto>` (all marked `synthetic: true`)
- `POST /api/v1/knowledge/documents` -> ingest new synthetic SOP document
- `POST /api/v1/knowledge/search` -> `{ "query": "...", "topK": 4 }` -> `{ "embeddingProvider": "...", "vectorStoreProvider": "...", "results": [...] }`
- `POST /api/v1/knowledge/reindex` -> `{ "documentsIndexed": 9, "chunksIndexed": 36 }`

## 12. Recommendations & Human-in-the-Loop Approvals (`/api/v1/recommendations`, `/api/v1/approvals`)
- `GET /api/v1/recommendations?status=` -> `Array<RecommendationDto>`:
  `{ "id": 1, "recommendationCode": "REC-MSH-001", "recommendationType": "INVENTORY_REDISTRIBUTION", "status": "PENDING_APPROVAL", "sourceWarehouseCode": "SMN,THR", "destinationWarehouseCode": "MSH", "productSku": "PRD-001", "totalTransferCartons": 3200, "estimatedCostToman": 14200000, "baselineCostToman": 19200000, "estimatedSavingsToman": 5000000, "scenarioCode": "SCN-...", "allocations": [ { "sourceWarehouseCode": "SMN", "destinationWarehouseCode": "MSH", "productSku": "PRD-001", "quantityCartons": 2500, "vehiclesUsed": 3, "costToman": 10000000, "transitHours": 9.5 }, { "sourceWarehouseCode": "THR", "destinationWarehouseCode": "MSH", "productSku": "PRD-001", "quantityCartons": 700, "vehiclesUsed": 1, "costToman": 4200000, "transitHours": 11.5 } ], "rationaleEn": "...", "rationaleFa": "...", "policyCitations": [...], "createdBy": "ai-agent", "createdByAi": true, "approvedBy": null, "approvedAt": null, "executedAt": null, "rejectionReason": null, "version": 0, "createdAt": "..." }`
- `POST /api/v1/recommendations` -> create `DRAFT` or `PENDING_APPROVAL` recommendation
- `POST /api/v1/recommendations/{id}/submit` -> `DRAFT -> PENDING_APPROVAL`
- `POST /api/v1/recommendations/{id}/cancel` -> `CANCELLED`
- `GET /api/v1/approvals` -> `{ "pending": Array<RecommendationDto>, "history": Array<ApprovalRecordDto> }`
- `POST /api/v1/approvals/{recommendationId}/approve` (Header `Idempotency-Key` optional; Body `{ "expectedVersion": 0, "comment": "Approved per emergency Mashhad replenishment SOP" }`)
  - Enforces `LOGISTICS_MANAGER` or `ADMIN`, blocks self-approval if `createdBy == actor` when `createdByAi`, rechecks source transferable stock + reservations, transitions `PENDING_APPROVAL -> APPROVED -> EXECUTING -> EXECUTED`, updates `inventory_items`, creates `shipments` + `inventory_movements`, re-evaluates Mashhad alert, records `approval_records` + `audit_logs`!
- `POST /api/v1/approvals/{recommendationId}/reject` -> Body `{ "expectedVersion": 0, "reason": "..." }` -> `REJECTED`

## 13. Audit Logs (`/api/v1/audit`), Simulation (`/api/v1/simulation`), Providers (`/api/v1/providers`)
- `GET /api/v1/audit?category=&page=0&size=50` -> `{ "items": [ { "id": 1, "correlationId": "...", "actorUsername": "...", "actorRole": "...", "eventCategory": "APPROVAL", "action": "RECOMMENDATION_APPROVED_AND_EXECUTED", "entityType": "RECOMMENDATION", "entityId": "REC-MSH-001", "detailsJson": "...", "createdAt": "..." } ], "total": ... }`
- `GET /api/v1/simulation/status` -> `{ "demoProfile": "default", "randomSeed": 42, "simulatedTime": "...", "running": false, "speedMultiplier": 1.0, "activeCrisis": "MASHHAD_SHORTAGE", "tickCount": 12 }`
- `POST /api/v1/simulation/control` -> `{ "action": "START | PAUSE | ADVANCE_HOURS | TRIGGER_MASHHAD_CRISIS | REPLAY_INCIDENT | RESET | RESEED", "hours": 24, "seed": 42 }`
- `GET /api/v1/providers` -> `{ "operatingProfile": "DEMO", "allowExternalNetwork": false, "outboundAllowlist": [...], "providers": [ { "port": "LlmProvider", "activeProviderId": "mock", "healthy": true, "deterministicMock": true, "externalNetworkRequired": false, "availableOptions": ["mock", "ollama", "openai-compatible"], "metadata": { "model": "qwen2.5:7b" } } ] }`
- `POST /api/v1/providers/switch` -> `{ "operatingProfile": "LOCAL-AI", "llmProvider": "ollama", "llmModel": "qwen2.5:7b", "forecastProvider": "lightgbm", "optimizationProvider": "ortools" }`
