# DriveHub Java migration and release checklist

[Live catalog](https://pw-dealership.vercel.app/) · [Deployment checklist](DEPLOYMENT_PLAN.md) · [Decision journal](decisions.md)

## Repository cutover completed on 13 December 2026

The single service lives in backend/. Maven builds an executable Java 21 Spring Boot JAR. The deployment configuration uses `backend/Dockerfile`. The live Render service is `pw-dealership`. The React client keeps its API contract. Spring Boot initializes a file-backed SQLite database. See the [decision journal](decisions.md) for the implementation history.

- [x] Consolidate source, Maven wrapper, demo data, API documentation and tests under backend/.
- [x] Remove redundant runtimes, dependency files, environments and comparison scripts.
- [x] Configure one deployment manifest with externally managed signing and database settings.
- [x] Verify a clean package against a temporary SQLite database. The catalog release passed 17 Java checks and 21 frontend tests.
- [x] Run the built React client against the executable JAR in Chrome. Login, reload, checkout, history and admin restock passed.
- [x] Verify the [live inventory response](https://pw-dealership.onrender.com/api/vehicles) and catalog after the URL and initialization fix. The browser displayed all 50 original listings.

## Data transfer checklist

Set SEED_INVENTORY=false before starting with an empty file for data transfer. No existing customer records have been moved. When replacing an existing database with populated tables, rehearse these steps using a private export before switching traffic.

1. Back up the source, confirm a restore and pause writes for the final export. Use a separate target file created with the [SQLite schema](backend/src/main/resources/schema.sql).
2. Import users, vehicles and purchase_history in that order with foreign keys enabled. Preserve explicit IDs, bcrypt hashes, roles, buyer fields, notes and null vehicle links. Convert UTC timestamps to ISO text ending in Z, and convert decimal USD unit prices to integer cents for price_cents and price_at_purchase_cents.
3. Reconcile row counts, per-vehicle stock, historical prices and receipt totals. Check PRAGMA foreign_key_check and PRAGMA integrity_check. Verify authentication, role checks and purchase history with the existing signing key.
4. Keep a consistent backup and point SQLITE_PATH to the verified file on the persistent disk. Never activate the demo profile against customer data.

## Deployment checks still open

Use the [deployment requirements](README.md#deploy) for Render or self-hosted Docker Compose. Keep the same persistent volume across releases.

- [ ] Build the image with Docker and run it against an isolated staging database. Check /healthz, inventory and documentation.
- [ ] Verify disk permissions for container UID 10001, backup and restore, record IDs and purchase history before changing routing.
- [ ] Confirm the existing signing key, database connection, API hostname and frontend build settings. Verify existing accounts and sessions in staging.
- [ ] Measure latency, connections and stock consistency under representative traffic. Rehearse rollback with an immutable release artifact.
- [ ] Drain writes, deploy one Java service, smoke-test customer and admin workflows and monitor errors. If rollback is needed, preserve orders already committed to the database.

A push to `main` can trigger deployments. Check the selected Git revision in both hosting dashboards. See [local setup](README.md#start-locally) and [frontend checks](frontend/README.md#checks).
