import React, { createContext, useCallback, useContext, useEffect, useMemo, useState } from 'react';
import { translations, type TranslationDict } from '../i18n/translations';
import {
  formatCartons,
  formatCurrency,
  formatDateTime,
  formatDistanceKm,
  formatHours,
  formatNumber,
  formatPercent,
  type CurrencyUnit,
  type Language,
} from '../utils/format';

export const LANG_STORAGE_KEY = 'pulseroute_lang';
export const CURRENCY_STORAGE_KEY = 'pulseroute_currency';

interface PreferencesContextValue {
  lang: Language;
  dir: 'rtl' | 'ltr';
  currency: CurrencyUnit;
  t: TranslationDict;
  setLang: (lang: Language) => void;
  toggleLang: () => void;
  setCurrency: (currency: CurrencyUnit) => void;
  toggleCurrency: () => void;
  bi: (faText: string | undefined | null, enText: string | undefined | null) => string;
  fmtCurrency: (amountToman: number | null | undefined) => string;
  fmtNumber: (val: number | null | undefined, maxDecimals?: number) => string;
  fmtCartons: (cartons: number | null | undefined) => string;
  fmtKm: (km: number | null | undefined) => string;
  fmtHours: (hours: number | null | undefined) => string;
  fmtPct: (pct: number | null | undefined, decimals?: number) => string;
  fmtDate: (iso: string | null | undefined) => string;
}

const PreferencesContext = createContext<PreferencesContextValue | null>(null);

function getInitialLang(): Language {
  if (typeof window !== 'undefined') {
    const stored = window.localStorage.getItem(LANG_STORAGE_KEY);
    if (stored === 'en' || stored === 'fa') {
      return stored;
    }
  }
  return 'fa';
}

function getInitialCurrency(): CurrencyUnit {
  if (typeof window !== 'undefined') {
    const stored = window.localStorage.getItem(CURRENCY_STORAGE_KEY);
    if (stored === 'TOMAN' || stored === 'RIAL') {
      return stored;
    }
  }
  return 'TOMAN';
}

export function PreferencesProvider({ children }: { children: React.ReactNode }) {
  const [lang, setLangState] = useState<Language>(getInitialLang);
  const [currency, setCurrencyState] = useState<CurrencyUnit>(getInitialCurrency);

  const dir: 'rtl' | 'ltr' = lang === 'fa' ? 'rtl' : 'ltr';

  useEffect(() => {
    if (typeof document !== 'undefined') {
      document.documentElement.lang = lang;
      document.documentElement.dir = dir;
    }
    if (typeof window !== 'undefined') {
      window.localStorage.setItem(LANG_STORAGE_KEY, lang);
    }
  }, [lang, dir]);

  useEffect(() => {
    if (typeof window !== 'undefined') {
      window.localStorage.setItem(CURRENCY_STORAGE_KEY, currency);
    }
  }, [currency]);

  const setLang = useCallback((next: Language) => setLangState(next), []);
  const toggleLang = useCallback(
    () => setLangState((prev) => (prev === 'fa' ? 'en' : 'fa')),
    [],
  );

  const setCurrency = useCallback((next: CurrencyUnit) => setCurrencyState(next), []);
  const toggleCurrency = useCallback(
    () => setCurrencyState((prev) => (prev === 'TOMAN' ? 'RIAL' : 'TOMAN')),
    [],
  );

  const bi = useCallback(
    (faText: string | undefined | null, enText: string | undefined | null) => {
      if (lang === 'fa') {
        return faText || enText || '';
      }
      return enText || faText || '';
    },
    [lang],
  );

  const value = useMemo<PreferencesContextValue>(
    () => ({
      lang,
      dir,
      currency,
      t: translations[lang],
      setLang,
      toggleLang,
      setCurrency,
      toggleCurrency,
      bi,
      fmtCurrency: (amountToman) => formatCurrency(amountToman, currency, lang),
      fmtNumber: (val, maxDecimals = 1) => formatNumber(val, lang, maxDecimals),
      fmtCartons: (cartons) => formatCartons(cartons, lang),
      fmtKm: (km) => formatDistanceKm(km, lang),
      fmtHours: (hours) => formatHours(hours, lang),
      fmtPct: (pct, decimals = 1) => formatPercent(pct, lang, decimals),
      fmtDate: (iso) => formatDateTime(iso, lang),
    }),
    [lang, dir, currency, setLang, toggleLang, setCurrency, toggleCurrency, bi],
  );

  return <PreferencesContext.Provider value={value}>{children}</PreferencesContext.Provider>;
}

export function usePreferences(): PreferencesContextValue {
  const ctx = useContext(PreferencesContext);
  if (!ctx) {
    throw new Error('usePreferences must be used within PreferencesProvider');
  }
  return ctx;
}
