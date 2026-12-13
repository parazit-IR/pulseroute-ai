import React, { useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { Cpu, Globe, KeyRound, ShieldCheck, UserCheck } from 'lucide-react';
import { DEMO_ACCOUNTS, useAuth } from '../context/AuthContext';
import { usePreferences } from '../context/PreferencesContext';
import { ErrorBanner, SyntheticBadge } from '../components/ui/Badges';

export function LoginPage() {
  const { login, isLoading } = useAuth();
  const { t, toggleLang, currency, toggleCurrency, bi } = usePreferences();
  const navigate = useNavigate();

  const [username, setUsername] = useState('manager');
  const [password, setPassword] = useState('Manager@1234');
  const [error, setError] = useState<unknown>(null);

  const performLogin = async (u: string, p: string) => {
    setError(null);
    try {
      await login(u, p);
      navigate('/', { replace: true });
    } catch (err) {
      setError(err);
    }
  };

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!username.trim() || !password.trim()) return;
    await performLogin(username.trim(), password);
  };

  const handleDemoRoleClick = async (u: string, p: string) => {
    setUsername(u);
    setPassword(p);
    await performLogin(u, p);
  };

  return (
    <div className="min-h-screen bg-slate-950 text-slate-100 flex flex-col justify-between p-4 md:p-8">
      {/* Top Preference Bar */}
      <div className="max-w-5xl w-full mx-auto flex flex-wrap items-center justify-between gap-3">
        <div className="flex items-center gap-2">
          <SyntheticBadge />
          <span className="text-xs text-slate-400">{t.syntheticWatermark}</span>
        </div>
        <div className="flex items-center gap-2">
          <button
            type="button"
            data-testid="currency-toggle"
            onClick={toggleCurrency}
            className="rounded-lg border border-slate-800 bg-slate-900 px-3 py-1.5 text-xs font-semibold text-amber-300 hover:border-amber-500/50"
          >
            {currency === 'TOMAN' ? t.currencyToman : t.currencyRial}
          </button>
          <button
            type="button"
            data-testid="lang-toggle"
            onClick={toggleLang}
            className="inline-flex items-center gap-1.5 rounded-lg border border-slate-800 bg-slate-900 px-3 py-1.5 text-xs font-semibold text-slate-200 hover:border-cyan-500/50"
          >
            <Globe className="h-3.5 w-3.5 text-cyan-400" />
            <span>{t.langSwitchBtn}</span>
          </button>
        </div>
      </div>

      {/* Main Auth Card */}
      <div className="max-w-5xl w-full mx-auto my-8 grid grid-cols-1 lg:grid-cols-12 gap-6 items-stretch">
        {/* Login Form */}
        <div className="lg:col-span-5 rounded-2xl border border-slate-800 bg-slate-900/90 p-6 md:p-8 shadow-2xl flex flex-col justify-between">
          <div>
            <div className="flex items-center gap-3 mb-6">
              <div className="flex h-11 w-11 items-center justify-center rounded-2xl bg-cyan-500/15 border border-cyan-500/30 text-cyan-400">
                <Cpu className="h-6 w-6" />
              </div>
              <div>
                <h1 className="text-lg font-bold text-slate-100">{t.appName}</h1>
                <p className="text-xs text-slate-400">{t.appSubtitle}</p>
              </div>
            </div>

            {Boolean(error) && (
              <div className="mb-4">
                <ErrorBanner error={error} />
              </div>
            )}

            <form onSubmit={handleSubmit} className="space-y-4">
              <div>
                <label htmlFor="username" className="block text-xs font-semibold text-slate-300 mb-1.5">
                  {bi('نام کاربری سازمانی', 'Username')}
                </label>
                <input
                  id="username"
                  name="username"
                  type="text"
                  autoComplete="username"
                  value={username}
                  onChange={(e) => setUsername(e.target.value)}
                  className="w-full rounded-xl border border-slate-700 bg-slate-950 px-3.5 py-2.5 text-sm text-slate-100 focus:border-cyan-400 focus:outline-none"
                  required
                />
              </div>

              <div>
                <label htmlFor="password" className="block text-xs font-semibold text-slate-300 mb-1.5">
                  {bi('گذرواژه', 'Password')}
                </label>
                <input
                  id="password"
                  name="password"
                  type="password"
                  autoComplete="current-password"
                  value={password}
                  onChange={(e) => setPassword(e.target.value)}
                  className="w-full rounded-xl border border-slate-700 bg-slate-950 px-3.5 py-2.5 text-sm text-slate-100 focus:border-cyan-400 focus:outline-none"
                  required
                />
              </div>

              <button
                type="submit"
                disabled={isLoading}
                className="w-full inline-flex items-center justify-center gap-2 rounded-xl bg-cyan-500 px-4 py-2.5 text-sm font-bold text-slate-950 hover:bg-cyan-400 disabled:opacity-60 transition"
              >
                <KeyRound className="h-4 w-4" />
                <span>
                  {isLoading
                    ? bi('در حال احراز هویت...', 'Signing in...')
                    : bi('ورود به سامانه عملیاتی', 'Sign In to Operations')}
                </span>
              </button>
            </form>
          </div>

          <div className="mt-6 pt-4 border-t border-slate-800 flex items-center gap-2 text-[11px] text-slate-400">
            <ShieldCheck className="h-4 w-4 text-emerald-400 shrink-0" />
            <span>
              {bi(
                'تمامی نشست‌ها با توکن JWT و گزارش ممیزی تغییرناپذیر ثبت می‌شوند.',
                'All sessions are JWT-authenticated and logged in the immutable audit trail.',
              )}
            </span>
          </div>
        </div>

        {/* 5 Quick One-Click Demo Role Buttons */}
        <div className="lg:col-span-7 rounded-2xl border border-slate-800 bg-slate-900/60 p-6 md:p-8 flex flex-col justify-between">
          <div>
            <div className="flex items-center justify-between gap-2 mb-4">
              <div className="flex items-center gap-2">
                <UserCheck className="h-5 w-5 text-cyan-400" />
                <h2 className="text-sm font-bold text-slate-100">
                  {bi('ورود سریع با نقش‌های آزمایشی (RBAC Demo)', 'One-Click Demo Role Access (RBAC)')}
                </h2>
              </div>
              <span className="text-[11px] text-slate-400 font-mono">5 Roles</span>
            </div>
            <p className="text-xs text-slate-400 mb-4">
              {bi(
                'برای ارزیابی کنترل دسترسی نقش‌محور (تأیید HITL مدیر، تغییر Provider ادمین، عملیات انبار و ممیزی)، یکی از حساب‌های زیر را انتخاب کنید:',
                'Select any demo role below to prefill credentials and authenticate directly with role-based permissions:',
              )}
            </p>

            <div className="grid grid-cols-1 sm:grid-cols-2 gap-3">
              {DEMO_ACCOUNTS.map((acct) => (
                <button
                  key={acct.username}
                  type="button"
                  data-testid={`demo-role-${acct.username}`}
                  disabled={isLoading}
                  onClick={() => handleDemoRoleClick(acct.username, acct.password)}
                  className="text-start rounded-xl border border-slate-800 bg-slate-950/80 p-3.5 hover:border-cyan-500/60 hover:bg-slate-800/70 transition group"
                >
                  <div className="flex items-center justify-between gap-2">
                    <span className="text-xs font-bold text-slate-100 group-hover:text-cyan-300">
                      {bi(acct.labelFa, acct.labelEn)}
                    </span>
                    <span className="rounded bg-slate-800 px-1.5 py-0.5 text-[10px] font-mono text-cyan-300">
                      {acct.role}
                    </span>
                  </div>
                  <p className="mt-1.5 text-[11px] text-slate-400 leading-relaxed">
                    {bi(acct.descFa, acct.descEn)}
                  </p>
                </button>
              ))}
            </div>
          </div>

          <div className="mt-5 rounded-xl border border-indigo-500/30 bg-indigo-950/25 p-3.5 text-xs text-indigo-200">
            <strong>{bi('توضیح داده‌های مصنوعی:', 'Synthetic Data Disclaimer:')}</strong>{' '}
            {bi(
              'شبکه پخش کالاهای تندمصرف «پارسیان پخش» شامل ۱۳ انبار، ۱۰۰ کالا و ۵۰ خودرو تماماً داده‌های مصنوعی شبیه‌سازی‌شده برای نمایش تصمیم‌یار هوش مصنوعی و بهینه‌سازی ریاضی است.',
              'Parsian Pakhsh Fictional FMCG Network (13 hubs, 100 SKUs, 50 fleet vehicles) is 100% synthetic data for offline AI & OR-Tools decision support.',
            )}
          </div>
        </div>
      </div>

      <div className="max-w-5xl w-full mx-auto text-center text-[11px] text-slate-500">
        PulseRoute AI · Offline Sovereign Distribution & Logistics Platform
      </div>
    </div>
  );
}
