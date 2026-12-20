import type {
  AgentQueryRequest,
  AgentQueryResponse,
  AgentTraceDto,
  AlertDto,
  ApprovalsQueueResponse,
  ApproveRecommendationRequest,
  AuditLogDto,
  CreateOrderRequest,
  CreateRecommendationRequest,
  CsvImportRequest,
  CsvImportResponse,
  DashboardSummaryDto,
  FleetVehicleDto,
  ForecastEvaluationDto,
  ForecastResponseDto,
  GeoJsonFeatureCollection,
  IngestKnowledgeDocRequest,
  InventoryItemDto,
  KnowledgeDocDto,
  KnowledgeReindexResponse,
  KnowledgeSearchRequest,
  KnowledgeSearchResponse,
  LoginRequest,
  LoginResponse,
  OrderDto,
  OrganizationalPolicyDto,
  PaginatedResponse,
  ProductDto,
  ProvidersReportDto,
  ProviderSwitchRequest,
  RecommendationDto,
  RedistributeRequest,
  RedistributeResponse,
  RejectRecommendationRequest,
  ScenarioDto,
  ShipmentDto,
  SimulationControlRequest,
  SimulationStatusDto,
  UserProfile,
  VrpRequest,
  VrpResponseDto,
  WarehouseDetailDto,
  WarehouseDto,
} from '../types/api';

export const AUTH_TOKEN_KEY = 'pulseroute_token';
export const AUTH_USER_KEY = 'pulseroute_user';

export class ApiClientError extends Error {
  public readonly status: number;
  public readonly code: string;
  public readonly correlationId?: string;
  public readonly details?: string[];
  public readonly rawPayload?: Record<string, unknown>;

  constructor(
    status: number,
    code: string,
    message: string,
    correlationId?: string,
    details?: string[],
    rawPayload?: Record<string, unknown>,
  ) {
    super(message);
    this.name = 'ApiClientError';
    this.status = status;
    this.code = code;
    this.correlationId = correlationId;
    this.details = details;
    this.rawPayload = rawPayload;
  }
}

export function generateCorrelationId(): string {
  if (typeof crypto !== 'undefined' && typeof crypto.randomUUID === 'function') {
    return crypto.randomUUID();
  }
  return `cid-${Date.now()}-${Math.random().toString(36).slice(2, 10)}`;
}

interface RequestOptions {
  method?: 'GET' | 'POST' | 'PUT' | 'DELETE';
  body?: unknown;
  headers?: Record<string, string>;
  skipAuth?: boolean;
}

async function apiRequest<T>(path: string, options: RequestOptions = {}): Promise<T> {
  const { method = 'GET', body, headers = {}, skipAuth = false } = options;
  const correlationId = generateCorrelationId();

  const reqHeaders: Record<string, string> = {
    Accept: 'application/json',
    'X-Correlation-ID': correlationId,
    ...headers,
  };

  if (body !== undefined) {
    reqHeaders['Content-Type'] = 'application/json';
  }

  if (!skipAuth && typeof window !== 'undefined') {
    const token = window.localStorage.getItem(AUTH_TOKEN_KEY);
    if (token) {
      reqHeaders.Authorization = `Bearer ${token}`;
    }
  }

  const response = await fetch(path, {
    method,
    headers: reqHeaders,
    body: body !== undefined ? JSON.stringify(body) : undefined,
  });

  if (!response.ok) {
    if (response.status === 401 && !skipAuth && typeof window !== 'undefined') {
      window.dispatchEvent(new CustomEvent('pulseroute:unauthorized'));
    }

    let code = `HTTP_${response.status}`;
    let message = `Request failed (${response.status})`;
    let respCorrelationId = response.headers.get('X-Correlation-ID') || correlationId;
    let details: string[] | undefined;
    let rawPayload: Record<string, unknown> | undefined;

    try {
      const errBody = await response.json();
      if (errBody && typeof errBody === 'object') {
        rawPayload = errBody as Record<string, unknown>;
        code = errBody.code || errBody.error || code;
        message = errBody.message || errBody.detail || message;
        respCorrelationId = errBody.correlationId || respCorrelationId;
        details = Array.isArray(errBody.details) ? errBody.details : undefined;
      }
    } catch {
      // Ignore JSON parse errors on non-JSON error responses
    }

    throw new ApiClientError(
      response.status,
      code,
      message,
      respCorrelationId,
      details,
      rawPayload,
    );
  }

  if (response.status === 204) {
    return undefined as unknown as T;
  }

  return (await response.json()) as T;
}

function normalizeList<T>(payload: unknown): T[] {
  if (Array.isArray(payload)) {
    return payload as T[];
  }
  if (payload && typeof payload === 'object') {
    const record = payload as Record<string, unknown>;
    if (Array.isArray(record.items)) return record.items as T[];
    if (Array.isArray(record.content)) return record.content as T[];
    if (Array.isArray(record.data)) return record.data as T[];
  }
  return [];
}

function normalizePaginated<T>(
  payload: unknown,
  fallbackPage = 0,
  fallbackSize = 50,
): PaginatedResponse<T> {
  if (Array.isArray(payload)) {
    return {
      items: payload as T[],
      total: payload.length,
      page: fallbackPage,
      size: fallbackSize,
    };
  }
  if (payload && typeof payload === 'object') {
    const record = payload as Record<string, unknown>;
    const items = Array.isArray(record.items)
      ? (record.items as T[])
      : Array.isArray(record.content)
        ? (record.content as T[])
        : [];
    const total =
      typeof record.total === 'number'
        ? record.total
        : typeof record.totalElements === 'number'
          ? record.totalElements
          : items.length;
    const page = typeof record.page === 'number' ? record.page : fallbackPage;
    const size = typeof record.size === 'number' ? record.size : fallbackSize;
    return { items, total, page, size };
  }
  return { items: [], total: 0, page: fallbackPage, size: fallbackSize };
}

function buildQuery(params: Record<string, string | number | boolean | undefined | null>): string {
  const search = new URLSearchParams();
  for (const [key, val] of Object.entries(params)) {
    if (val !== undefined && val !== null && val !== '') {
      search.set(key, String(val));
    }
  }
  const str = search.toString();
  return str ? `?${str}` : '';
}

export const api = {
  // 1. Auth
  login: (req: LoginRequest) =>
    apiRequest<LoginResponse>('/api/v1/auth/login', {
      method: 'POST',
      body: req,
      skipAuth: true,
    }),

  me: () => apiRequest<UserProfile>('/api/v1/auth/me'),

  // 2. Executive Dashboard
  getDashboardSummary: () => apiRequest<DashboardSummaryDto>('/api/v1/dashboard/summary'),

  // 3. Warehouses & Offline GeoJSON Map
  getWarehouses: async () => {
    const res = await apiRequest<unknown>('/api/v1/warehouses');
    return normalizeList<WarehouseDto>(res);
  },

  getWarehouseDetail: (codeOrId: string | number) =>
    apiRequest<WarehouseDetailDto>(`/api/v1/warehouses/${encodeURIComponent(String(codeOrId))}`),

  getWarehousesMapGeoJson: () =>
    apiRequest<GeoJsonFeatureCollection>('/api/v1/warehouses/map-geojson'),

  // 4. Products
  getProducts: async (params: {
    page?: number;
    size?: number;
    category?: string;
    search?: string;
  }) => {
    const res = await apiRequest<unknown>(`/api/v1/products${buildQuery(params)}`);
    return normalizePaginated<ProductDto>(res, params.page ?? 0, params.size ?? 50);
  },

  // 5. Inventory
  getInventory: async (params: {
    warehouseCode?: string;
    productSku?: string;
    riskOnly?: boolean;
    page?: number;
    size?: number;
  }) => {
    const res = await apiRequest<unknown>(`/api/v1/inventory${buildQuery(params)}`);
    return normalizePaginated<InventoryItemDto>(res, params.page ?? 0, params.size ?? 50);
  },

  importInventoryCsv: (req: CsvImportRequest) =>
    apiRequest<CsvImportResponse>('/api/v1/inventory/import-csv', {
      method: 'POST',
      body: req,
    }),

  // 6. Sales & Orders
  getOrders: async (params: {
    warehouseCode?: string;
    status?: string;
    page?: number;
    size?: number;
  }) => {
    const res = await apiRequest<unknown>(`/api/v1/orders${buildQuery(params)}`);
    return normalizePaginated<OrderDto>(res, params.page ?? 0, params.size ?? 50);
  },

  createOrder: (req: CreateOrderRequest) =>
    apiRequest<OrderDto>('/api/v1/orders', {
      method: 'POST',
      body: req,
    }),

  // 7. Fleet & Shipments
  getFleet: async (params: { warehouseCode?: string; status?: string }) => {
    const res = await apiRequest<unknown>(`/api/v1/fleet${buildQuery(params)}`);
    return normalizeList<FleetVehicleDto>(res);
  },

  getShipments: async (params: { warehouseCode?: string; anomalyOnly?: boolean }) => {
    const res = await apiRequest<unknown>(`/api/v1/shipments${buildQuery(params)}`);
    return normalizeList<ShipmentDto>(res);
  },

  // 8. Demand Forecasting
  getForecasts: (params: { warehouseCode?: string; productSku?: string }) =>
    apiRequest<ForecastResponseDto>(`/api/v1/forecasts${buildQuery(params)}`),

  trainForecasts: (body?: { warehouseCode?: string; productSku?: string }) =>
    apiRequest<ForecastResponseDto | ForecastEvaluationDto>('/api/v1/forecasts/train', {
      method: 'POST',
      body: body ?? {},
    }),

  // 9. Risk & Alerts
  getAlerts: async (params: { severity?: string; status?: string }) => {
    const res = await apiRequest<unknown>(`/api/v1/alerts${buildQuery(params)}`);
    return normalizeList<AlertDto>(res);
  },

  acknowledgeAlert: (id: number | string) =>
    apiRequest<AlertDto>(`/api/v1/alerts/${encodeURIComponent(String(id))}/acknowledge`, {
      method: 'POST',
    }),

  // 10. Optimization & Scenarios
  optimizeRedistribute: (req: RedistributeRequest) =>
    apiRequest<RedistributeResponse>('/api/v1/optimization/redistribute', {
      method: 'POST',
      body: req,
    }),

  runMashhadFixture: () =>
    apiRequest<RedistributeResponse>('/api/v1/optimization/mashhad-fixture', {
      method: 'POST',
      body: {},
    }),

  optimizeRoutes: (req: VrpRequest) =>
    apiRequest<VrpResponseDto>('/api/v1/optimization/routes', {
      method: 'POST',
      body: req,
    }),

  getScenarios: async () => {
    const res = await apiRequest<unknown>('/api/v1/scenarios');
    return normalizeList<ScenarioDto>(res);
  },

  // 11. AI Assistant & Knowledge Base
  queryAgent: (req: AgentQueryRequest) =>
    apiRequest<AgentQueryResponse>('/api/v1/agent/query', {
      method: 'POST',
      body: req,
    }),

  getAgentTraces: async () => {
    const res = await apiRequest<unknown>('/api/v1/agent/traces');
    return normalizeList<AgentTraceDto>(res);
  },

  getKnowledgeDocuments: async () => {
    const res = await apiRequest<unknown>('/api/v1/knowledge/documents');
    return normalizeList<KnowledgeDocDto>(res);
  },

  ingestKnowledgeDocument: (req: IngestKnowledgeDocRequest) =>
    apiRequest<KnowledgeDocDto>('/api/v1/knowledge/documents', {
      method: 'POST',
      body: req,
    }),

  searchKnowledge: (req: KnowledgeSearchRequest) =>
    apiRequest<KnowledgeSearchResponse>('/api/v1/knowledge/search', {
      method: 'POST',
      body: req,
    }),

  reindexKnowledge: () =>
    apiRequest<KnowledgeReindexResponse>('/api/v1/knowledge/reindex', {
      method: 'POST',
      body: {},
    }),

  // 11b. Organizational Policy Engine
  getPolicies: async (params?: {
    status?: string;
    policyType?: string;
    warehouseCode?: string;
    sourceDocumentCode?: string;
  }) => {
    const res = await apiRequest<unknown>(`/api/v1/policies${buildQuery(params ?? {})}`);
    return normalizeList<OrganizationalPolicyDto>(res);
  },

  getActivePolicies: async () => {
    const res = await apiRequest<unknown>('/api/v1/policies/active');
    return normalizeList<OrganizationalPolicyDto>(res);
  },

  getPolicy: (policyCode: string) =>
    apiRequest<OrganizationalPolicyDto>(`/api/v1/policies/${encodeURIComponent(policyCode)}`),

  extractPolicies: async (docCode: string) => {
    const res = await apiRequest<unknown>('/api/v1/policies/extract', {
      method: 'POST',
      body: { docCode },
    });
    if (Array.isArray(res)) {
      return res as OrganizationalPolicyDto[];
    }
    if (res && typeof res === 'object') {
      const rec = res as Record<string, unknown>;
      if (Array.isArray(rec.extractedPolicies)) {
        return rec.extractedPolicies as OrganizationalPolicyDto[];
      }
      if (Array.isArray(rec.policies)) {
        return rec.policies as OrganizationalPolicyDto[];
      }
      if (Array.isArray(rec.items)) {
        return rec.items as OrganizationalPolicyDto[];
      }
      if (typeof rec.policyCode === 'string') {
        return [res as OrganizationalPolicyDto];
      }
    }
    return [];
  },

  approvePolicy: (policyCode: string, comment?: string) =>
    apiRequest<OrganizationalPolicyDto>(
      `/api/v1/policies/${encodeURIComponent(policyCode)}/approve`,
      {
        method: 'POST',
        body: { comment: comment ?? '' },
      },
    ),

  activatePolicy: (policyCode: string, comment?: string) =>
    apiRequest<OrganizationalPolicyDto>(
      `/api/v1/policies/${encodeURIComponent(policyCode)}/activate`,
      {
        method: 'POST',
        body: { comment: comment ?? '' },
      },
    ),

  deactivatePolicy: (policyCode: string, reason?: string) =>
    apiRequest<OrganizationalPolicyDto>(
      `/api/v1/policies/${encodeURIComponent(policyCode)}/deactivate`,
      {
        method: 'POST',
        body: { reason: reason ?? '' },
      },
    ),

  // 12. Recommendations & Approvals
  getRecommendations: async (params?: { status?: string }) => {
    const res = await apiRequest<unknown>(`/api/v1/recommendations${buildQuery(params ?? {})}`);
    return normalizeList<RecommendationDto>(res);
  },

  createRecommendation: (req: CreateRecommendationRequest) =>
    apiRequest<RecommendationDto>('/api/v1/recommendations', {
      method: 'POST',
      body: req,
    }),

  submitRecommendation: (id: number | string) =>
    apiRequest<RecommendationDto>(
      `/api/v1/recommendations/${encodeURIComponent(String(id))}/submit`,
      { method: 'POST', body: {} },
    ),

  cancelRecommendation: (id: number | string) =>
    apiRequest<RecommendationDto>(
      `/api/v1/recommendations/${encodeURIComponent(String(id))}/cancel`,
      { method: 'POST', body: {} },
    ),

  reserveRecommendation: (id: number | string) =>
    apiRequest<RecommendationDto>(
      `/api/v1/recommendations/${encodeURIComponent(String(id))}/reserve`,
      { method: 'POST', body: {} },
    ),

  getApprovals: () => apiRequest<ApprovalsQueueResponse>('/api/v1/approvals'),

  approveRecommendation: (
    recommendationId: number | string,
    req: ApproveRecommendationRequest,
    idempotencyKey?: string,
  ) =>
    apiRequest<RecommendationDto>(
      `/api/v1/approvals/${encodeURIComponent(String(recommendationId))}/approve`,
      {
        method: 'POST',
        body: req,
        headers: {
          'Idempotency-Key': idempotencyKey || generateCorrelationId(),
        },
      },
    ),

  rejectRecommendation: (recommendationId: number | string, req: RejectRecommendationRequest) =>
    apiRequest<RecommendationDto>(
      `/api/v1/approvals/${encodeURIComponent(String(recommendationId))}/reject`,
      {
        method: 'POST',
        body: req,
      },
    ),

  // 13. Audit, Simulation, Providers
  getAuditLogs: async (params: { category?: string; page?: number; size?: number }) => {
    const res = await apiRequest<unknown>(`/api/v1/audit${buildQuery(params)}`);
    return normalizePaginated<AuditLogDto>(res, params.page ?? 0, params.size ?? 50);
  },

  getSimulationStatus: () => apiRequest<SimulationStatusDto>('/api/v1/simulation/status'),

  controlSimulation: (req: SimulationControlRequest) =>
    apiRequest<SimulationStatusDto>('/api/v1/simulation/control', {
      method: 'POST',
      body: req,
    }),

  getProviders: () => apiRequest<ProvidersReportDto>('/api/v1/providers'),

  switchProviders: (req: ProviderSwitchRequest) =>
    apiRequest<ProvidersReportDto>('/api/v1/providers/switch', {
      method: 'POST',
      body: req,
    }),
};
