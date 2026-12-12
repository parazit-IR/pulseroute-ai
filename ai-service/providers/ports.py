"""Vendor-independent Hexagonal Provider Ports for the PulseRoute AI Python Engine."""
from __future__ import annotations

from abc import ABC, abstractmethod
from datetime import datetime
from typing import Any, Dict, List, Optional


class ProviderMetadata:
    def __init__(
        self,
        name: str,
        category: str,
        is_deterministic_mock: bool = False,
        requires_network: bool = False,
        version: str = "1.0.0",
    ) -> None:
        self.name = name
        self.category = category
        self.is_deterministic_mock = is_deterministic_mock
        self.requires_network = requires_network
        self.version = version

    def to_dict(self) -> Dict[str, Any]:
        return {
            "name": self.name,
            "category": self.category,
            "is_deterministic_mock": self.is_deterministic_mock,
            "requires_network": self.requires_network,
            "version": self.version,
        }


class ClockProvider(ABC):
    @abstractmethod
    def now(self) -> datetime: ...

    @abstractmethod
    def advance_hours(self, hours: float) -> datetime: ...

    @abstractmethod
    def metadata(self) -> ProviderMetadata: ...


class LlmProvider(ABC):
    @abstractmethod
    def generate(
        self,
        system_prompt: str,
        user_prompt: str,
        temperature: float = 0.1,
        max_tokens: int = 900,
    ) -> Dict[str, Any]: ...

    @abstractmethod
    def is_available(self) -> bool: ...

    @abstractmethod
    def metadata(self) -> ProviderMetadata: ...


class EmbeddingProvider(ABC):
    @property
    @abstractmethod
    def dimension(self) -> int: ...

    @abstractmethod
    def embed_texts(self, texts: List[str]) -> List[List[float]]: ...

    @abstractmethod
    def metadata(self) -> ProviderMetadata: ...


class VectorStoreProvider(ABC):
    @abstractmethod
    def upsert_chunks(self, doc_code: str, chunks: List[Dict[str, Any]]) -> int: ...

    @abstractmethod
    def search(
        self,
        query_embedding: List[float],
        user_role: str,
        top_k: int = 4,
    ) -> List[Dict[str, Any]]: ...

    @abstractmethod
    def clear_all(self) -> None: ...

    @abstractmethod
    def metadata(self) -> ProviderMetadata: ...


class ForecastProvider(ABC):
    @abstractmethod
    def train_and_evaluate(self, sales_records: List[Dict[str, Any]], seed: int = 42) -> Dict[str, Any]: ...

    @abstractmethod
    def predict(
        self,
        warehouse_codes: List[str],
        product_skus: List[str],
        horizons_days: List[int],
        reference_date: str,
        demand_multiplier: float = 1.0,
    ) -> Dict[str, Any]: ...

    @abstractmethod
    def metadata(self) -> ProviderMetadata: ...


class AnomalyDetectionProvider(ABC):
    @abstractmethod
    def detect(self, shipment_records: List[Dict[str, Any]]) -> List[Dict[str, Any]]: ...

    @abstractmethod
    def metadata(self) -> ProviderMetadata: ...


class OptimizationProvider(ABC):
    @abstractmethod
    def optimize_redistribution(self, request: Dict[str, Any]) -> Dict[str, Any]: ...

    @abstractmethod
    def optimize_routes(self, request: Dict[str, Any]) -> Dict[str, Any]: ...

    @abstractmethod
    def metadata(self) -> ProviderMetadata: ...
