import React, { useState } from 'react';
import { NavLink, Outlet } from 'react-router-dom';
import { useQuery } from '@tanstack/react-query';
import {
  Activity,
  AlertTriangle,
  BarChart3,
  BookOpen,
  Bot,
  Boxes,
  CheckSquare,
  Clock,
  Cpu,
  FileSearch,
  GitCompare,
  Globe,
  LayoutDashboard,
  LogOut,
  Map as MapIcon,
  Menu,
  Package,
  PlayCircle,
  ShieldCheck,
  ShoppingCart,
  Sliders,
  Sparkles,
  Truck,
  Warehouse,
  X,
} from 'lucide-react';
import { api } from '../../api/client';
import { DEMO_ACCOUNTS, useAuth } from '../../context/AuthContext';
import { usePreferences } from '../../context/PreferencesContext';
import { QuickAssistantDrawer } from '../assistant/QuickAssistantDrawer';
import { OperatingProfileBadge, SyntheticBadge } from '../ui/Badges';

interface NavGroup {
  label: string;
  items: Array<{
    to: string;
    label: string;
    icon: React.ComponentType<{ className?: string }>;
    end?: boolean;
  }>;
}

export function AppLayout() {
  const { user, logout, quickSwitchRole } = useAuth();
  const { t, lang, toggleLang, currency, toggleCurrency, bi, fmtDate } = usePreferences();
  const [sidebarOpen, setSidebarOpen] = useState(false);
  const [quickAiOpen, setQuickAiOpen] = useState(false);
  const [switchingRole, setSwitchingRole] = useState(false);

  const summaryQuery = useQuery({
    queryKey: ['dashboard-summary'],
    queryFn: api.getDashboardSummary,
    refetchInterval: 30_000,
  });

  const summary = summaryQuery.data;

  const navGroups: NavGroup[] = [
    {
      label: t.nav.groupOverview,
      items: [
        { to: '/', label: t.nav.dashboard, icon: LayoutDashboard, end: true },
        { to: '/map', label: t.nav.map, icon: MapIcon },
        { to: '/warehouses', label: t.nav.warehouses, icon: Warehouse },
      ],
    },
    {
      label: t.nav.groupOperations,
      items: [
        { to: '/inventory', label: t.nav.inventory, icon: Boxes },
        { to: '/products', label: t.nav.products, icon: Package },
        { to: '/orders', label: t.nav.orders, icon: ShoppingCart },
        { to: '/fleet', label: t.nav.fleet, icon: Truck },
        { to: '/shipments', label: t.nav.shipments, icon: Activity },
      ],
    },
    {
      label: t.nav.groupIntelligence,
      items: [
        { to: '/forecasting', label: t.nav.forecasting, icon: BarChart3 },
        { to: '/alerts', label: t.nav.alerts, icon: AlertTriangle },
        { to: '/optimization', label: t.nav.optimization, icon: GitCompare },
        { to: '/assistant', label: t.nav.assistant, icon: Bot },
        { to: '/knowledge', label: t.nav.knowledge, icon: BookOpen },
      ],
    },
    {
      label: t.nav.groupGovernance,
      items: [
        { to: '/approvals', label: t.nav.approvals, icon: CheckSquare },
        { to: '/audit', label: t.nav.audit, icon: FileSearch },
        { to: '/simulation', label: t.nav.simulation, icon: PlayCircle },
        { to: '/providers', label: t.nav.providers, icon: Sliders },
      ],
    },
  ];

  const handleQuickRoleChange = async (username: string) => {
    if (!username) return;
    setSwitchingRole(true);
    try {
      await quickSwitchRole(username);
    } catch {
      // Errors surface via API error handling / user remains unchanged
    } finally {
      setSwitchingRole(false);
    }
  };

  return (
    <div className="min-h-screen bg-slate-950 text-slate-100 flex">
      {/* Mobile overlay */}
      {sidebarOpen && (
        <div
          className="fixed inset-0 z-30 bg-slate-950/70 backdrop-blur-sm lg:hidden"
          onClick={() => setSidebarOpen(false)}
        />
      )}

      {/* Sidebar */}
      <aside
        className={`fixed inset-y-0 start-0 z-40 w-72 flex flex-col border-e border-slate-800/90 bg-slate-900/95 backdrop-blur transition-transform duration-200 lg:static lg:translate-x-0 ${
          sidebarOpen ? 'translate-x-0' : lang === 'fa' ? 'translate-x-full lg:translate-x-0' : '-translate-x-full lg:translate-x-0'
        }`}
      >
        {/* Brand Header */}
        <div className="flex items-center justify-between border-b border-slate-800 px-4 py-4">
          <div className="flex items-center gap-2.5">
            <div className="flex h-9 w-9 items-center justify-center rounded-xl bg-cyan-500/15 border border-cyan-500/30 text-cyan-400">
              <Cpu className="h-5 w-5" />
            </div>
            <div>
              <div className="text-sm font-bold text-slate-100">{t.appName}</div>
              <div className="text-[10px] text-slate-400 line-clamp-1">{t.appSubtitle}</div>
            </div>
          </div>
          <button
            type="button"
            onClick={() => setSidebarOpen(false)}
            className="rounded-lg p-1 text-slate-400 hover:bg-slate-800 lg:hidden"
            aria-label="Close sidebar"
          >
            <X className="h-5 w-5" />
          </button>
        </div>

        {/* Navigation Links (All 17 operational pages) */}
        <nav aria-label="Primary Navigation" className="flex-1 overflow-y-auto px-3 py-4 space-y-5">
          {navGroups.map((group) => (
            <div key={group.label} className="space-y-1">
              <div className="px-3 text-[11px] font-semibold uppercase tracking-wider text-slate-500">
                {group.label}
              </div>
              <div className="space-y-0.5">
                {group.items.map((item) => {
                  const Icon = item.icon;
                  return (
                    <NavLink
                      key={item.to}
                      to={item.to}
                      end={item.end}
                      onClick={() => setSidebarOpen(false)}
                      className={({ isActive }) =>
                        `flex items-center gap-2.5 rounded-xl px-3 py-2 text-xs font-medium transition ${
                          isActive
                            ? 'bg-cyan-500/15 text-cyan-300 border border-cyan-500/30 shadow-sm'
                            : 'text-slate-300 hover:bg-slate-800/70 hover:text-slate-100 border border-transparent'
                        }`
                      }
                    >
                      <Icon className="h-4 w-4 shrink-0" />
                      <span className="truncate">{item.label}</span>
                    </NavLink>
                  );
                })}
              </div>
            </div>
          ))}
        </nav>

        {/* Sidebar Footer: User Profile & Quick Demo Switch */}
        <div className="border-t border-slate-800 p-3.5 space-y-2.5 bg-slate-950/50">
          {user && (
            <div className="rounded-xl border border-slate-800 bg-slate-900/90 p-2.5">
              <div className="flex items-center justify-between gap-2">
                <div className="min-w-0">
                  <div className="text-xs font-bold text-slate-100 truncate">
                    {bi(user.fullNameFa, user.fullNameEn)}
                  </div>
                  <div className="text-[11px] text-cyan-400 font-mono truncate">
                    {user.username} · {user.role}
                  </div>
                </div>
                <button
                  type="button"
                  onClick={logout}
                  title={t.logout}
                  className="rounded-lg border border-slate-700 p-1.5 text-slate-300 hover:border-rose-500/50 hover:text-rose-300 transition"
                >
                  <LogOut className="h-3.5 w-3.5" />
                </button>
              </div>
              <div className="mt-2 pt-2 border-t border-slate-800">
                <label className="block text-[10px] text-slate-400 mb-1">{t.switchRole}</label>
                <select
                  aria-label={t.switchRole}
                  disabled={switchingRole}
                  value={DEMO_ACCOUNTS.some((a) => a.username === user.username) ? user.username : ''}
                  onChange={(e) => handleQuickRoleChange(e.target.value)}
                  className="w-full rounded-lg border border-slate-700 bg-slate-950 px-2 py-1 text-[11px] text-slate-200 focus:border-cyan-500 focus:outline-none"
                >
                  {DEMO_ACCOUNTS.map((acct) => (
                    <option key={acct.username} value={acct.username}>
                      {bi(acct.labelFa, acct.labelEn)}
                    </option>
                  ))}
                </select>
              </div>
            </div>
          )}
        </div>
      </aside>

      {/* Main Content Area */}
      <div className="flex-1 flex flex-col min-w-0">
        {/* Synthetic Data Watermark Bar */}
        <div className="border-b border-indigo-500/25 bg-indigo-950/30 px-4 py-1.5 flex flex-wrap items-center justify-between gap-2 text-[11px] text-indigo-200">
          <div className="flex items-center gap-2">
            <SyntheticBadge />
            <span>{t.syntheticWatermark}</span>
          </div>
          <div className="flex items-center gap-1.5 text-emerald-300">
            <ShieldCheck className="h-3.5 w-3.5" />
            <span>{bi('۱۰۰٪ مستقل و آفلاین — بدون شبکه خارجی', '100% Air-Gapped Local Sovereign Stack')}</span>
          </div>
        </div>

        {/* Operational Top Bar */}
        <header className="sticky top-0 z-20 border-b border-slate-800 bg-slate-900/90 backdrop-blur px-4 py-2.5">
          <div className="flex flex-wrap items-center justify-between gap-3">
            <div className="flex flex-wrap items-center gap-2.5">
              <button
                type="button"
                onClick={() => setSidebarOpen(true)}
                className="rounded-lg border border-slate-700 p-1.5 text-slate-300 hover:bg-slate-800 lg:hidden"
                aria-label="Open menu"
              >
                <Menu className="h-4 w-4" />
              </button>

              {/* Active Operating Profile Badge */}
              <OperatingProfileBadge
                profile={summary?.operatingProfile}
                llmProvider={summary?.llmProvider}
                llmModel={summary?.llmModel}
                deterministicMock={summary?.deterministicMockLlm}
                testId="active-profile-badge"
              />

              {/* Simulated Clock */}
              <div
                data-testid="simulated-clock"
                className="inline-flex items-center gap-1.5 rounded-lg border border-slate-700 bg-slate-950 px-2.5 py-1 text-xs text-slate-300"
              >
                <Clock className="h-3.5 w-3.5 text-cyan-400" />
                <span className="text-slate-400">{t.simulatedClockLabel}:</span>
                <span className="font-semibold text-slate-100">
                  {summary?.simulatedTime ? fmtDate(summary.simulatedTime) : '—'}
                </span>
                {summary?.simulationRunning && (
                  <span className="h-2 w-2 rounded-full bg-emerald-400 animate-pulse" />
                )}
              </div>

              {/* Active Crisis Badge */}
              {summary?.activeCrisis ? (
                <div
                  data-testid="active-crisis-badge"
                  className="inline-flex items-center gap-1.5 rounded-lg border border-rose-500/50 bg-rose-500/15 px-2.5 py-1 text-xs font-semibold text-rose-200"
                >
                  <AlertTriangle className="h-3.5 w-3.5 text-rose-400 animate-pulse" />
                  <span>
                    {t.activeCrisisPrefix} {summary.activeCrisis}
                  </span>
                </div>
              ) : (
                <div
                  data-testid="active-crisis-badge"
                  className="inline-flex items-center gap-1.5 rounded-lg border border-emerald-500/30 bg-emerald-500/10 px-2.5 py-1 text-xs font-medium text-emerald-300"
                >
                  <span>{t.noCrisis}</span>
                </div>
              )}
            </div>

            {/* Right / End Controls */}
            <div className="flex flex-wrap items-center gap-2">
              <button
                type="button"
                data-testid="currency-toggle"
                onClick={toggleCurrency}
                className="rounded-lg border border-slate-700 bg-slate-950 px-2.5 py-1.5 text-xs font-semibold text-amber-300 hover:border-amber-400/60 transition"
              >
                {currency === 'TOMAN' ? t.currencyToman : t.currencyRial}
              </button>

              <button
                type="button"
                data-testid="lang-toggle"
                onClick={toggleLang}
                className="inline-flex items-center gap-1.5 rounded-lg border border-slate-700 bg-slate-950 px-2.5 py-1.5 text-xs font-semibold text-slate-200 hover:border-cyan-400/60 transition"
              >
                <Globe className="h-3.5 w-3.5 text-cyan-400" />
                <span>{t.langSwitchBtn}</span>
              </button>

              <button
                type="button"
                data-testid="quick-ai-btn"
                onClick={() => setQuickAiOpen(true)}
                className="inline-flex items-center gap-1.5 rounded-lg bg-cyan-500 px-3 py-1.5 text-xs font-bold text-slate-950 hover:bg-cyan-400 transition"
              >
                <Sparkles className="h-3.5 w-3.5" />
                <span>{t.openQuickAi}</span>
              </button>

              {user && (
                <button
                  type="button"
                  onClick={logout}
                  className="inline-flex items-center gap-1 rounded-lg border border-slate-700 bg-slate-950 px-2.5 py-1.5 text-xs text-slate-300 hover:border-rose-500/50 hover:text-rose-200 transition lg:hidden"
                >
                  <LogOut className="h-3.5 w-3.5" />
                  <span>{t.logout}</span>
                </button>
              )}
            </div>
          </div>
        </header>

        {/* Page Outlet */}
        <main className="flex-1 p-4 md:p-6 max-w-[1600px] w-full mx-auto">
          <Outlet />
        </main>
      </div>

      {/* Quick AI Assistant Drawer */}
      <QuickAssistantDrawer open={quickAiOpen} onClose={() => setQuickAiOpen(false)} />
    </div>
  );
}
