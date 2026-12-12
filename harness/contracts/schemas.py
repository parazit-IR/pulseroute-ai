"""Contracts and schema validation utilities for the PulseRoute AI Engineering Harness."""
from __future__ import annotations

from dataclasses import dataclass, field, asdict
from typing import Any, Dict, List, Optional


@dataclass
class ToolExecutionResult:
    tool: str
    command: str
    returncode: int
    status: str  # SUCCESS | FAILED | TIMEOUT | BLOCKED
    duration_ms: int
    stdout: str
    stderr: str
    timestamp: str
    error_category: Optional[str] = None

    def to_dict(self) -> Dict[str, Any]:
        return asdict(self)


@dataclass
class CapabilityReport:
    timestamp: str
    platform_info: str
    cpu_count: int
    memory_total_mb: int
    memory_available_mb: int
    disk_free_gb: float
    tools: Dict[str, Dict[str, Any]] = field(default_factory=dict)
    services: Dict[str, Dict[str, Any]] = field(default_factory=dict)

    def to_dict(self) -> Dict[str, Any]:
        return asdict(self)


class SchemaValidationError(ValueError):
    """Raised when persistent state or contract JSON violates its schema."""


def _matches_type(value: Any, expected: str) -> bool:
    if expected == "object":
        return isinstance(value, dict)
    if expected == "array":
        return isinstance(value, list)
    if expected == "string":
        return isinstance(value, str)
    if expected == "boolean":
        return isinstance(value, bool)
    if expected == "integer":
        return isinstance(value, int) and not isinstance(value, bool)
    if expected == "number":
        return isinstance(value, (int, float)) and not isinstance(value, bool)
    if expected == "null":
        return value is None
    return True


def validate_against_schema(data: Any, schema: Dict[str, Any], path: str = "$") -> None:
    """Validate JSON-compatible Python data against a Draft 2020-12 subset schema."""
    expected_type = schema.get("type")
    if expected_type is not None:
        allowed_types = expected_type if isinstance(expected_type, list) else [expected_type]
        if not any(_matches_type(data, t) for t in allowed_types):
            raise SchemaValidationError(
                f"{path}: expected type {allowed_types}, got {type(data).__name__}"
            )

    if "enum" in schema and data not in schema["enum"]:
        raise SchemaValidationError(f"{path}: value {data!r} not in enum {schema['enum']}")

    if isinstance(data, str) and "minLength" in schema:
        if len(data) < schema["minLength"]:
            raise SchemaValidationError(
                f"{path}: string length {len(data)} < minLength {schema['minLength']}"
            )

    if isinstance(data, (int, float)) and not isinstance(data, bool) and "minimum" in schema:
        if data < schema["minimum"]:
            raise SchemaValidationError(f"{path}: value {data} < minimum {schema['minimum']}")

    if isinstance(data, dict):
        for req in schema.get("required", []):
            if req not in data:
                raise SchemaValidationError(f"{path}: missing required key {req!r}")
        props = schema.get("properties", {})
        for key, val in data.items():
            if key in props:
                validate_against_schema(val, props[key], f"{path}.{key}")

    if isinstance(data, list) and "items" in schema:
        item_schema = schema["items"]
        for idx, item in enumerate(data):
            validate_against_schema(item, item_schema, f"{path}[{idx}]")
