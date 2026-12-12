# PulseRoute AI Engineering Harness

The local engineering harness (`harness/`) provides zero-dependency (Python 3.12 stdlib)
operational tooling for autonomous mission execution, recovery, validation, and security scanning.

## Capabilities

- **Dynamic Capability Detection** (`harness/capabilities/detector.py`): Probes installed compilers, runtimes, daemons, CPU/RAM/Disk, and persists `harness/reports/capabilities.json`.
- **Atomic & Schema-Validated State** (`harness/tools/state_manager.py`): Performs `fsync` + `os.replace` atomic writes validated against `.mission/schemas/*.schema.json` and implements the 7-step startup reconciliation sequence.
- **Official Antigravity CLI Supervisor** (`harness/tools/mission_supervisor.py`): Supervises `agy` (`v1.5.27`) non-interactive sessions (`--print`, `--resume`, `--output-format json`), inspects quota via `agy usage --json`, enforces `flock` mutual exclusion, respects exact `reset_time` or bounded exponential backoff, and separates quota exhaustion from auth/config/network/permission failures.
- **Workspace Boundary & Secret Redaction** (`harness/adapters/command_adapter.py`): Restricts execution to authorized workspace directories and redacts sensitive tokens before logging.
- **Service Health & Database Inspection** (`harness/adapters/service_health_adapter.py`, `db_adapter.py`): Checks Spring Boot, FastAPI, React, PostgreSQL (`pgvector`), Redis, Ollama, Prometheus, and Grafana without proxy interference on `127.0.0.1`.
- **Security Scanning** (`harness/adapters/security_scanner.py`): Scans source files for secrets, forbidden binary/key artifacts, and verifies `APP_ALLOW_EXTERNAL_NETWORK=false`.
- **Executable Workflows** (`harness/workflows/runner.py`): Runs and logs all 20 mission lifecycle workflows.

## CLI Usage

```bash
python3 -m harness.cli status
python3 -m harness.cli capabilities
python3 -m harness.cli reconcile
python3 -m harness.cli health
python3 -m harness.cli security-scan
python3 -m harness.cli workflow list
python3 -m harness.cli workflow run --name bootstrap
python3 -m harness.cli checkpoint --id CP-001 --phase PHASE_0 --summary "Bootstrap verified"
```
