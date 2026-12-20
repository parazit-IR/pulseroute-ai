export type UserRole =
  | 'ADMIN'
  | 'LOGISTICS_MANAGER'
  | 'WAREHOUSE_OPERATOR'
  | 'ANALYST'
  | 'AUDITOR';

export type OperatingProfile = 'DEMO' | 'LOCAL-AI' | 'TEST';

export type RiskLevel = 'CRITICAL' | 'HIGH' | 'MEDIUM' | 'WARNING' | 'LOW';

export type PolicyStatus = 'DRAFT' | 'APPROVED' | 'ACTIVE' | 'INACTIVE';

export type PolicyPriority = 'MANDATORY' | 'ADVISORY';

export type FeasibilityStatus = 'FEASIBLE' | 'PARTIAL_FULFILLMENT' | 'INFEASIBLE';

export interface PolicyVersionDto {
  version: number;
  policyVersion?: number;
  status?: PolicyStatus | string;
  changedBy?: string;
  createdBy?: string;
  approvedBy?: string | null;
  activatedBy?: string | null;
  changeReason?: string | null;
  comment?: string | null;
  rawRuleText?: string;
  sourceTextFa?: string;
  sourceTextEn?: string;
  createdAt?: string;
  updatedAt?: string;
}

export interface OrganizationalPolicyDto {
  id?: number;
  policyCode: string;
  policyType: string;
  scope: string;
  priority: PolicyPriority | string;
  status: PolicyStatus | string;
  policyVersion: number;
  warehouseCodes: string[];
  productSkus?: string[];
  sourceDocumentCode?: string;
  sourceDocumentVersion?: string;
  titleEn?: string;
  titleFa?: string;
  ruleTextFa?: string;
  ruleTextEn?: string;
  rawText?: string;
  descriptionFa?: string;
  descriptionEn?: string;
  effectiveFrom?: string | null;
  effectiveUntil?: string | null;
  createdBy?: string | null;
  approvedBy?: string | null;
  approvedAt?: string | null;
  activatedBy?: string | null;
  activatedAt?: string | null;
  deactivatedBy?: string | null;
  deactivatedAt?: string | null;
  deactivationReason?: string | null;
  confidence?: number;
  versions?: PolicyVersionDto[];
  createdAt?: string;
  updatedAt?: string;
}

export interface AppliedPolicyRefDto {
  policyCode: string;
  policyVersion: number;
  policyType?: string;
  priority?: PolicyPriority | string;
  scope?: string;
  sourceDocumentCode?: string;
  warehouseCodes?: string[];
  effect?: string;
  descriptionFa?: string;
  descriptionEn?: string;
}

export interface BlockedWarehouseDetailDto {
  warehouseCode: string;
  warehouseNameEn?: string;
  warehouseNameFa?: string;
  policyCode: string;
  policyVersion?: number;
  sourceDocumentCode?: string;
  reasonEn?: string;
  reasonFa?: string;
}

export type RecommendationStatus =
  | 'DRAFT'
  | 'PENDING_APPROVAL'
  | 'APPROVED'
  | 'REJECTED'
  | 'EXECUTING'
  | 'EXECUTED'
  | 'FAILED'
  | 'CANCELLED';

export interface ApiErrorPayload {
  code: string;
  message: string;
  correlationId?: string;
  timestamp?: string;
  details?: string[];
}

export interface LoginRequest {
  username: string;
  password: string;
}

export interface LoginResponse {
  token: string;
  username: string;
  fullNameEn: string;
  fullNameFa: string;
  role: UserRole;
  expiresInSeconds: number;
}

export interface UserProfile {
  username: string;
  fullNameEn: string;
  fullNameFa: string;
  role: UserRole;
}

export interface PaginatedResponse<T> {
  items: T[];
  total: number;
  page: number;
  size: number;
}

export interface DashboardKpisDto {
  inventoryFillRatePct: number;
  totalTransportationCostToman: number;
  activeCriticalAlerts: number;
  highStockoutRiskItems: number;
  forecastAccuracyPct: number;
  forecastWapePct: number;
  pendingApprovals: number;
  fleetUtilizationPct: number;
  warehouseUtilizationPct: number;
}

export interface InventoryVsDemandPoint {
  label: string;
  labelFa: string;
  availableCartons: number;
  predictedDemandCartons: number;
  safetyStockCartons: number;
}

export interface TransportCostTrendPoint {
  date: string;
  costToman: number;
  shipmentsCount: number;
  anomalyCount: number;
}

export interface WarehouseRiskRankItem {
  warehouseCode: string;
  nameEn: string;
  nameFa: string;
  cityEn: string;
  cityFa: string;
  utilizationPct: number;
  stockoutRiskScore: number;
  riskLevel: RiskLevel | string;
  openAlerts: number;
}

export interface IncidentTimelineItem {
  id: string | number;
  timestamp: string;
  severity: string;
  warehouseCode: string;
  titleEn: string;
  titleFa: string;
}

export interface DashboardSummaryDto {
  operatingProfile: OperatingProfile | string;
  llmProvider: string;
  llmModel: string;
  deterministicMockLlm: boolean;
  simulatedTime: string;
  simulationRunning: boolean;
  activeCrisis: string | null;
  kpis: DashboardKpisDto;
  inventoryVsDemandSeries: InventoryVsDemandPoint[];
  transportCostTrends: TransportCostTrendPoint[];
  warehouseRiskRanking: WarehouseRiskRankItem[];
  criticalIncidentTimeline: IncidentTimelineItem[];
}

export interface WarehouseDto {
  id: number;
  code: string;
  nameEn: string;
  nameFa: string;
  cityEn: string;
  cityFa: string;
  warehouseType: string;
  latitude: number;
  longitude: number;
  capacityCartons: number;
  currentStockCartons: number;
  utilizationPct: number;
  riskLevel: RiskLevel | string;
  openAlerts: number;
  operatingCostPerCartonToman: number;
}

export interface WarehouseDetailDto extends WarehouseDto {
  topInventoryItems?: InventoryItemDto[];
  recentShipments?: ShipmentDto[];
  inboundShipments?: ShipmentDto[];
  outboundShipments?: ShipmentDto[];
}

export interface GeoJsonFeature {
  type: 'Feature';
  properties: Record<string, unknown>;
  geometry: {
    type: string;
    coordinates: unknown;
  };
}

export interface GeoJsonFeatureCollection {
  type: 'FeatureCollection';
  name?: string;
  features: GeoJsonFeature[];
}

export interface ProductDto {
  id: number;
  sku: string;
  nameEn: string;
  nameFa: string;
  categoryCode: string;
  categoryNameEn: string;
  categoryNameFa: string;
  unitPriceToman: number;
  unitCostToman: number;
  unitsPerCarton: number;
  weightKgPerCarton: number;
  promoActive: boolean;
  promoDiscountPct: number;
  perishable: boolean;
  coldChainRequired: boolean;
}

export interface InventoryItemDto {
  id: number;
  warehouseCode: string;
  warehouseNameEn?: string;
  warehouseNameFa?: string;
  productSku: string;
  productNameEn?: string;
  productNameFa?: string;
  onHandCartons: number;
  reservedCartons: number;
  availableCartons: number;
  inboundCartons: number;
  safetyStockCartons: number;
  transferableCartons: number;
  reorderPointCartons?: number;
  replenishmentLeadTimeDays?: number;
  predicted7dDemandCartons: number;
  projectedShortageCartons: number;
  riskLevel: RiskLevel | string;
  nearestExpiryDate?: string;
}

export interface CsvImportRequest {
  csvContent: string;
}

export interface CsvImportResponse {
  importedCount: number;
  provider: string;
  message?: string;
}

export interface OrderDto {
  id: number;
  orderNumber: string;
  customerCode: string;
  customerNameEn: string;
  customerNameFa: string;
  warehouseCode: string;
  productSku: string;
  orderedCartons: number;
  fulfilledCartons: number;
  stockoutShortfallCartons: number;
  totalAmountToman: number;
  status: string;
  promoApplied: boolean;
  orderDate: string;
}

export interface CreateOrderRequest {
  customerCode: string;
  warehouseCode: string;
  productSku: string;
  orderedCartons: number;
}

export interface FleetVehicleDto {
  id: number;
  vehicleCode: string;
  plateNumber: string;
  vehicleType: string;
  homeWarehouseCode: string;
  currentWarehouseCode: string;
  capacityCartons: number;
  coldChainCapable: boolean;
  fixedDispatchCostToman: number;
  costPerKmToman: number;
  status: string;
  utilizationPct: number;
}

export interface ShipmentDto {
  id: number;
  shipmentCode: string;
  shipmentType: string;
  sourceWarehouseCode: string;
  destinationWarehouseCode: string;
  productSku: string;
  quantityCartons: number;
  vehicleCode?: string;
  distanceKm: number;
  plannedTransitHours: number;
  actualTransitHours?: number;
  delayHours: number;
  transportCostToman: number;
  costPerCartonToman: number;
  status: string;
  anomalyFlagged: boolean;
  dispatchedAt: string;
}

export interface ForecastEvaluationDto {
  mae: number;
  rmse: number;
  wape: number;
  baselineMae: number;
  baselineRmse: number;
  baselineWape: number;
  outperformsBaseline: boolean;
  degradationDetected: boolean;
  trainedAt: string;
}

export interface ForecastItemDto {
  warehouseCode: string;
  productSku: string;
  horizonDays: number;
  horizonLabel: string;
  predictedDemandCartons: number;
  lowerBoundCartons: number;
  upperBoundCartons: number;
  stockoutRiskScore: number;
  stockoutRiskLevel: RiskLevel | string;
  projectedShortageCartons: number;
  modelProvider: string;
  modelVersion: string;
}

export interface ForecastResponseDto {
  activeProvider: string;
  modelVersion: string;
  evaluation: ForecastEvaluationDto;
  items: ForecastItemDto[];
}

export interface AlertDto {
  id: number;
  alertCode: string;
  alertType: string;
  severity: string;
  warehouseCode: string;
  productSku?: string;
  titleEn: string;
  titleFa: string;
  descriptionEn: string;
  descriptionFa: string;
  metricValue: number;
  thresholdValue: number;
  status: string;
  createdAt: string;
  acknowledgedBy?: string;
  acknowledgedAt?: string;
}

export interface AllocationDto {
  sourceWarehouseCode: string;
  destinationWarehouseCode: string;
  productSku: string;
  quantityCartons: number;
  vehiclesUsed: number;
  costToman: number;
  transitHours: number;
  distanceKm?: number;
}

export interface ScenarioDto {
  id?: number;
  scenarioCode: string;
  scenarioName?: string;
  nameEn?: string;
  nameFa?: string;
  objectiveType?: string;
  destinationWarehouseCode?: string;
  productSku?: string;
  solverStatus: string;
  provenOptimal?: boolean;
  totalTransferredCartons?: number;
  totalTransferCartons?: number;
  unmetShortageCartons?: number;
  totalCostToman: number;
  baselineCostToman?: number;
  savingsToman?: number;
  estimatedSavingsToman?: number;
  maxTransitHours?: number;
  averageTransitHours?: number;
  serviceLevelPct?: number;
  allocations: AllocationDto[];
  feasibilityStatus?: FeasibilityStatus;
  blockedWarehouses?: string[];
  blockedWarehousesDetails?: BlockedWarehouseDetailDto[];
  permittedAlternativeWarehouses?: string[];
  appliedPolicies?: AppliedPolicyRefDto[];
  fulfilledCartons?: number;
  unfulfilledShortageCartons?: number;
  explanationEn?: string;
  explanationFa?: string;
  createdAt?: string;
}

export interface RedistributeRequest {
  destinationWarehouseCode: string;
  productSku: string;
  requiredShortageCartons: number;
  maxDeliveryHours: number;
  createRecommendation: boolean;
}

export interface RedistributeResponse {
  provider: string;
  solverStatus: string;
  provenOptimal: boolean;
  solveDurationMs: number;
  recommendedScenario?: ScenarioDto | null;
  alternativeScenarios: ScenarioDto[];
  baselineComparison?: {
    baselineName: string;
    baselineCostToman: number;
    costDifferenceToman: number;
    savingsPercent: number;
  } | null;
  constraintViolations: string[];
  createdRecommendationCode?: string;
  feasibilityStatus?: FeasibilityStatus;
  blockedWarehouses?: string[];
  blockedWarehousesDetails?: BlockedWarehouseDetailDto[];
  permittedAlternativeWarehouses?: string[];
  appliedPolicies?: AppliedPolicyRefDto[];
  fulfilledCartons?: number;
  unfulfilledShortageCartons?: number;
  explanationEn?: string;
  explanationFa?: string;
}

export interface VrpRouteStopDto {
  warehouseCode?: string;
  stopCode?: string;
  nameEn?: string;
  nameFa?: string;
  demandCartons?: number;
  deliveredCartons?: number;
  distanceFromPrevKm?: number;
  arrivalHours?: number;
}

export interface VrpRouteDto {
  vehicleCode: string;
  stops: Array<string | VrpRouteStopDto>;
  routeSequence?: string[];
  distanceKm: number;
  transitHours?: number;
  loadCartons?: number;
  costToman: number;
}

export interface VrpRequest {
  depotCode: string;
  vehicleCount: number;
}

export interface VrpResponseDto {
  provider?: string;
  solverStatus: string;
  provenOptimal?: boolean;
  depotCode?: string;
  totalDistanceKm: number;
  totalCostToman: number;
  vehiclesUsed?: number;
  routes: VrpRouteDto[];
}

export interface AgentQueryRequest {
  question: string;
  language: 'fa' | 'en';
  warehouseCode?: string;
  productSku?: string;
  createPendingRecommendation?: boolean;
}

export interface AgentToolCallDto {
  toolName: string;
  durationMs: number;
  status: string;
  summary: string;
}

export interface PolicyCitationDto {
  docCode: string;
  titleEn: string;
  titleFa: string;
  version: string;
  snippet: string;
  score: number;
}

export interface AgentQueryResponse {
  traceId: string;
  operatingProfile: string;
  llmProvider: string;
  llmModel: string;
  deterministicMock: boolean;
  intent: string;
  answer: string;
  toolCalls: AgentToolCallDto[];
  citations: PolicyCitationDto[];
  factValidationPassed: boolean;
  createdRecommendationCode?: string | null;
  feasibilityStatus?: FeasibilityStatus | string;
  blockedWarehouses?: string[];
  appliedPolicies?: AppliedPolicyRefDto[];
  unfulfilledShortageCartons?: number;
}

export interface AgentTraceDto {
  id?: number;
  traceId: string;
  actorUsername?: string;
  question: string;
  intent: string;
  operatingProfile: string;
  llmProvider: string;
  llmModel?: string;
  deterministicMock: boolean;
  answer?: string;
  responseSummary?: string;
  toolCalls?: AgentToolCallDto[];
  citations?: PolicyCitationDto[];
  factValidationPassed: boolean;
  latencyMs?: number;
  durationMs?: number;
  createdRecommendationCode?: string | null;
  createdAt: string;
}

export interface KnowledgeDocDto {
  id?: number;
  docCode: string;
  titleEn: string;
  titleFa: string;
  category?: string;
  language?: string;
  version: string;
  docVersion?: string;
  synthetic: boolean;
  allowedRoles?: string[] | string;
  chunkCount?: number;
  rawContent?: string;
  content?: string;
  contentFa?: string;
  contentEn?: string;
  indexedAt?: string;
  updatedAt?: string;
  createdAt?: string;
  extractedPolicies?: OrganizationalPolicyDto[];
}

export interface IngestKnowledgeDocRequest {
  docCode: string;
  titleEn: string;
  titleFa: string;
  category: string;
  version: string;
  content: string;
  allowedRoles: string[];
  synthetic: boolean;
}

export interface KnowledgeSearchRequest {
  query: string;
  topK: number;
}

export interface KnowledgeSearchResultItem {
  docCode: string;
  titleEn: string;
  titleFa: string;
  version: string;
  snippet?: string;
  content?: string;
  score: number;
}

export interface KnowledgeSearchResponse {
  embeddingProvider: string;
  vectorStoreProvider: string;
  results: KnowledgeSearchResultItem[];
}

export interface KnowledgeReindexResponse {
  documentsIndexed: number;
  chunksIndexed: number;
  embeddingProvider?: string;
  vectorStoreProvider?: string;
}

export interface RecommendationDto {
  id: number;
  recommendationCode: string;
  recommendationType: string;
  status: RecommendationStatus;
  sourceWarehouseCode: string;
  destinationWarehouseCode: string;
  productSku: string;
  totalTransferCartons: number;
  estimatedCostToman: number;
  baselineCostToman: number;
  estimatedSavingsToman: number;
  scenarioCode?: string;
  allocations: AllocationDto[];
  rationaleEn: string;
  rationaleFa: string;
  policyCitations?: Array<string | PolicyCitationDto>;
  createdBy: string;
  createdByAi: boolean;
  approvedBy?: string | null;
  approvedAt?: string | null;
  executedAt?: string | null;
  rejectionReason?: string | null;
  version: number;
  createdAt: string;
  policyEpochAtCreation?: number;
  appliedPoliciesJson?: string;
  policyInvalidated?: boolean;
  policyInvalidationReason?: string;
  unfulfilledShortageCartons?: number;
  feasibilityStatus?: FeasibilityStatus | string;
}

export interface CreateRecommendationRequest {
  recommendationType?: string;
  status?: 'DRAFT' | 'PENDING_APPROVAL';
  submitImmediately?: boolean;
  sourceWarehouseCode: string;
  destinationWarehouseCode: string;
  productSku: string;
  totalTransferCartons: number;
  estimatedCostToman: number;
  baselineCostToman: number;
  estimatedSavingsToman: number;
  scenarioCode?: string;
  allocations: AllocationDto[];
  rationaleEn: string;
  rationaleFa: string;
}

export interface ApprovalRecordDto {
  id: number;
  recommendationId?: number;
  recommendationCode: string;
  decision?: string;
  action?: string;
  actorUsername?: string;
  reviewerUsername?: string;
  actorRole?: string;
  reviewerRole?: string;
  comment?: string;
  reason?: string;
  createdAt: string;
}

export interface ApprovalsQueueResponse {
  pending: RecommendationDto[];
  history: ApprovalRecordDto[];
}

export interface ApproveRecommendationRequest {
  expectedVersion: number;
  comment: string;
}

export interface RejectRecommendationRequest {
  expectedVersion: number;
  reason: string;
}

export interface AuditLogDto {
  id: number;
  correlationId: string;
  actorUsername: string;
  actorRole: string;
  eventCategory: string;
  action: string;
  entityType: string;
  entityId: string;
  detailsJson: string;
  createdAt: string;
}

export interface SimulationStatusDto {
  demoProfile: string;
  randomSeed: number;
  simulatedTime: string;
  running: boolean;
  speedMultiplier: number;
  activeCrisis: string | null;
  tickCount: number;
  operatingProfile?: string;
}

export type SimulationAction =
  | 'START'
  | 'PAUSE'
  | 'ADVANCE_HOURS'
  | 'TRIGGER_MASHHAD_CRISIS'
  | 'REPLAY_INCIDENT'
  | 'RESET'
  | 'RESEED';

export interface SimulationControlRequest {
  action: SimulationAction;
  hours?: number;
  seed?: number;
}

export interface ProviderStatusItem {
  port: string;
  activeProviderId: string;
  healthy: boolean;
  deterministicMock: boolean;
  externalNetworkRequired: boolean;
  availableOptions: string[];
  metadata?: Record<string, unknown>;
}

export interface ProvidersReportDto {
  operatingProfile: string;
  allowExternalNetwork: boolean;
  outboundAllowlist: string[];
  providers: ProviderStatusItem[];
}

export interface ProviderSwitchRequest {
  operatingProfile: string;
  llmProvider: string;
  llmModel: string;
  forecastProvider: string;
  optimizationProvider: string;
}
