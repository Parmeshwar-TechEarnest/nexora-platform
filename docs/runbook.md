# Live stack runbook

Use this document to start, stop, and check the rehearsal stack on one Windows machine. Day-to-day development uses **https://localhost:5173**. A customer-style check uses one HTTPS hostname such as **https://platform.local:8443**, where the built web files and `/api` share that host. The API still listens on port 8080 over HTTP on the same machine; the edge proxies `/api`. The live profile marks the session cookie **Secure**, so the browser keeps the session only when you open the site with HTTPS.

## What must be running

| Piece | Port | Role |
| --- | --- | --- |
| PostgreSQL (durable cluster) | 5433 | Holds every company on this machine |
| API (`live` profile) | 8080 | Serves `/api` |
| Web app (`npm run dev`, HTTPS) | 5173 | Screens and the proxy for local work |
| Customer HTTPS edge (optional) | 8443 | Built web app + `/api` on one hostname |

Leave the Windows PostgreSQL service on port 5432 alone. This product uses the durable cluster on **5433**.

## Environment for a live API

Set these in the shell before you start the API:

| Variable | Purpose |
| --- | --- |
| `PLATFORM_DB_USER` | Database login name |
| `PLATFORM_DB_PASSWORD` | Database password |
| `PLATFORM_OPERATOR_PASSWORD` | Password used when the operator account is created the first time |
| `PLATFORM_DB_PORT` | Database port (`5433` on this machine) |
| `PLATFORM_DB_NAME` | Database name (default `platform`; use a spare name for a restore drill) |
| `PLATFORM_SEED_REHEARSAL` | Set to `true` only when you want the demo company (`abc` / `admin`). Leave unset for a clean customer start |
| `PLATFORM_PUBLIC_HOST` | Hostname for the customer HTTPS edge (default `platform.local`) |
| `PLATFORM_PUBLIC_PORT` | Port for that edge (default `8443`) |
| `PLATFORM_REQUEST_LOG` | Path for the structured API request log file (default `logs/platform-request.log` under the API working directory) |

On this rehearsal machine the durable database account and the operator password that already exists are the ones you have been using for local work. The seeder creates the operator only when that person is missing; it leaves an existing operator password unchanged.

If any of `PLATFORM_DB_USER`, `PLATFORM_DB_PASSWORD`, or `PLATFORM_OPERATOR_PASSWORD` is missing or blank, the API prints one line per gap and exits with code 1:

- `Set PLATFORM_DB_USER before starting the live API`
- `Set PLATFORM_DB_PASSWORD before starting the live API`
- `Set PLATFORM_OPERATOR_PASSWORD before starting the live API`

## Database

Data directory on this machine:

`C:\Users\ParmeshwarSuryawansh\platform-live-pg`

PostgreSQL 16 tools:

`C:\Program Files\PostgreSQL\16\bin`

### Start

```powershell
& "C:\Program Files\PostgreSQL\16\bin\pg_ctl.exe" start -D "C:\Users\ParmeshwarSuryawansh\platform-live-pg" -l "C:\Users\ParmeshwarSuryawansh\platform-live-pg\server.log" -w
```

### Stop

```powershell
& "C:\Program Files\PostgreSQL\16\bin\pg_ctl.exe" stop -D "C:\Users\ParmeshwarSuryawansh\platform-live-pg" -m fast -w
```

### Check the port

```powershell
netstat -ano | findstr ":5433"
```

A listening line on `5433` means the cluster is up.

### Connection refused

Start the durable cluster with the command above, then retry the API. Confirm the listener is on **5433**, and that `PLATFORM_DB_PORT` is `5433`.

## API

Working directory: the `backend` folder of this repository.

Optional heap limit for a smaller machine:

```powershell
$env:_JAVA_OPTIONS = "-Xmx512m"
```

### Start

```powershell
$env:PLATFORM_DB_USER = "…"
$env:PLATFORM_DB_PASSWORD = "…"
$env:PLATFORM_OPERATOR_PASSWORD = "…"
$env:PLATFORM_DB_PORT = "5433"
mvn -q spring-boot:run "-Dspring-boot.run.profiles=live"
```

Wait until the log shows `Started PlatformApplication`. Flyway applies any new migration files before the app finishes starting. The live session cookie is Secure, HttpOnly, and SameSite=Lax.

### Stop

Find the Java process whose command line includes `com.platform.PlatformApplication`, then end only that process:

```powershell
netstat -ano | findstr ":8080"
```

Confirm the PID with:

```powershell
(Get-CimInstance Win32_Process -Filter "ProcessId=<pid>").CommandLine
```

Then:

```powershell
taskkill /PID <pid> /F
```

The Maven parent process may then exit with code 1. That means the child API was replaced.

### Restart after a code change

Stop the API as above, then start it again from `backend` with the same environment variables. The process that was already running keeps the previous build until you restart it.

## Web app (HTTPS)

Working directory: the `frontend` folder of this repository.

Vite serves HTTPS with a local development certificate (`@vitejs/plugin-basic-ssl`). The browser may ask you to trust that certificate the first time.

### Start

```powershell
npm run dev
```

The app listens on https://localhost:5173/.

### Stop

End the Node process that listens on port 5173 (the `npm run dev` / Vite process).

### Customer hostname (one HTTPS host)

Use this when you want the product on a hostname instead of only `localhost`. Default host: `platform.local`. Override with `PLATFORM_PUBLIC_HOST` and `PLATFORM_PUBLIC_PORT` (default `8443`).

1. Start the live API on port 8080 as usual.
2. From the repository root:

```powershell
powershell -NoProfile -File .\scripts\start-customer-https.ps1
```

That script creates a local certificate under `platform-certs/`, builds the web app when `frontend/dist` is missing, and serves HTTPS with `/api` proxied to the API.

3. For a browser, add a hosts line (Administrator once):

```text
127.0.0.1  platform.local
```

4. Open **https://platform.local:8443**. Trust the local certificate when the browser asks. Sign in; the Secure session cookie stays on that host.

5. Health without editing hosts:

```powershell
curl.exe -k --resolve platform.local:8443:127.0.0.1 https://platform.local:8443/api/health
```

On a real customer machine, replace the local certificate with the host’s certificate (or terminate TLS in a reverse proxy in front of the same built files and API). Keep the live profile’s Secure session cookie. Per-region encryption keys stay later.

## Health

With the web app and the API both up:

```powershell
# PowerShell may need to accept the local development certificate once.
Invoke-RestMethod https://localhost:5173/api/health
```

Expected body:

```json
{"status":"up","failedRequests":0}
```

`failedRequests` is a running count of API responses with status 400 or higher since the process started. Health itself is not counted. Each other `/api` call also writes one structured log line (`type=request`) with `trace_id`, `tenant_id`, `user_id`, method, path, status, and duration.

Those request lines go to the process console and to a local NDJSON file so they are available outside the JVM. Default path: `logs/platform-request.log` relative to the API working directory (usually `backend/` when you start with Maven). Override with `PLATFORM_REQUEST_LOG`. The file rolls at about 10 MB, keeps about 14 days, and caps total size around 200 MB. Lines are the JSON only (no request bodies). A host agent can tail this file; full remote aggregation stays later.

```powershell
# After a failed call such as GET /api/tables without a session:
Get-Content .\logs\platform-request.log -Tail 5
```

Calling `/api/health` through the HTTPS proxy proves both the web app and the API are reachable.

### Operator API metrics

After operator sign-in, `GET /api/operator/metrics` returns in-process counts since the API started: `requestCount`, `failedRequests`, `averageDurationMs`, and `maxDurationMs`. Health is not counted. The Instance Manager page shows the same numbers. No Prometheus or dashboard product.

```powershell
$session = New-Object Microsoft.PowerShell.Commands.WebRequestSession
Invoke-RestMethod -Method Post -Uri https://localhost:5173/api/operator/login -WebSession $session -ContentType "application/json" -Body '{"username":"operator","password":"…"}'
Invoke-RestMethod -Uri https://localhost:5173/api/operator/metrics -WebSession $session
```

## Migration version (Flyway)

Schema scripts live under:

`backend/src/main/resources/db/migration`

The file name `V26__….sql` means version **26**. The live database stores the applied versions in the table `flyway_schema_history`.

Read the highest applied version (password prompts, or pass it with the client you use):

```powershell
& "C:\Program Files\PostgreSQL\16\bin\psql.exe" -h localhost -p 5433 -U platform -d platform -c "SELECT version, description, success FROM flyway_schema_history ORDER BY installed_rank;"
```

After a successful live start, the highest successful version matches the newest `V*.sql` file that shipped with that build.

## Sign-in smoke check

| Screen | URL | Who |
| --- | --- | --- |
| Operator | https://localhost:5173/operator/login | Operator user from seed (`operator` on first create) |
| Company | https://localhost:5173/login | Instance slug plus that company’s person |

Use the passwords that belong to this database. Changing a rehearsal person’s password permanently locks the accounts used in later checks; restore them after a test. Open the site with **https** so the Secure session cookie is kept.

## Clean production database

A live start with **`PLATFORM_SEED_REHEARSAL` unset** (or `false`) creates **only the operator**. No demo company, no `abc` / `admin` people.

Developer and Maven test runs keep `platform.seed.rehearsal: true` in `application.yml`, so the demo company still appears there.

To load the demo company on a live database on purpose:

```powershell
$env:PLATFORM_SEED_REHEARSAL = "true"
```

Prove a clean start on a **spare** database name so the durable `platform` database stays untouched:

```powershell
& "C:\Program Files\PostgreSQL\16\bin\createdb.exe" -h localhost -p 5433 -U platform platform_clean
$env:PLATFORM_DB_NAME = "platform_clean"
# leave PLATFORM_SEED_REHEARSAL unset
mvn -q spring-boot:run "-Dspring-boot.run.profiles=live" "-Dspring-boot.run.arguments=--server.port=18081"
```

Operator sign-in works. The instance list is empty until the operator registers a customer. Drop `platform_clean` when the check is finished.

## Backup and restore drill

Backups are written under `C:\Users\ParmeshwarSuryawansh\platform-backups`. That folder stays **outside** the database data directory `C:\Users\ParmeshwarSuryawansh\platform-live-pg`.

Scripts live in the repository under `scripts/`.

### Take a backup

```powershell
$env:PLATFORM_DB_USER = "…"
$env:PLATFORM_DB_PASSWORD = "…"
$env:PLATFORM_DB_PORT = "5433"
$env:PLATFORM_DB_NAME = "platform"
powershell -NoProfile -File .\scripts\backup-platform.ps1
```

The script prints a `platform-yyyyMMdd-HHmmss.dump` path.

### Schedule a daily backup

```powershell
powershell -NoProfile -File .\scripts\register-backup-task.ps1
```

That creates Windows task **PlatformDatabaseBackup** at 02:15 and a local env file at `C:\Users\ParmeshwarSuryawansh\platform-backups\backup-env.ps1`. Set the database password in that env file. The env file stays outside the repository.

### Restore onto a spare database

This creates or replaces `platform_spare` on the same host. The live `platform` database stays untouched.

```powershell
$env:PLATFORM_DB_USER = "…"
$env:PLATFORM_DB_PASSWORD = "…"
$env:PLATFORM_DB_PORT = "5433"
powershell -NoProfile -File .\scripts\restore-platform-spare.ps1 -DumpFile "C:\Users\ParmeshwarSuryawansh\platform-backups\platform-….dump"
```

### Sign in against the spare copy

Leave the usual API on port 8080 pointed at `platform`. Start a second API on a free port (for example **18081**) for the drill:

```powershell
$env:PLATFORM_DB_USER = "…"
$env:PLATFORM_DB_PASSWORD = "…"
$env:PLATFORM_OPERATOR_PASSWORD = "…"
$env:PLATFORM_DB_PORT = "5433"
$env:PLATFORM_DB_NAME = "platform_spare"
$env:_JAVA_OPTIONS = "-Xmx512m"
mvn -q spring-boot:run "-Dspring-boot.run.profiles=live" "-Dspring-boot.run.arguments=--server.port=18081"
```

Then:

```powershell
curl.exe -s http://localhost:18081/api/health
curl.exe -s -H "Content-Type: application/json" --data "{\"username\":\"operator\",\"password\":\"…\"}" http://localhost:18081/api/operator/login
```

Confirm a known company or record is present (for example an operator instance list after sign-in). Stop the spare API when the drill is finished. Drop `platform_spare` when you no longer need it:

```powershell
& "C:\Program Files\PostgreSQL\16\bin\dropdb.exe" -h localhost -p 5433 -U platform platform_spare
```

## Recover from common failures

| Symptom | What to do |
| --- | --- |
| API exits immediately naming `PLATFORM_*` | Set the three required variables and start again |
| API fails to open the database | Start the durable cluster on 5433; set `PLATFORM_DB_PORT=5433`; confirm user and password |
| Health fails while Vite is up | Confirm port 8080 is the PlatformApplication process; restart the API |
| Port 8080 already in use | Stop the previous PlatformApplication PID, then start once |
| Sign-in works once then the session is gone | Open https://localhost:5173 (HTTP drops a Secure cookie) |
| Browser warns about the certificate | Continue for the local development certificate, or trust it in the OS store |
| Out of memory during Maven | Set `_JAVA_OPTIONS=-Xmx512m`; run one heavy Maven job at a time |

## Order that works

1. Start the durable database on 5433.
2. Set the four environment variables.
3. Start the API from `backend` with profile `live`.
4. Start the web app from `frontend` (`npm run dev`).
5. Call health through https://localhost:5173/api/health.
6. Sign in at the operator or company login page over HTTPS.
