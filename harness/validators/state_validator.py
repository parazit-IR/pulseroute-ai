"""State and contract validators for persistent mission artifacts."""
from __future__ import annotations

import json
from pathlib import Path
from typing import Any, Dict

from harness.contracts.schemas import validate_against_schema


class StateValidator:
    def __init__(self, workspace_root: Path) -> None:
        self.workspace_root = workspace_root
        self.schema_dir = workspace_root / ".mission" / "schemas"

    def load_schema(self, name: str) -> Dict[str, Any]:
        schema_path = self.schema_dir / f"{name}.schema.json"
        with schema_path.open("r", encoding="utf-8") as fh:
            return json.load(fh)

    def validate_state(self, data: Dict[str, Any]) -> None:
        validate_against_schema(data, self.load_schema("state"), "$.state")

    def validate_backlog(self, data: Dict[str, Any]) -> None:
        validate_against_schema(data, self.load_schema("backlog"), "$.backlog")

    def validate_checkpoint(self, data: Dict[str, Any]) -> None:
        validate_against_schema(data, self.load_schema("checkpoint"), "$.checkpoint")

    def validate_all_files(self) -> Dict[str, bool]:
        mission_dir = self.workspace_root / ".mission"
        results: Dict[str, bool] = {}
        mapping = {
            "STATE.json": self.validate_state,
            "BACKLOG.json": self.validate_backlog,
            "CHECKPOINT.json": self.validate_checkpoint,
        }
        for filename, fn in mapping.items():
            fpath = mission_dir / filename
            with fpath.open("r", encoding="utf-8") as fh:
                payload = json.load(fh)
            fn(payload)
            results[filename] = True
        return results
