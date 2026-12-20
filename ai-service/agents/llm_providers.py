"""
Pluggable LLM Providers for PulseRoute AI Operational Assistant:
- MockLlmProvider: Deterministic bilingual (Persian & English) grounded synthesis for DEMO / TEST profiles
  (is_deterministic_mock=True).
- OllamaLlmProvider: Sovereign on-premise Ollama inference (qwen2.5:7b) via httpx.AsyncClient(trust_env=False)
  bypassing host HTTP_PROXY (is_deterministic_mock=False).
- OpenAiCompatibleLlmProvider: OpenAI-compatible endpoint adapter strictly enforcing SovereignNetworkGuard
  (blocks external hosts when APP_ALLOW_EXTERNAL_NETWORK=false).
"""
from __future__ import annotations

import asyncio
import json
import os
from typing import Any, Dict, List, Optional

import httpx

from providers.network_guard import SovereignNetworkGuard
from providers.ports import LlmProvider, ProviderMetadata


class MockLlmProvider(LlmProvider):
    """
    Deterministic, grounded bilingual (Persian & English) LLM provider for DEMO & TEST profiles.
    Synthesizes answers strictly from verified tool outputs and RAG policy citations.
    Always sets is_deterministic_mock=True.
    """

    def __init__(self, model_name: str = "deterministic-grounded-mock-v1") -> None:
        self.model_name = model_name

    def generate(
        self,
        system_prompt: str,
        user_prompt: str,
        temperature: float = 0.1,
        max_tokens: int = 900,
    ) -> Dict[str, Any]:
        # Expect structured JSON payload inside user_prompt when invoked by the orchestrator;
        # falls back gracefully if called directly with plain text.
        try:
            payload = json.loads(user_prompt)
        except Exception:
            payload = {"question": user_prompt, "language": "en", "intent": "NETWORK_STATUS"}

        lang = str(payload.get("language", "en")).lower()
        intent = str(payload.get("intent", "NETWORK_STATUS"))
        tool_results: Dict[str, Any] = payload.get("tool_results", {}) or {}
        citations: List[Dict[str, Any]] = payload.get("citations", []) or []
        proposal: Optional[Dict[str, Any]] = payload.get("proposed_recommendation")

        citation_codes = [c.get("doc_code", "") for c in citations if c.get("doc_code")]
        cite_str_en = ", ".join(citation_codes) if citation_codes else "POL-HITL-003"
        cite_str_fa = "، ".join(citation_codes) if citation_codes else "POL-HITL-003"

        if intent == "SHORTAGE_OPTIMIZATION":
            text = self._render_shortage_optimization(lang, tool_results, proposal, cite_str_en, cite_str_fa)
        elif intent == "DEMAND_FORECAST":
            text = self._render_demand_forecast(lang, tool_results, cite_str_en, cite_str_fa)
        elif intent == "ANOMALY_INVESTIGATION":
            text = self._render_anomaly_investigation(lang, tool_results, cite_str_en, cite_str_fa)
        elif intent == "FLEET_ROUTING":
            text = self._render_fleet_routing(lang, tool_results, cite_str_en, cite_str_fa)
        elif intent == "POLICY_QUERY":
            text = self._render_policy_query(lang, citations, cite_str_en, cite_str_fa)
        else:
            text = self._render_network_status(lang, tool_results, cite_str_en, cite_str_fa)

        return {
            "text": text,
            "provider": "mock",
            "model": self.model_name,
            "is_deterministic_mock": True,
        }

    def _render_shortage_optimization(
        self,
        lang: str,
        tool_results: Dict[str, Any],
        proposal: Optional[Dict[str, Any]],
        cite_en: str,
        cite_fa: str,
    ) -> str:
        opt = tool_results.get("run_redistribution_optimization", {})
        pol_tool = tool_results.get("get_active_policies", {})
        rec = opt.get("recommended_scenario") or {}
        base = opt.get("baseline_comparison") or {}
        allocs = rec.get("allocations", [])
        dst = (proposal or {}).get("destination_warehouse") or rec.get("destination_warehouse") or "MSH"
        sku = (proposal or {}).get("product_sku") or rec.get("product_sku") or "PRD-001"
        total_cost = int(rec.get("total_cost_toman", 0))
        base_cost = int(base.get("baseline_cost_toman", 0))
        savings = int(base.get("cost_difference_toman", 0))
        savings_pct = float(base.get("savings_percent", 0.0))
        status = str(opt.get("solver_status", "OPTIMAL"))
        feas_status = str(opt.get("feasibility_status", "FEASIBLE"))
        blocked_whs: List[str] = list(opt.get("blocked_warehouses") or pol_tool.get("blocked_warehouses") or [])
        applied_pols: List[Dict[str, Any]] = list(opt.get("applied_policies") or pol_tool.get("applied_policies") or [])
        permitted_alts: List[str] = list(opt.get("permitted_alternative_warehouses") or [])
        fulfilled = int(opt.get("fulfilled_cartons", rec.get("fulfilled_cartons", 0)))
        unfulfilled = int(opt.get("unfulfilled_shortage_cartons", rec.get("unfulfilled_cartons", 0)))

        policy_labels_en = [
            f"{p.get('policy_code')} v{p.get('policy_version', 1)}"
            + (f" (src: {p.get('source_document_code')})" if p.get("source_document_code") else "")
            for p in applied_pols
            if p.get("policy_code")
        ]
        policy_labels_fa = [
            f"{p.get('policy_code')} نسخه {p.get('policy_version', 1)}"
            + (f" (سند: {p.get('source_document_code')})" if p.get("source_document_code") else "")
            for p in applied_pols
            if p.get("policy_code")
        ]

        if lang == "fa":
            alloc_parts = [
                f"{int(a['quantity_cartons']):,} کارتن از {a['source_warehouse_code']} "
                f"(هزینه {int(a['total_cost_toman']):,} تومان)"
                for a in allocs
            ]
            alloc_summary = " و ".join(alloc_parts) if alloc_parts else "بدون تخصیص مجاز"
            lines_fa = [
                f"تحلیل بهینه‌سازی ریاضی (OR-Tools CP-SAT، وضعیت {status} / {feas_status}) برای جبران کمبود کالای {sku} در انبار {dst} انجام شد."
            ]
            if blocked_whs:
                blocked_str_fa = "، ".join(blocked_whs)
                pol_str_fa = "، ".join(policy_labels_fa) if policy_labels_fa else "سیاست فعال"
                alt_str_fa = "، ".join(permitted_alts) if permitted_alts else "هیچ انبار مجازی"
                lines_fa.append(
                    f"• انبارهای مسدودشده: به دلیل فعال بودن قانون سازمانی ممنوعیت خروج کالا، انبارهای [{blocked_str_fa}] "
                    f"توسط [{pol_str_fa}] از تخصیص خروجی حذف شدند. انبارهای جایگزین مجاز: [{alt_str_fa}]."
                )
            lines_fa.append(f"• برنامه پیشنهادی بهینه: {alloc_summary}.")
            if feas_status == "INFEASIBLE":
                lines_fa.append(
                    f"• وضعیت تأمین: غیرقابل تأمین (INFEASIBLE). مقدار تأمین‌شده: 0 کارتن؛ کسری باقی‌مانده: {unfulfilled:,} کارتن."
                )
            elif feas_status == "PARTIAL_FULFILLMENT":
                lines_fa.append(
                    f"• وضعیت تأمین: تأمین جزئی (PARTIAL_FULFILLMENT). مقدار تأمین‌شده: {fulfilled:,} کارتن؛ "
                    f"کسری باقی‌مانده: {unfulfilled:,} کارتن. هزینه کل: {total_cost:,} تومان."
                )
            else:
                lines_fa.append(
                    f"• هزینه کل بهینه: {total_cost:,} تومان در مقایسه با هزینه مبنا {base_cost:,} تومان "
                    f"(صرفه‌جویی {savings:,} تومان معادل {savings_pct:.2f}٪)."
                )
            lines_fa.append(f"• مستندات سیاست مرتبط: [{cite_fa}].")
            lines_fa.append(
                "• هشدار حاکمیتی: این پیشنهاد صرفاً جنبه مشاوره‌ای دارد و اجرای آن مستلزم تأیید انسانی مدیر لجستیک است (requires_human_approval=true)."
            )
            return "\n".join(lines_fa)

        alloc_parts_en = [
            f"{int(a['quantity_cartons']):,} cartons from {a['source_warehouse_code']} "
            f"({int(a['total_cost_toman']):,} Toman)"
            for a in allocs
        ]
        alloc_summary_en = " + ".join(alloc_parts_en) if alloc_parts_en else "no permitted feasible allocations"
        lines_en = [
            f"Mathematical redistribution optimization (OR-Tools CP-SAT, status {status} / {feas_status}) completed for "
            f"{sku} shortage at {dst}."
        ]
        if blocked_whs:
            blocked_str_en = ", ".join(blocked_whs)
            pol_str_en = ", ".join(policy_labels_en) if policy_labels_en else "active mandatory policy"
            alt_str_en = ", ".join(permitted_alts) if permitted_alts else "none"
            lines_en.append(
                f"- Blocked warehouses: [{blocked_str_en}] excluded by mandatory policy [{pol_str_en}]. "
                f"Permitted alternative warehouses: [{alt_str_en}]."
            )
        lines_en.append(f"- Optimal plan: {alloc_summary_en}.")
        if feas_status == "INFEASIBLE":
            lines_en.append(
                f"- Fulfillment status: INFEASIBLE. Fulfilled: 0 cartons; remaining unfulfilled shortage: {unfulfilled:,} cartons."
            )
        elif feas_status == "PARTIAL_FULFILLMENT":
            lines_en.append(
                f"- Fulfillment status: PARTIAL_FULFILLMENT. Fulfilled: {fulfilled:,} cartons; "
                f"remaining unfulfilled shortage: {unfulfilled:,} cartons. Total cost: {total_cost:,} Toman."
            )
        else:
            lines_en.append(
                f"- Total optimal cost: {total_cost:,} Toman vs baseline {base_cost:,} Toman "
                f"(savings: {savings:,} Toman, {savings_pct:.2f}%)."
            )
        lines_en.append(f"- Policy citations: [{cite_en}].")
        lines_en.append(
            "- Governance: Proposal drafted in advisory mode only; human manager approval is mandatory (requires_human_approval=true)."
        )
        return "\n".join(lines_en)

    def _render_demand_forecast(
        self,
        lang: str,
        tool_results: Dict[str, Any],
        cite_en: str,
        cite_fa: str,
    ) -> str:
        fc = tool_results.get("get_demand_forecast", {})
        preds = fc.get("predictions", [])
        risk = tool_results.get("assess_stockout_risk", {})
        assessments = risk.get("assessments", [])
        provider = fc.get("provider", "lightgbm")

        if preds:
            p0 = preds[0]
            wh = p0.get("warehouse_code", "MSH")
            sku = p0.get("product_sku", "PRD-001")
            demand = int(p0.get("predicted_demand_cartons", 0))
            low = int(p0.get("lower_bound_cartons", 0))
            high = int(p0.get("upper_bound_cartons", 0))
            horizon = p0.get("horizon_label", "7d")
        else:
            wh, sku, demand, low, high, horizon = "MSH", "PRD-001", 0, 0, 0, "7d"

        risk_level = assessments[0].get("risk_level", "MEDIUM") if assessments else "MEDIUM"
        shortage = int(assessments[0].get("projected_shortage_cartons", 0)) if assessments else 0

        if lang == "fa":
            return (
                f"پیش‌بینی تقاضا توسط موتور {provider} برای انبار {wh} و کالای {sku} (افق {horizon}):\n"
                f"• تقاضای پیش‌بینی‌شده: {demand:,} کارتن (بازه اطمینان ۹۰٪: {low:,} تا {high:,} کارتن).\n"
                f"• سطح ریسک اتمام موجودی: {risk_level} (کسری برآوردشده: {shortage:,} کارتن).\n"
                f"• سیاست‌های مرجع: [{cite_fa}]."
            )

        return (
            f"Demand forecast generated by {provider} for {wh} / {sku} (horizon {horizon}):\n"
            f"- Predicted demand: {demand:,} cartons (90% interval: {low:,} to {high:,} cartons).\n"
            f"- Stockout risk level: {risk_level} (projected shortage: {shortage:,} cartons).\n"
            f"- Policy citations: [{cite_en}]."
        )

    def _render_anomaly_investigation(
        self,
        lang: str,
        tool_results: Dict[str, Any],
        cite_en: str,
        cite_fa: str,
    ) -> str:
        anom = tool_results.get("detect_transport_anomalies", {})
        items = anom.get("anomalies", [])
        count = len(items)
        provider = anom.get("provider", "isolation_forest")
        top = items[0] if items else None

        if lang == "fa":
            if top:
                return (
                    f"پایش ناهنجاری حمل‌ونقل با موتور {provider} تعداد {count} محموله مشکوک شناسایی کرد.\n"
                    f"• مهم‌ترین مورد: {top['shipment_code']} در مسیر {top['source_warehouse_code']} به "
                    f"{top['destination_warehouse_code']} ({top['anomaly_type']}، شدت {top['severity']}، "
                    f"هزینه {int(top['cost_per_carton_toman']):,} تومان/کارتن، تأخیر {top['delay_hours']} ساعت).\n"
                    f"• مطابق سیاست [{cite_fa}]، ارجاع به واحد حسابرسی داخلی توصیه می‌شود."
                )
            return f"هیچ ناهنجاری بحرانی در حمل‌ونقل شناسایی نشد. سیاست مرجع: [{cite_fa}]."

        if top:
            return (
                f"Transport anomaly detection ({provider}) flagged {count} anomalous shipments.\n"
                f"- Top finding: {top['shipment_code']} on corridor {top['source_warehouse_code']}->"
                f"{top['destination_warehouse_code']} ({top['anomaly_type']}, severity {top['severity']}, "
                f"{int(top['cost_per_carton_toman']):,} Toman/carton, {top['delay_hours']}h delay).\n"
                f"- Escalate to Internal Audit per policy [{cite_en}]."
            )
        return f"No critical transport anomalies detected. Policy reference: [{cite_en}]."

    def _render_fleet_routing(
        self,
        lang: str,
        tool_results: Dict[str, Any],
        cite_en: str,
        cite_fa: str,
    ) -> str:
        fleet = tool_results.get("get_fleet_availability", {})
        vrp = tool_results.get("run_vrp_routing", {})
        total_veh = int(fleet.get("total_vehicles", 0))
        avail_veh = int(fleet.get("available_vehicles", 0))
        dist = float(vrp.get("total_distance_km", 0.0))
        cost = int(vrp.get("total_cost_toman", 0))
        status = vrp.get("solver_status", "OPTIMAL")

        if lang == "fa":
            return (
                f"وضعیت ناوگان و مسیریابی بهینه (OR-Tools CVRP، وضعیت {status}):\n"
                f"• ناوگان در دسترس: {avail_veh} از {total_veh} خودرو.\n"
                f"• مسافت کل مسیر بهینه: {dist:.1f} کیلومتر با هزینه {cost:,} تومان.\n"
                f"• سیاست مرجع: [{cite_fa}]. اعزام واقعی نیازمند تأیید مدیر لجستیک است."
            )

        return (
            f"Fleet availability and CVRP routing summary (OR-Tools, status {status}):\n"
            f"- Available fleet: {avail_veh} of {total_veh} vehicles.\n"
            f"- Optimized route distance: {dist:.1f} km at total cost {cost:,} Toman.\n"
            f"- Policy reference: [{cite_en}]. Human manager dispatch approval required."
        )

    def _render_policy_query(
        self,
        lang: str,
        citations: List[Dict[str, Any]],
        cite_en: str,
        cite_fa: str,
    ) -> str:
        top = citations[0] if citations else None
        if lang == "fa":
            if top:
                return (
                    f"بر اساس پایگاه دانش سیاست‌های عملیاتی شرکت پخش پارسیان (مصنوعی):\n"
                    f"• سند مرجع اصلی: {top['doc_code']} — {top['title']} (نسخه {top['version']}).\n"
                    f"• خلاصه: {top['snippet']}\n"
                    f"• سایر اسناد مرتبط: [{cite_fa}]."
                )
            return "سند سیاستی مرتبط با سطح دسترسی شما یافت نشد."

        if top:
            return (
                f"According to the Parsian Pakhsh Co. (SYNTHETIC) Operational Policy Knowledge Base:\n"
                f"- Primary policy: {top['doc_code']} — {top['title']} (v{top['version']}).\n"
                f"- Excerpt: {top['snippet']}\n"
                f"- All cited policies: [{cite_en}]."
            )
        return "No matching policy documents were found for your role."

    def _render_network_status(
        self,
        lang: str,
        tool_results: Dict[str, Any],
        cite_en: str,
        cite_fa: str,
    ) -> str:
        ov = tool_results.get("get_network_overview", {})
        wh_count = int(ov.get("warehouse_count", 13))
        prod_count = int(ov.get("product_count", 100))
        veh_count = int(ov.get("vehicle_count", 50))
        shortages = int(ov.get("critical_shortage_count", 0))

        if lang == "fa":
            return (
                f"نمای کلی شبکه توزیع شرکت پخش پارسیان (داده‌های مصنوعی):\n"
                f"• تعداد انبارها: {wh_count} مرکز توزیع | کالاها: {prod_count} کد کالا | ناوگان: {veh_count} خودرو.\n"
                f"• تعداد اقلام با کسری بحرانی: {shortages}.\n"
                f"• سیاست‌های مرجع: [{cite_fa}]."
            )

        return (
            f"Parsian Pakhsh Co. (SYNTHETIC) National Distribution Network Overview:\n"
            f"- Warehouses: {wh_count} hubs | Products: {prod_count} SKUs | Fleet: {veh_count} vehicles.\n"
            f"- Active critical shortages: {shortages}.\n"
            f"- Policy citations: [{cite_en}]."
        )

    def is_available(self) -> bool:
        return True

    def metadata(self) -> ProviderMetadata:
        return ProviderMetadata(
            name="mock",
            category="llm",
            is_deterministic_mock=True,
            requires_network=False,
            version="1.0.0",
        )


class OllamaLlmProvider(LlmProvider):
    """
    Sovereign On-Premise Ollama LLM Provider (e.g. qwen2.5:7b).
    ALWAYS uses httpx.AsyncClient(trust_env=False) via SovereignNetworkGuard so host HTTP_PROXY is bypassed.
    Sets is_deterministic_mock=False.
    """

    def __init__(
        self,
        base_url: Optional[str] = None,
        model_name: Optional[str] = None,
        timeout_seconds: float = 45.0,
    ) -> None:
        self.base_url = (base_url or os.environ.get("APP_OLLAMA_BASE_URL", "http://127.0.0.1:11434")).rstrip("/")
        self.model_name = model_name or os.environ.get("APP_LLM_MODEL", "qwen2.5:7b")
        self.timeout_seconds = float(timeout_seconds)
        SovereignNetworkGuard.validate_url(self.base_url)

    async def agenerate(
        self,
        system_prompt: str,
        user_prompt: str,
        temperature: float = 0.1,
        max_tokens: int = 900,
    ) -> Dict[str, Any]:
        SovereignNetworkGuard.validate_url(self.base_url)
        payload = {
            "model": self.model_name,
            "stream": False,
            "options": {
                "temperature": float(temperature),
                "num_predict": int(max_tokens),
            },
            "messages": [
                {"role": "system", "content": system_prompt},
                {"role": "user", "content": user_prompt},
            ],
        }
        async with httpx.AsyncClient(
            base_url=self.base_url,
            timeout=self.timeout_seconds,
            trust_env=False,
        ) as client:
            resp = await client.post("/api/chat", json=payload)
            resp.raise_for_status()
            data = resp.json()
            text = (data.get("message") or {}).get("content", "").strip()
            return {
                "text": text,
                "provider": "ollama",
                "model": self.model_name,
                "is_deterministic_mock": False,
            }

    def generate(
        self,
        system_prompt: str,
        user_prompt: str,
        temperature: float = 0.1,
        max_tokens: int = 900,
    ) -> Dict[str, Any]:
        try:
            loop = asyncio.get_running_loop()
        except RuntimeError:
            loop = None

        if loop and loop.is_running():
            # Safe synchronous fallback with trust_env=False if invoked inside an active event loop
            SovereignNetworkGuard.validate_url(self.base_url)
            payload = {
                "model": self.model_name,
                "stream": False,
                "options": {
                    "temperature": float(temperature),
                    "num_predict": int(max_tokens),
                },
                "messages": [
                    {"role": "system", "content": system_prompt},
                    {"role": "user", "content": user_prompt},
                ],
            }
            with httpx.Client(base_url=self.base_url, timeout=self.timeout_seconds, trust_env=False) as client:
                resp = client.post("/api/chat", json=payload)
                resp.raise_for_status()
                data = resp.json()
                text = (data.get("message") or {}).get("content", "").strip()
                return {
                    "text": text,
                    "provider": "ollama",
                    "model": self.model_name,
                    "is_deterministic_mock": False,
                }
        return asyncio.run(
            self.agenerate(
                system_prompt=system_prompt,
                user_prompt=user_prompt,
                temperature=temperature,
                max_tokens=max_tokens,
            )
        )

    def is_available(self) -> bool:
        try:
            SovereignNetworkGuard.validate_url(self.base_url)
            with httpx.Client(base_url=self.base_url, timeout=2.5, trust_env=False) as client:
                resp = client.get("/api/tags")
                return resp.status_code == 200
        except Exception:
            return False

    def metadata(self) -> ProviderMetadata:
        return ProviderMetadata(
            name="ollama",
            category="llm",
            is_deterministic_mock=False,
            requires_network=False,
            version="1.0.0",
        )


class OpenAiCompatibleLlmProvider(LlmProvider):
    """
    OpenAI-compatible LLM adapter.
    Strictly enforces SovereignNetworkGuard: blocks external hosts when APP_ALLOW_EXTERNAL_NETWORK=false.
    """

    def __init__(
        self,
        base_url: str,
        model_name: str = "gpt-4o-mini",
        api_key: Optional[str] = None,
        timeout_seconds: float = 30.0,
    ) -> None:
        self.base_url = base_url.rstrip("/")
        self.model_name = model_name
        self.api_key = api_key or os.environ.get("OPENAI_API_KEY", "")
        self.timeout_seconds = float(timeout_seconds)
        # Enforce sovereign outbound network guard immediately on construction
        SovereignNetworkGuard.validate_url(self.base_url)

    def generate(
        self,
        system_prompt: str,
        user_prompt: str,
        temperature: float = 0.1,
        max_tokens: int = 900,
    ) -> Dict[str, Any]:
        SovereignNetworkGuard.validate_url(self.base_url)
        headers = {"Content-Type": "application/json"}
        if self.api_key:
            headers["Authorization"] = f"Bearer {self.api_key}"
        payload = {
            "model": self.model_name,
            "temperature": float(temperature),
            "max_tokens": int(max_tokens),
            "messages": [
                {"role": "system", "content": system_prompt},
                {"role": "user", "content": user_prompt},
            ],
        }
        with SovereignNetworkGuard.create_http_client(self.base_url, timeout_seconds=self.timeout_seconds) as client:
            resp = client.post("/v1/chat/completions", headers=headers, json=payload)
            resp.raise_for_status()
            data = resp.json()
            text = data["choices"][0]["message"]["content"].strip()
            return {
                "text": text,
                "provider": "openai_compatible",
                "model": self.model_name,
                "is_deterministic_mock": False,
            }

    def is_available(self) -> bool:
        try:
            SovereignNetworkGuard.validate_url(self.base_url)
            return True
        except Exception:
            return False

    def metadata(self) -> ProviderMetadata:
        return ProviderMetadata(
            name="openai_compatible",
            category="llm",
            is_deterministic_mock=False,
            requires_network=True,
            version="1.0.0",
        )
