import React, { useEffect, useMemo, useRef, useState } from 'react';
import maplibregl from 'maplibre-gl';
import { Layers, MapPin, Navigation, ShieldCheck, Truck } from 'lucide-react';
import { usePreferences } from '../../context/PreferencesContext';
import type {
  GeoJsonFeature,
  GeoJsonFeatureCollection,
  ShipmentDto,
  WarehouseDto,
} from '../../types/api';
import { RiskBadge } from '../ui/Badges';

export type CorridorFilter = 'ALL' | 'ACTIVE_TRANSFERS' | 'CRITICAL_RISK' | 'ANOMALIES';

interface OfflineIranMapProps {
  warehouses: WarehouseDto[];
  networkGeoJson?: GeoJsonFeatureCollection | null;
  shipments?: ShipmentDto[];
  selectedWarehouseCode?: string | null;
  onSelectWarehouse?: (code: string) => void;
  corridorFilter?: CorridorFilter;
  heightClass?: string;
}

function detectWebGlSupport(): boolean {
  if (typeof window === 'undefined' || typeof document === 'undefined') return false;
  // jsdom in Vitest does not support WebGL
  if (/jsdom/i.test(window.navigator?.userAgent || '')) return false;
  try {
    const canvas = document.createElement('canvas');
    const gl =
      canvas.getContext('webgl2') ||
      canvas.getContext('webgl') ||
      canvas.getContext('experimental-webgl');
    return Boolean(gl);
  } catch {
    return false;
  }
}

const FALLBACK_OUTLINE_RING: [number, number][] = [
  [44.04, 39.38], [44.78, 39.71], [45.45, 38.87], [46.54, 38.94], [48.01, 39.69],
  [48.88, 38.42], [49.45, 37.48], [50.68, 36.91], [52.25, 36.60], [53.98, 36.92],
  [55.45, 38.10], [57.35, 37.98], [59.25, 37.35], [61.15, 36.52], [60.85, 34.80],
  [60.88, 33.45], [61.78, 30.85], [61.55, 29.35], [63.30, 27.12], [61.55, 25.18],
  [59.20, 25.45], [57.10, 26.35], [56.45, 27.18], [54.88, 26.55], [52.65, 27.45],
  [51.20, 28.35], [50.15, 30.05], [48.55, 29.98], [48.02, 31.02], [47.15, 32.45],
  [45.65, 33.78], [45.82, 35.15], [45.05, 36.80], [44.32, 38.65], [44.04, 39.38],
];

function riskColorHex(risk?: string): string {
  const r = (risk || 'LOW').toUpperCase();
  if (r === 'CRITICAL') return '#f43f5e';
  if (r === 'HIGH') return '#fb923c';
  if (r === 'WARNING' || r === 'MEDIUM') return '#facc15';
  return '#10b981';
}

// Equirectangular projection tuned to Iran's bounding box [43.5..63.8 E, 24.5..40.2 N]
function projectLonLatToSvg(lon: number, lat: number): { x: number; y: number } {
  const minLon = 43.5;
  const maxLon = 63.8;
  const minLat = 24.5;
  const maxLat = 40.2;
  const width = 820;
  const height = 560;
  const x = ((lon - minLon) / (maxLon - minLon)) * width;
  const y = height - ((lat - minLat) / (maxLat - minLat)) * height;
  return { x, y };
}

export function OfflineIranMap({
  warehouses,
  networkGeoJson,
  shipments = [],
  selectedWarehouseCode,
  onSelectWarehouse,
  corridorFilter = 'ALL',
  heightClass = 'h-[460px]',
}: OfflineIranMapProps) {
  const { bi, fmtCartons, fmtPct, lang } = usePreferences();
  const [baseOutline, setBaseOutline] = useState<GeoJsonFeatureCollection | null>(null);
  const [zonesGeoJson, setZonesGeoJson] = useState<GeoJsonFeatureCollection | null>(null);
  const [webGlSupported] = useState<boolean>(detectWebGlSupport);
  const [renderMode, setRenderMode] = useState<'webgl' | 'svg'>(() =>
    detectWebGlSupport() ? 'webgl' : 'svg',
  );
  const [hoveredCode, setHoveredCode] = useState<string | null>(null);

  const mapContainerRef = useRef<HTMLDivElement | null>(null);
  const mapRef = useRef<maplibregl.Map | null>(null);
  const markersRef = useRef<maplibregl.Marker[]>([]);

  // Load 100% local offline GeoJSON files from /geo/
  useEffect(() => {
    let active = true;
    fetch('/geo/iran-outline.geojson')
      .then((r) => (r.ok ? r.json() : null))
      .then((data) => {
        if (active && data) setBaseOutline(data as GeoJsonFeatureCollection);
      })
      .catch(() => {
        // Fallback inline polygon already available
      });

    fetch('/geo/iran-provinces.geojson')
      .then((r) => (r.ok ? r.json() : null))
      .then((data) => {
        if (active && data) setZonesGeoJson(data as GeoJsonFeatureCollection);
      })
      .catch(() => {
        // Optional zones layer
      });

    return () => {
      active = false;
    };
  }, []);

  const warehouseByCode = useMemo(() => {
    const map = new Map<string, WarehouseDto>();
    for (const w of warehouses) {
      map.set(w.code, w);
    }
    return map;
  }, [warehouses]);

  // Build derived corridor lines combining backend map-geojson + active shipments + base corridors
  const computedCorridors = useMemo(() => {
    const lines: Array<{
      id: string;
      fromCode: string;
      toCode: string;
      coordinates: [number, number][];
      status: 'ACTIVE_TRANSFER' | 'CRITICAL' | 'ANOMALY' | 'NORMAL';
      label: string;
      cartons?: number;
    }> = [];

    const seenPairs = new Set<string>();

    // 1. Live shipments corridors
    for (const shp of shipments) {
      const src = warehouseByCode.get(shp.sourceWarehouseCode);
      const dst = warehouseByCode.get(shp.destinationWarehouseCode);
      if (!src || !dst) continue;

      const pairKey = `${src.code}->${dst.code}-${shp.shipmentCode}`;
      seenPairs.add(`${src.code}-${dst.code}`);
      seenPairs.add(`${dst.code}-${src.code}`);

      let status: 'ACTIVE_TRANSFER' | 'CRITICAL' | 'ANOMALY' | 'NORMAL' = 'NORMAL';
      if (shp.anomalyFlagged) {
        status = 'ANOMALY';
      } else if ((shp.status || '').toUpperCase() === 'IN_TRANSIT') {
        status = 'ACTIVE_TRANSFER';
      } else if ((dst.riskLevel || '').toUpperCase() === 'CRITICAL') {
        status = 'CRITICAL';
      } else {
        status = 'ACTIVE_TRANSFER';
      }

      lines.push({
        id: pairKey,
        fromCode: src.code,
        toCode: dst.code,
        coordinates: [
          [src.longitude, src.latitude],
          [dst.longitude, dst.latitude],
        ],
        status,
        label: `${shp.shipmentCode}: ${src.code} → ${dst.code}`,
        cartons: shp.quantityCartons,
      });
    }

    // 2. Backend /api/v1/warehouses/map-geojson LineString features
    if (networkGeoJson?.features) {
      networkGeoJson.features.forEach((f, idx) => {
        if (f.geometry?.type === 'LineString' && Array.isArray(f.geometry.coordinates)) {
          const props = f.properties || {};
          const from = String(props.sourceCode || props.from || '');
          const to = String(props.targetCode || props.to || '');
          if (from && to && seenPairs.has(`${from}-${to}`)) return;
          const dstWh = warehouseByCode.get(to);
          const rawStatus = String(props.status || '').toUpperCase();
          let status: 'ACTIVE_TRANSFER' | 'CRITICAL' | 'ANOMALY' | 'NORMAL' = 'NORMAL';
          if (rawStatus.includes('ANOMAL')) status = 'ANOMALY';
          else if (rawStatus.includes('TRANS') || rawStatus.includes('ACTIVE'))
            status = 'ACTIVE_TRANSFER';
          else if ((dstWh?.riskLevel || '').toUpperCase() === 'CRITICAL' || rawStatus === 'CRITICAL')
            status = 'CRITICAL';

          lines.push({
            id: `net-line-${idx}`,
            fromCode: from,
            toCode: to,
            coordinates: f.geometry.coordinates as [number, number][],
            status,
            label: `${from || 'HUB'} ↔ ${to || 'HUB'}`,
          });
        }
      });
    }

    // 3. Connect Central DC (or first hub) to regional hubs if no backend lines exist yet
    if (lines.length === 0 && warehouses.length > 1) {
      const central =
        warehouses.find((w) => w.warehouseType === 'CENTRAL_DC' || w.code.includes('THR')) ||
        warehouses[0];
      const semnan = warehouses.find((w) => w.code === 'SMN');
      for (const w of warehouses) {
        if (w.code === central.code) continue;
        const isCritical = (w.riskLevel || '').toUpperCase() === 'CRITICAL';
        if (w.code === 'MSH' && semnan) {
          lines.push({
            id: `auto-smn-msh`,
            fromCode: semnan.code,
            toCode: w.code,
            coordinates: [
              [semnan.longitude, semnan.latitude],
              [w.longitude, w.latitude],
            ],
            status: isCritical ? 'CRITICAL' : 'NORMAL',
            label: `${semnan.code} → ${w.code}`,
          });
        }
        lines.push({
          id: `auto-${central.code}-${w.code}`,
          fromCode: central.code,
          toCode: w.code,
          coordinates: [
            [central.longitude, central.latitude],
            [w.longitude, w.latitude],
          ],
          status: isCritical ? 'CRITICAL' : 'NORMAL',
          label: `${central.code} → ${w.code}`,
        });
      }
    }

    return lines.filter((line) => {
      if (corridorFilter === 'ACTIVE_TRANSFERS') return line.status === 'ACTIVE_TRANSFER';
      if (corridorFilter === 'CRITICAL_RISK') return line.status === 'CRITICAL';
      if (corridorFilter === 'ANOMALIES') return line.status === 'ANOMALY';
      return true;
    });
  }, [shipments, networkGeoJson, warehouses, warehouseByCode, corridorFilter]);

  const corridorsFeatureCollection = useMemo<GeoJsonFeatureCollection>(
    () => ({
      type: 'FeatureCollection',
      features: computedCorridors.map((c) => ({
        type: 'Feature',
        properties: {
          id: c.id,
          status: c.status,
          label: c.label,
        },
        geometry: {
          type: 'LineString',
          coordinates: c.coordinates,
        },
      })),
    }),
    [computedCorridors],
  );

  const warehousesFeatureCollection = useMemo<GeoJsonFeatureCollection>(
    () => ({
      type: 'FeatureCollection',
      features: warehouses.map((w) => ({
        type: 'Feature',
        properties: {
          code: w.code,
          nameEn: w.nameEn,
          nameFa: w.nameFa,
          warehouseType: w.warehouseType,
          riskLevel: (w.riskLevel || 'LOW').toUpperCase(),
          selected: w.code === selectedWarehouseCode ? 1 : 0,
        },
        geometry: {
          type: 'Point',
          coordinates: [w.longitude, w.latitude],
        },
      })),
    }),
    [warehouses, selectedWarehouseCode],
  );

  const effectiveBaseGeoJson = useMemo<GeoJsonFeatureCollection>(() => {
    if (baseOutline) return baseOutline;
    return {
      type: 'FeatureCollection',
      features: [
        {
          type: 'Feature',
          properties: { code: 'IRN' },
          geometry: {
            type: 'Polygon',
            coordinates: [FALLBACK_OUTLINE_RING],
          },
        },
      ],
    };
  }, [baseOutline]);

  // Initialize 100% Offline MapLibre GL JS when renderMode === 'webgl'
  useEffect(() => {
    if (renderMode !== 'webgl' || !mapContainerRef.current) return;

    let mapInstance: maplibregl.Map | null = null;
    try {
      mapInstance = new maplibregl.Map({
        container: mapContainerRef.current,
        attributionControl: false,
        center: [53.688, 32.4279],
        zoom: 4.3,
        minZoom: 3.4,
        maxZoom: 9.5,
        // 100% Inline Offline Style — NO glyphs URL, NO sprite URL, NO external tile URLs!
        style: {
          version: 8,
          sources: {
            'iran-base': {
              type: 'geojson',
              data: effectiveBaseGeoJson as unknown as GeoJSON.FeatureCollection,
            },
            'iran-zones': {
              type: 'geojson',
              data: (zonesGeoJson || {
                type: 'FeatureCollection',
                features: [],
              }) as unknown as GeoJSON.FeatureCollection,
            },
            'live-corridors': {
              type: 'geojson',
              data: corridorsFeatureCollection as unknown as GeoJSON.FeatureCollection,
            },
            'live-warehouses': {
              type: 'geojson',
              data: warehousesFeatureCollection as unknown as GeoJSON.FeatureCollection,
            },
          },
          layers: [
            {
              id: 'offline-background',
              type: 'background',
              paint: { 'background-color': '#020617' },
            },
            {
              id: 'iran-zones-fill',
              type: 'fill',
              source: 'iran-zones',
              paint: {
                'fill-color': '#0f172a',
                'fill-opacity': 0.4,
              },
            },
            {
              id: 'iran-zones-line',
              type: 'line',
              source: 'iran-zones',
              paint: {
                'line-color': '#1e293b',
                'line-width': 1,
              },
            },
            {
              id: 'iran-country-fill',
              type: 'fill',
              source: 'iran-base',
              filter: ['in', ['geometry-type'], ['literal', ['Polygon', 'MultiPolygon']]],
              paint: {
                'fill-color': '#0f172a',
                'fill-opacity': 0.88,
              },
            },
            {
              id: 'iran-country-border',
              type: 'line',
              source: 'iran-base',
              filter: ['in', ['geometry-type'], ['literal', ['Polygon', 'MultiPolygon']]],
              paint: {
                'line-color': '#38bdf8',
                'line-width': 2,
                'line-opacity': 0.6,
              },
            },
            {
              id: 'iran-default-roads',
              type: 'line',
              source: 'iran-base',
              filter: ['==', ['geometry-type'], 'LineString'],
              paint: {
                'line-color': '#334155',
                'line-width': 1.3,
                'line-dasharray': [3, 2],
                'line-opacity': 0.55,
              },
            },
            {
              id: 'network-corridors-layer',
              type: 'line',
              source: 'live-corridors',
              paint: {
                'line-color': [
                  'match',
                  ['get', 'status'],
                  'CRITICAL',
                  '#f43f5e',
                  'ACTIVE_TRANSFER',
                  '#22d3ee',
                  'ANOMALY',
                  '#f59e0b',
                  '#64748b',
                ],
                'line-width': [
                  'match',
                  ['get', 'status'],
                  'CRITICAL',
                  3.2,
                  'ACTIVE_TRANSFER',
                  3.2,
                  'ANOMALY',
                  2.8,
                  1.8,
                ],
                'line-opacity': 0.88,
              },
            },
            {
              id: 'warehouses-halo',
              type: 'circle',
              source: 'live-warehouses',
              paint: {
                'circle-radius': [
                  'match',
                  ['get', 'riskLevel'],
                  'CRITICAL',
                  18,
                  'HIGH',
                  14,
                  11,
                ],
                'circle-color': [
                  'match',
                  ['get', 'riskLevel'],
                  'CRITICAL',
                  '#f43f5e',
                  'HIGH',
                  '#fb923c',
                  'WARNING',
                  '#facc15',
                  '#10b981',
                ],
                'circle-opacity': 0.25,
              },
            },
            {
              id: 'warehouses-circle',
              type: 'circle',
              source: 'live-warehouses',
              paint: {
                'circle-radius': [
                  'case',
                  ['==', ['get', 'selected'], 1],
                  10,
                  ['==', ['get', 'warehouseType'], 'CENTRAL_DC'],
                  8.5,
                  7,
                ],
                'circle-color': [
                  'match',
                  ['get', 'riskLevel'],
                  'CRITICAL',
                  '#f43f5e',
                  'HIGH',
                  '#fb923c',
                  'WARNING',
                  '#facc15',
                  '#10b981',
                ],
                'circle-stroke-color': '#f8fafc',
                'circle-stroke-width': ['case', ['==', ['get', 'selected'], 1], 3, 1.8],
              },
            },
          ],
        },
      });

      mapInstance.addControl(new maplibregl.NavigationControl({ showCompass: false }), 'bottom-right');

      mapInstance.on('error', (ev) => {
        if (ev?.error && /webgl/i.test(String(ev.error.message || ''))) {
          setRenderMode('svg');
        }
      });

      mapInstance.on('click', 'warehouses-circle', (e) => {
        const feat = e.features?.[0];
        const code = feat?.properties?.code;
        if (code && onSelectWarehouse) {
          onSelectWarehouse(String(code));
        }
      });

      mapRef.current = mapInstance;
    } catch {
      setRenderMode('svg');
    }

    return () => {
      markersRef.current.forEach((m) => m.remove());
      markersRef.current = [];
      if (mapInstance) {
        mapInstance.remove();
      }
      mapRef.current = null;
    };
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [renderMode]);

  // Update GeoJSON sources and HTML Markers dynamically without remote font PBF requests
  useEffect(() => {
    const map = mapRef.current;
    if (!map || renderMode !== 'webgl') return;

    const applyUpdates = () => {
      const baseSrc = map.getSource('iran-base') as maplibregl.GeoJSONSource | undefined;
      if (baseSrc) baseSrc.setData(effectiveBaseGeoJson as unknown as GeoJSON.FeatureCollection);

      const zoneSrc = map.getSource('iran-zones') as maplibregl.GeoJSONSource | undefined;
      if (zoneSrc && zonesGeoJson) {
        zoneSrc.setData(zonesGeoJson as unknown as GeoJSON.FeatureCollection);
      }

      const corrSrc = map.getSource('live-corridors') as maplibregl.GeoJSONSource | undefined;
      if (corrSrc) {
        corrSrc.setData(corridorsFeatureCollection as unknown as GeoJSON.FeatureCollection);
      }

      const whSrc = map.getSource('live-warehouses') as maplibregl.GeoJSONSource | undefined;
      if (whSrc) {
        whSrc.setData(warehousesFeatureCollection as unknown as GeoJSON.FeatureCollection);
      }

      markersRef.current.forEach((m) => m.remove());
      markersRef.current = [];

      for (const wh of warehouses) {
        const el = document.createElement('button');
        el.type = 'button';
        const isSelected = wh.code === selectedWarehouseCode;
        const isCritical = (wh.riskLevel || '').toUpperCase() === 'CRITICAL';
        el.className = `px-1.5 py-0.5 rounded text-[10px] font-bold shadow border transition transform -translate-y-5 ${
          isSelected
            ? 'bg-cyan-500 text-slate-950 border-white scale-110 z-20'
            : isCritical
              ? 'bg-rose-950/95 text-rose-200 border-rose-400/70'
              : 'bg-slate-900/90 text-slate-200 border-slate-600/80 hover:border-cyan-400'
        }`;
        el.textContent = lang === 'fa' ? `${wh.cityFa} (${wh.code})` : `${wh.cityEn} (${wh.code})`;
        el.onclick = (ev) => {
          ev.stopPropagation();
          onSelectWarehouse?.(wh.code);
        };

        const marker = new maplibregl.Marker({ element: el, anchor: 'bottom' })
          .setLngLat([wh.longitude, wh.latitude])
          .addTo(map);
        markersRef.current.push(marker);
      }
    };

    if (map.isStyleLoaded()) {
      applyUpdates();
    } else {
      map.once('load', applyUpdates);
    }
  }, [
    effectiveBaseGeoJson,
    zonesGeoJson,
    corridorsFeatureCollection,
    warehousesFeatureCollection,
    warehouses,
    selectedWarehouseCode,
    lang,
    renderMode,
    onSelectWarehouse,
  ]);

  // Extract polygon paths for offline SVG GeoJSON schematic renderer
  const svgPolygons = useMemo(() => {
    const paths: string[] = [];
    const features: GeoJsonFeature[] = effectiveBaseGeoJson.features || [];
    const buildRingPath = (ring: [number, number][]) =>
      ring
        .map(([lon, lat], idx) => {
          const { x, y } = projectLonLatToSvg(lon, lat);
          return `${idx === 0 ? 'M' : 'L'}${x.toFixed(1)},${y.toFixed(1)}`;
        })
        .join(' ') + ' Z';

    for (const f of features) {
      if (f.geometry?.type === 'Polygon') {
        const rings = f.geometry.coordinates as [number, number][][];
        if (rings[0]) paths.push(buildRingPath(rings[0]));
      } else if (f.geometry?.type === 'MultiPolygon') {
        const polys = f.geometry.coordinates as [number, number][][][];
        for (const poly of polys) {
          if (poly[0]) paths.push(buildRingPath(poly[0]));
        }
      }
    }
    if (paths.length === 0) {
      paths.push(buildRingPath(FALLBACK_OUTLINE_RING));
    }
    return paths;
  }, [effectiveBaseGeoJson]);

  const activeWh =
    warehouses.find((w) => w.code === (hoveredCode || selectedWarehouseCode)) ||
    warehouses.find((w) => (w.riskLevel || '').toUpperCase() === 'CRITICAL') ||
    warehouses[0];

  return (
    <div
      data-testid="offline-iran-map"
      className={`relative w-full overflow-hidden rounded-2xl border border-slate-800 bg-slate-950 ${heightClass}`}
    >
      {/* Top Overlay Badge: 100% Offline Sovereign Guarantee + Renderer Toggle */}
      <div className="pointer-events-none absolute inset-x-3 top-3 z-10 flex flex-wrap items-center justify-between gap-2">
        <div className="pointer-events-auto inline-flex items-center gap-1.5 rounded-lg border border-cyan-500/30 bg-slate-900/90 px-2.5 py-1 text-[11px] font-medium text-cyan-200 backdrop-blur">
          <ShieldCheck className="h-3.5 w-3.5 text-emerald-400" />
          <span>
            {bi(
              'نقشه برداری ۱۰۰٪ آفلاین ایران (GeoJSON محلی — بدون تایل خارجی)',
              '100% Offline Iran GeoJSON Map (Zero External CDN Tiles)',
            )}
          </span>
        </div>

        <div className="pointer-events-auto flex items-center gap-1.5">
          {webGlSupported && (
            <button
              type="button"
              onClick={() => setRenderMode((m) => (m === 'webgl' ? 'svg' : 'webgl'))}
              className="inline-flex items-center gap-1 rounded-lg border border-slate-700 bg-slate-900/90 px-2.5 py-1 text-[11px] font-medium text-slate-200 hover:border-cyan-400 transition"
            >
              <Layers className="h-3.5 w-3.5 text-cyan-400" />
              {renderMode === 'webgl'
                ? bi('نمای شماتیک دوبعدی (SVG)', '2D Schematic SVG')
                : bi('نمای MapLibre GL', 'MapLibre WebGL')}
            </button>
          )}
        </div>
      </div>

      {/* MapLibre GL Canvas OR Interactive Offline SVG GeoJSON Layer */}
      {renderMode === 'webgl' ? (
        <div ref={mapContainerRef} className="h-full w-full" />
      ) : (
        <div className="h-full w-full flex items-center justify-center bg-slate-950 p-2">
          <svg
            viewBox="0 0 820 560"
            className="h-full w-full max-h-full select-none"
            role="img"
            aria-label={bi('نقشه شبکه توزیع ایران', 'Iran Distribution Network Map')}
          >
            <defs>
              <radialGradient id="iranBgGrad" cx="50%" cy="50%" r="60%">
                <stop offset="0%" stopColor="#0f172a" />
                <stop offset="100%" stopColor="#020617" />
              </radialGradient>
            </defs>
            <rect x="0" y="0" width="820" height="560" fill="url(#iranBgGrad)" />

            {/* Iran Country Polygons */}
            {svgPolygons.map((d, i) => (
              <path
                key={i}
                d={d}
                fill="#0f172a"
                stroke="#38bdf8"
                strokeWidth={2}
                strokeOpacity={0.65}
              />
            ))}

            {/* Base Logistics Trunk Corridors */}
            {(effectiveBaseGeoJson.features || [])
              .filter((f) => f.geometry?.type === 'LineString')
              .map((f, idx) => {
                const coords = f.geometry.coordinates as [number, number][];
                const pts = coords
                  .map(([lon, lat]) => {
                    const p = projectLonLatToSvg(lon, lat);
                    return `${p.x.toFixed(1)},${p.y.toFixed(1)}`;
                  })
                  .join(' ');
                return (
                  <polyline
                    key={`base-road-${idx}`}
                    points={pts}
                    fill="none"
                    stroke="#334155"
                    strokeWidth={1.5}
                    strokeDasharray="5 4"
                    opacity={0.65}
                  />
                );
              })}

            {/* Live Supply & Transfer Corridors */}
            {computedCorridors.map((corr) => {
              const pts = corr.coordinates
                .map(([lon, lat]) => {
                  const p = projectLonLatToSvg(lon, lat);
                  return `${p.x.toFixed(1)},${p.y.toFixed(1)}`;
                })
                .join(' ');
              const color =
                corr.status === 'CRITICAL'
                  ? '#f43f5e'
                  : corr.status === 'ACTIVE_TRANSFER'
                    ? '#22d3ee'
                    : corr.status === 'ANOMALY'
                      ? '#f59e0b'
                      : '#64748b';
              return (
                <polyline
                  key={corr.id}
                  points={pts}
                  fill="none"
                  stroke={color}
                  strokeWidth={corr.status === 'NORMAL' ? 1.8 : 3}
                  strokeDasharray={corr.status === 'ACTIVE_TRANSFER' ? '8 4' : undefined}
                  opacity={0.9}
                />
              );
            })}

            {/* Warehouse Hub Nodes */}
            {warehouses.map((wh) => {
              const { x, y } = projectLonLatToSvg(wh.longitude, wh.latitude);
              const color = riskColorHex(wh.riskLevel);
              const isSelected = wh.code === selectedWarehouseCode;
              const isCentral = wh.warehouseType === 'CENTRAL_DC';
              return (
                <g
                  key={wh.code}
                  data-testid={`map-node-${wh.code}`}
                  className="cursor-pointer"
                  onClick={() => onSelectWarehouse?.(wh.code)}
                  onMouseEnter={() => setHoveredCode(wh.code)}
                  onMouseLeave={() => setHoveredCode(null)}
                >
                  <circle
                    cx={x}
                    cy={y}
                    r={isSelected ? 17 : (wh.riskLevel || '').toUpperCase() === 'CRITICAL' ? 15 : 11}
                    fill={color}
                    opacity={0.25}
                  />
                  <circle
                    cx={x}
                    cy={y}
                    r={isSelected ? 8.5 : isCentral ? 7.5 : 6}
                    fill={color}
                    stroke="#f8fafc"
                    strokeWidth={isSelected ? 2.8 : 1.8}
                  />
                  <text
                    x={x}
                    y={y - 11}
                    textAnchor="middle"
                    fill={isSelected ? '#22d3ee' : '#e2e8f0'}
                    fontSize="11"
                    fontWeight="700"
                  >
                    {lang === 'fa' ? `${wh.cityFa} (${wh.code})` : `${wh.cityEn} (${wh.code})`}
                  </text>
                </g>
              );
            })}
          </svg>
        </div>
      )}

      {/* Bottom Legend + Selected Hub Quick Telemetry Card */}
      <div className="pointer-events-none absolute inset-x-3 bottom-3 z-10 flex flex-wrap items-end justify-between gap-2">
        <div className="pointer-events-auto flex flex-wrap items-center gap-3 rounded-xl border border-slate-800 bg-slate-900/90 px-3 py-2 text-[11px] text-slate-300 backdrop-blur">
          <span className="inline-flex items-center gap-1.5">
            <span className="h-2.5 w-2.5 rounded-full bg-rose-500" />
            {bi('ریسک بحرانی', 'Critical Risk')}
          </span>
          <span className="inline-flex items-center gap-1.5">
            <span className="h-2.5 w-2.5 rounded-full bg-orange-400" />
            {bi('ریسک بالا', 'High Risk')}
          </span>
          <span className="inline-flex items-center gap-1.5">
            <span className="h-2.5 w-2.5 rounded-full bg-emerald-500" />
            {bi('موجودی پایدار', 'Nominal')}
          </span>
          <span className="inline-flex items-center gap-1.5">
            <span className="h-0.5 w-4 bg-cyan-400 inline-block" />
            {bi('انتقال فعال', 'Active Transfer')}
          </span>
        </div>

        {activeWh && (
          <div
            onClick={() => onSelectWarehouse?.(activeWh.code)}
            className="pointer-events-auto cursor-pointer rounded-xl border border-slate-700/90 bg-slate-900/95 px-3.5 py-2.5 text-xs text-slate-200 shadow-xl backdrop-blur hover:border-cyan-400/60 transition max-w-xs"
          >
            <div className="flex items-center justify-between gap-3 mb-1">
              <div className="flex items-center gap-1.5 font-bold text-slate-100">
                <MapPin className="h-3.5 w-3.5 text-cyan-400" />
                <span>{bi(activeWh.nameFa, activeWh.nameEn)}</span>
              </div>
              <RiskBadge level={activeWh.riskLevel} />
            </div>
            <div className="flex flex-wrap items-center gap-3 text-[11px] text-slate-400">
              <span>
                {bi('موجودی:', 'Stock:')}{' '}
                <strong className="text-slate-200">
                  {fmtCartons(activeWh.currentStockCartons)}
                </strong>
              </span>
              <span>
                {bi('اشغال ظرفیت:', 'Utilization:')}{' '}
                <strong className="text-cyan-300">{fmtPct(activeWh.utilizationPct)}</strong>
              </span>
              {computedCorridors.length > 0 && (
                <span className="inline-flex items-center gap-1 text-cyan-300">
                  <Truck className="h-3 w-3" />
                  <Navigation className="h-3 w-3" />
                </span>
              )}
            </div>
          </div>
        )}
      </div>
    </div>
  );
}
