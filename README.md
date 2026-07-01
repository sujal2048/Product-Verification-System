# Product Verification System

A warehouse inventory system I built to handle three things: bulk-importing
product data from CSV (at a scale of millions of rows), letting warehouse
operators verify a physical item on the floor in real time, and giving QA a
fast way to audit verification activity over any date range.

In this project PostgreSql is setup locally and Redis,RabbitMq is set up on a Docker Desktop

---

## What this project does

Warehouses need to know that the product in an operator's hand actually
matches what the system thinks it is — right manufacturing date, right expiry
date, before it ships or gets shelved. This system covers the full lifecycle:

1. **Bulk ingest** — an admin uploads a CSV of incoming inventory (one row per
   physical item, identified by a unique Warehouse ID / WID, linked to a
   product type via EAN barcode). The import has to survive files with
   millions of rows without timing out or falling over.
2. **On-the-floor validation** — an operator scans or types a WID (via a
   barcode scanner or manually), optionally snaps a photo of the item, and
   instantly sees what the system has on record for that WID (EAN,
   manufacturing date, expiry date) to compare against the physical label.
   Every scan is logged, whether the WID was found or not.
3. **Compliance reporting** — QA picks a start/end date and gets back every
   verification event in that window, with the ability to export the full
   range as CSV.

Two roles are baked in: **ADMIN** (uploads data, manages users, pulls
reports) and **OPERATOR** (verification only). Role checks are enforced
server-side, not just hidden in the UI.

---

## Tech stack, and why I picked each piece

| Layer | Choice | Why |
|---|---|---|
| Backend | **Java 21 + Spring Boot 3.3** | Mature ecosystem for exactly this kind of transactional, security-gated CRUD + async-processing system; Spring Security + Spring AMQP + Spring Data JPA cover auth, messaging, and persistence without reinventing any of it. |
| Database | **PostgreSQL** | Rock-solid on data integrity (which the brief explicitly calls out — WID uniqueness has to be strictly enforced), and its `COPY` protocol is what makes the millions-of-rows import actually fast. Unlogged tables also give me a free "scratch space" for staging batches without WAL overhead. |
| Async processing | **RabbitMQ** | The upload endpoint can't block an HTTP request for minutes while a huge file processes. RabbitMQ decouples "accept the file" from "process the file," lets the import survive an app restart mid-job (the message just gets redelivered), and lets me scale throughput horizontally by adding more consumers instead of rewriting anything. |
| Caching | **Redis** | WID lookups need to stay fast (sub-millisecond) no matter how big the `products` table gets or how many times the same item gets scanned in a shift. Cache-aside in front of Postgres does that with almost no code. It also backs the live upload-progress counters so the UI can poll cheaply instead of hitting Postgres every second. |
| Frontend | **Plain HTML/CSS/JS** | No build step, no node_modules, nothing to install beyond the JDK — anyone cloning this can open the app in a browser immediately after `mvn spring-boot:run`. For a system this scoped, a JS framework would be overhead, not value. |
| Auth | **Spring Security + JWT** | Stateless auth fits a system that might later be split into multiple app instances behind a load balancer (RabbitMQ-driven workers already assume that model) — no server-side session store to keep in sync. |

---

## How the critical parts actually work

### Bulk CSV import at millions-of-rows scale
This is the part that breaks naive implementations, so here's the actual
pipeline:

1. `POST /api/admin/products/upload` saves the raw file to disk and returns a
   `jobId` immediately — no processing happens on the request thread.
2. A message with that `jobId` is published to a RabbitMQ queue
   (`product.upload.queue`, backed by a dead-letter queue so a crashed
   consumer doesn't silently lose the job).
3. A listener (`UploadJobListener`, concurrency 2–4) picks it up and streams
   the CSV off disk line-by-line — the whole file is never loaded into memory.
4. Rows are validated (required fields present, dates parseable, expiry not
   before manufacturing) and pushed to Postgres in batches of 25,000 using the
   **`COPY` protocol** into an **UNLOGGED staging table** — an order of
   magnitude faster than row-by-row `INSERT`s, and skipping write-ahead
   logging since the staging data is transient anyway.
5. Each batch is then merged into the real `products` table with a single
   set-based `INSERT ... ON CONFLICT (wid) DO UPDATE` — so a WID that already
   exists gets updated instead of the whole job failing, and duplicate WIDs
   *within the same file* resolve to "last row wins" automatically.
6. Rows that fail validation don't kill the job — they're written to a
   companion error CSV the admin can download.
7. Progress (`total/processed/inserted/updated/failed`) is pushed to Redis
   after every batch so the upload page can poll a cheap key instead of
   querying Postgres, and is persisted to the `upload_jobs` table for
   durability once the job finishes.

### Fast validation
`wid` is the primary key of `products`, so Postgres already indexes it. On top
of that, `ProductCacheService` does cache-aside against Redis: first scan of a
WID is a (still-fast) DB hit, every scan after that is served from Redis
directly. Even "WID not found" results get cached briefly, so a mistyped scan
repeated by an impatient operator doesn't hammer the database.

### Fast, accurate reporting
`verification_logs` has an index on `verified_at`, so a date-range query is
an index range scan regardless of table size. The on-screen report is
paginated (never pulls more than one page from Postgres at a time); the "full
range" CSV export uses a server-side cursor (`fetchSize` + a read-only
transaction) so exporting months of activity doesn't try to hold the whole
result set in application memory.

### Photo capture
The validate page uses `<input type="file" accept="image/*"
capture="environment">`, which opens the device camera directly on a phone or
tablet. The photo uploads in the same request as the WID and gets attached to
that verification's audit row, so QA can open it later from the report.

### Managing RabbitMQ
- **Exchange/queue setup** is declared in code (`RabbitMQConfig`), not
  manually in the RabbitMQ UI — so a fresh clone of this repo gets a fully
  working queue topology on first boot, no manual setup.
- **Dead-letter queue**: if a message fails processing repeatedly, it routes
  to `product.upload.dlq` instead of disappearing, so failed jobs are
  inspectable rather than silently lost.
- **Concurrency**: the listener runs 2–4 concurrent consumers
  (`@RabbitListener(concurrency = "2-4")`), so multiple uploads (or multiple
  app instances) can process in parallel without any code changes — just
  point another instance at the same broker.
- **Monitoring**: RabbitMQ ships its own management UI
  (`http://localhost:15672`), which I use to watch queue depth and
  unacked-message counts live while a big import runs — genuinely useful for
  demonstrating the async pipeline is doing real work, not just for debugging.

---

## Project structure

```
src/main/java/product_verification_system/warehouse/
  config/       RabbitMQ, Redis, Security, and schema-init configuration
  controller/   REST endpoints (auth, upload, validate, reports, admin)
  entity/       JPA entities (Product, VerificationLog, UploadJob, AppUser)
  repository/   Spring Data repositories
  service/      Business logic — CsvProcessingService is the core import engine
  listener/     RabbitMQ consumer
  security/     JWT issuing/validation, Spring Security wiring
  dto/          Request/response records
src/main/resources/
  application.properties   all config (DB, RabbitMQ, Redis, JWT, storage path)
  static/                  the frontend (login, upload, validate, report pages)
```

---

## Setup and Deployment Instructions

### Prerequisites
- Java 21 JDK (Spring Boot 3.3 does **not** run on newer JDKs like 24/25 —
  install Java 21 specifically, e.g. [Eclipse Temurin
  21](https://adoptium.net/temurin/releases/?version=21), even if you have a
  newer JDK installed for other projects).
- PostgreSQL (any recent version) — install natively or run in a container.
- Docker (recommended, for RabbitMQ + Redis, and for containerized deployment).

---

### Part A — Local development environment

#### 1. Clone and configure
```bash
git clone <your-fork-url>
cd product-verification-system
```

Open `src/main/resources/application.properties` and change these values to
match your own environment before running anything:

```properties
# --- change these ---
spring.datasource.url=jdbc:postgresql://localhost:5432/warehouse_db
spring.datasource.username=postgres
spring.datasource.password=CHANGE_ME              # your Postgres password

app.jwt.secret=CHANGE_THIS_TO_A_LONG_RANDOM_SECRET # any long random string, 256+ bits

app.storage.base-dir=./uploads                     # or an absolute path outside the repo
```
Everything else (RabbitMQ/Redis host/port, server port, batch sizes) is set
to sane local defaults and doesn't need changes for local development.

#### 2. Create the database
```bash
psql -U postgres -h localhost -c "CREATE DATABASE warehouse_db;"
```
No manual table creation needed — the app creates its schema automatically
on first boot (Hibernate `ddl-auto=update` + a startup script for the staging
table), and seeds two default accounts the very first time it starts:

| username | password | role |
|---|---|---|
| `admin` | `Admin@123` | ADMIN |
| `operator1` | `Operator@123` | OPERATOR |

**Change both passwords immediately if you deploy this anywhere beyond your
own machine.**

#### 3. Start RabbitMQ + Redis
```bash
docker compose up -d
```
(`docker-compose.yml` is included at the repo root — it does **not** start
Postgres. Point `spring.datasource.url` at wherever that lives.)

No Docker? Install RabbitMQ and Redis natively instead and make sure they're
listening on `localhost:5672` and `localhost:6379` respectively (or update
`application.properties` to match wherever they're running).

#### 4. Build and run
```bash
./mvnw clean package -DskipTests
./mvnw spring-boot:run
```
Then open **http://localhost:8080**.

#### 5. Try it out
1. Log in as `admin`.
2. **Bulk Upload** → upload a CSV with columns `WID, EAN,
   Manufacturing_Date, Expiry_Date` (a sample csv file warehouse1.csv is in the directory).
3. Log out, log in as `operator1` → **Validate** → type/scan a WID from your
   file, optionally attach a photo, hit Verify.
4. Log back in as `admin` → **Reports** → pick a date range → view or export
   the verification activity.

---

### Key endpoints
| Method | Path | Role |
|---|---|---|
| `POST /api/auth/login` | public |
| `POST /api/admin/users` | ADMIN |
| `POST /api/admin/products/upload` | ADMIN |
| `GET /api/admin/products/upload/{jobId}/status` | ADMIN |
| `GET /api/admin/products/upload/{jobId}/errors` | ADMIN |
| `POST /api/validate` | ADMIN / OPERATOR |
| `GET /api/reports/verifications` | ADMIN |
| `GET /api/reports/verifications/export` | ADMIN |

