import React, { createContext, useCallback, useContext, useEffect, useMemo, useState } from 'react';
import { useQueryClient } from '@tanstack/react-query';
import { api, AUTH_TOKEN_KEY, AUTH_USER_KEY } from '../api/client';
import type { UserProfile, UserRole } from '../types/api';

export interface DemoAccountPreset {
  username: string;
  password: string;
  role: UserRole;
  labelFa: string;
  labelEn: string;
  descFa: string;
  descEn: string;
}

export const DEMO_ACCOUNTS: DemoAccountPreset[] = [
  {
    username: 'manager',
    password: 'Manager@1234',
    role: 'LOGISTICS_MANAGER',
    labelFa: 'مدیر لجستیک (manager)',
    labelEn: 'Logistics Manager (manager)',
    descFa: 'مجوز تأیید و اجرای انتقال بین‌انباری (HITL)',
    descEn: 'Can approve & execute HITL inventory transfers',
  },
  {
    username: 'admin',
    password: 'Admin@1234',
    role: 'ADMIN',
    labelFa: 'مدیر ارشد سامانه (admin)',
    labelEn: 'System Admin (admin)',
    descFa: 'مدیریت کامل، تغییر Provider و تأیید تصمیمات',
    descEn: 'Full access, runtime provider switching & approvals',
  },
  {
    username: 'operator',
    password: 'Operator@1234',
    role: 'WAREHOUSE_OPERATOR',
    labelFa: 'اپراتور انبار (operator)',
    labelEn: 'Warehouse Operator (operator)',
    descFa: 'عملیات موجودی، سفارش و ثبت پیشنهاد (بدون تأیید نهایی)',
    descEn: 'Inventory, orders & draft creation (cannot approve HITL)',
  },
  {
    username: 'analyst',
    password: 'Analyst@1234',
    role: 'ANALYST',
    labelFa: 'تحلیل‌گر زنجیره تأمین (analyst)',
    labelEn: 'Supply Chain Analyst (analyst)',
    descFa: 'پیش‌بینی تقاضا، بهینه‌سازی و دستیار هوش مصنوعی',
    descEn: 'Forecasting, OR-Tools scenarios & AI assistant',
  },
  {
    username: 'auditor',
    password: 'Auditor@1234',
    role: 'AUDITOR',
    labelFa: 'بازرس و ممیز (auditor)',
    labelEn: 'Compliance Auditor (auditor)',
    descFa: 'بازرسی گزارش ممیزی تغییرناپذیر و ردیابی تصمیمات',
    descEn: 'Read-only inspection of immutable audit logs & traces',
  },
];

interface AuthContextValue {
  token: string | null;
  user: UserProfile | null;
  isAuthenticated: boolean;
  isLoading: boolean;
  canApprove: boolean;
  isAdmin: boolean;
  login: (username: string, password: string) => Promise<UserProfile>;
  quickSwitchRole: (username: string) => Promise<UserProfile>;
  logout: () => void;
}

const AuthContext = createContext<AuthContextValue | null>(null);

function readStoredUser(): UserProfile | null {
  if (typeof window === 'undefined') return null;
  try {
    const raw = window.localStorage.getItem(AUTH_USER_KEY);
    return raw ? (JSON.parse(raw) as UserProfile) : null;
  } catch {
    return null;
  }
}

export function AuthProvider({ children }: { children: React.ReactNode }) {
  const queryClient = useQueryClient();
  const [token, setToken] = useState<string | null>(() =>
    typeof window !== 'undefined' ? window.localStorage.getItem(AUTH_TOKEN_KEY) : null,
  );
  const [user, setUser] = useState<UserProfile | null>(readStoredUser);
  const [isLoading, setIsLoading] = useState<boolean>(false);

  const logout = useCallback(() => {
    if (typeof window !== 'undefined') {
      window.localStorage.removeItem(AUTH_TOKEN_KEY);
      window.localStorage.removeItem(AUTH_USER_KEY);
    }
    setToken(null);
    setUser(null);
    queryClient.clear();
  }, [queryClient]);

  useEffect(() => {
    const onUnauthorized = () => logout();
    window.addEventListener('pulseroute:unauthorized', onUnauthorized);
    return () => window.removeEventListener('pulseroute:unauthorized', onUnauthorized);
  }, [logout]);

  useEffect(() => {
    let active = true;
    if (token && !user) {
      setIsLoading(true);
      api
        .me()
        .then((profile) => {
          if (!active) return;
          setUser(profile);
          window.localStorage.setItem(AUTH_USER_KEY, JSON.stringify(profile));
        })
        .catch(() => {
          if (active) logout();
        })
        .finally(() => {
          if (active) setIsLoading(false);
        });
    }
    return () => {
      active = false;
    };
  }, [token, user, logout]);

  const login = useCallback(
    async (username: string, password: string): Promise<UserProfile> => {
      setIsLoading(true);
      try {
        const res = await api.login({ username, password });
        const profile: UserProfile = {
          username: res.username,
          fullNameEn: res.fullNameEn,
          fullNameFa: res.fullNameFa,
          role: res.role,
        };
        if (typeof window !== 'undefined') {
          window.localStorage.setItem(AUTH_TOKEN_KEY, res.token);
          window.localStorage.setItem(AUTH_USER_KEY, JSON.stringify(profile));
        }
        setToken(res.token);
        setUser(profile);
        queryClient.invalidateQueries();
        return profile;
      } finally {
        setIsLoading(false);
      }
    },
    [queryClient],
  );

  const quickSwitchRole = useCallback(
    async (username: string): Promise<UserProfile> => {
      const preset = DEMO_ACCOUNTS.find((a) => a.username === username);
      if (!preset) {
        throw new Error(`Unknown demo user: ${username}`);
      }
      return login(preset.username, preset.password);
    },
    [login],
  );

  const canApprove = user?.role === 'LOGISTICS_MANAGER' || user?.role === 'ADMIN';
  const isAdmin = user?.role === 'ADMIN';

  const value = useMemo<AuthContextValue>(
    () => ({
      token,
      user,
      isAuthenticated: Boolean(token && user),
      isLoading,
      canApprove,
      isAdmin,
      login,
      quickSwitchRole,
      logout,
    }),
    [token, user, isLoading, canApprove, isAdmin, login, quickSwitchRole, logout],
  );

  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>;
}

export function useAuth(): AuthContextValue {
  const ctx = useContext(AuthContext);
  if (!ctx) {
    throw new Error('useAuth must be used within AuthProvider');
  }
  return ctx;
}
