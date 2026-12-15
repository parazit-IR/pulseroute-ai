import React from 'react';
import { BrowserRouter, Navigate, Route, Routes } from 'react-router-dom';
import { QueryClient, QueryClientProvider } from '@tanstack/react-query';
import { AuthProvider, useAuth } from './context/AuthContext';
import { PreferencesProvider } from './context/PreferencesContext';
import { AppLayout } from './components/layout/AppLayout';
import { LoginPage } from './pages/LoginPage';
import { DashboardPage } from './pages/DashboardPage';
import { NetworkMapPage } from './pages/NetworkMapPage';
import { WarehousesPage } from './pages/WarehousesPage';
import { ProductsPage } from './pages/ProductsPage';
import { InventoryPage } from './pages/InventoryPage';
import { OrdersPage } from './pages/OrdersPage';
import { FleetPage } from './pages/FleetPage';
import { ShipmentsPage } from './pages/ShipmentsPage';
import { ForecastingPage } from './pages/ForecastingPage';
import { AlertsPage } from './pages/AlertsPage';
import { OptimizationPage } from './pages/OptimizationPage';
import { ScenariosPage } from './pages/ScenariosPage';
import { AssistantPage } from './pages/AssistantPage';
import { KnowledgePage } from './pages/KnowledgePage';
import { ApprovalsPage } from './pages/ApprovalsPage';
import { AuditPage } from './pages/AuditPage';
import { SimulationPage } from './pages/SimulationPage';
import { ProvidersPage } from './pages/ProvidersPage';

const queryClient = new QueryClient({
  defaultOptions: {
    queries: {
      retry: 1,
      refetchOnWindowFocus: false,
      staleTime: 10_000,
    },
  },
});

function ProtectedShell() {
  const { isAuthenticated, isLoading } = useAuth();

  if (isLoading) {
    return (
      <div className="min-h-screen bg-slate-950 text-slate-200 flex items-center justify-center text-sm">
        PulseRoute AI...
      </div>
    );
  }

  if (!isAuthenticated) {
    return <Navigate to="/login" replace />;
  }

  return <AppLayout />;
}

function LoginRoute() {
  const { isAuthenticated } = useAuth();
  if (isAuthenticated) {
    return <Navigate to="/" replace />;
  }
  return <LoginPage />;
}

export default function App() {
  return (
    <QueryClientProvider client={queryClient}>
      <PreferencesProvider>
        <AuthProvider>
          <BrowserRouter>
            <Routes>
              <Route path="/login" element={<LoginRoute />} />
              <Route element={<ProtectedShell />}>
                <Route path="/" element={<DashboardPage />} />
                <Route path="/map" element={<NetworkMapPage />} />
                <Route path="/warehouses" element={<WarehousesPage />} />
                <Route path="/products" element={<ProductsPage />} />
                <Route path="/inventory" element={<InventoryPage />} />
                <Route path="/orders" element={<OrdersPage />} />
                <Route path="/fleet" element={<FleetPage />} />
                <Route path="/shipments" element={<ShipmentsPage />} />
                <Route path="/forecasting" element={<ForecastingPage />} />
                <Route path="/alerts" element={<AlertsPage />} />
                <Route path="/optimization" element={<OptimizationPage />} />
                <Route path="/scenarios" element={<ScenariosPage />} />
                <Route path="/assistant" element={<AssistantPage />} />
                <Route path="/knowledge" element={<KnowledgePage />} />
                <Route path="/approvals" element={<ApprovalsPage />} />
                <Route path="/audit" element={<AuditPage />} />
                <Route path="/simulation" element={<SimulationPage />} />
                <Route path="/providers" element={<ProvidersPage />} />
              </Route>
              <Route path="*" element={<Navigate to="/" replace />} />
            </Routes>
          </BrowserRouter>
        </AuthProvider>
      </PreferencesProvider>
    </QueryClientProvider>
  );
}
