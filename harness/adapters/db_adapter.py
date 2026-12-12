"""Database inspection adapter for PostgreSQL schema, migrations, and pgvector checks."""
from __future__ import annotations

from pathlib import Path
from typing import Any, Dict

from harness.adapters.command_adapter import CommandAdapter


class DatabaseAdapter:
    def __init__(self, workspace_root: Path) -> None:
        self.workspace_root = workspace_root
        self.cmd = CommandAdapter(workspace_root)

    def query(
        self,
        sql: str,
        host: str = "127.0.0.1",
        port: int = 5432,
        dbname: str = "pulseroute",
        user: str = "pulseroute",
        password: str = "pulseroute_local_dev",
    ) -> Dict[str, Any]:
        res = self.cmd.run(
            [
                "psql",
                "-h",
                host,
                "-p",
                str(port),
                "-U",
                user,
                "-d",
                dbname,
                "-t",
                "-A",
                "-c",
                sql,
            ],
            extra_env={"PGPASSWORD": password},
            timeout_seconds=15,
        )
        return {
            "success": res.returncode == 0,
            "rows": [ln for ln in res.stdout.splitlines() if ln.strip()],
            "error": res.stderr.strip() if res.returncode != 0 else None,
        }

    def inspect_migrations_and_extensions(self, **conn_kwargs: Any) -> Dict[str, Any]:
        ext = self.query("SELECT extname, extversion FROM pg_extension;", **conn_kwargs)
        tables = self.query(
            "SELECT tablename FROM pg_tables WHERE schemaname = 'public' ORDER BY tablename;",
            **conn_kwargs,
        )
        flyway = self.query(
            "SELECT version, description, success FROM flyway_schema_history ORDER BY installed_rank;",
            **conn_kwargs,
        )
        return {
            "extensions": ext,
            "tables": tables,
            "flyway_history": flyway,
        }
