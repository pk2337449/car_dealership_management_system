# DriveHub deployment plan

[Live catalog](https://pw-dealership.vercel.app/) · [API health](https://pw-dealership.onrender.com/healthz) · [Vehicle API](https://pw-dealership.onrender.com/api/vehicles) · [Swagger UI](https://pw-dealership.onrender.com/docs)

**The catalog is live.** Vercel serves the frontend and the Render service `pw-dealership` serves the API. Before accepting real orders, confirm persistent storage, private admin access and a successful restore. The last observed service was on Render’s free tier. A new SQLite file can restore the original listings while losing customer accounts, stock changes and orders.

The [Blueprint](render.yaml) specifies a service named `srs-dealership-backend` in Singapore and a 1 GB disk at `/var/data`. The live service has a different name. Confirm the target service and mounted disk in Render before applying the Blueprint. Render requires paid compute for a persistent disk. Only the running instance can access that disk. Schedule a short maintenance window because disk-backed redeploys interrupt service. Review costs before provisioning. See [Render persistent disks](https://render.com/docs/disks).

## 1. Prepare a release candidate

- [ ] Compare the deployed commit in both dashboards with the intended revision on `main`. Record the current backend URL, frontend domain, release IDs and database location. Keep the current service available until the new installation passes staging. Review automatic deploy settings before pushing changes.
- [ ] Decide whether this is a fresh catalog or a transfer of real records. The local backend/drivehub.db is ignored by Git. The image includes schema.sql and vehicles.json. Starting normally initializes missing tables and seeds a fresh catalog. Never enable the demo profile in production.
- [ ] **Fresh catalog** — Confirm the 50 listings and 280 stock units in vehicles.json are intended for publication. CatalogInitializer imports these automatically without creating users. Provision a private owner account separately before enabling admin operations. Public signup creates customers only.
- [ ] **Existing records** — Set SEED_INVENTORY=false before startup. Follow the [data transfer checklist](MIGRATION_PLAN.md#data-transfer-checklist) with a private backup. Reconcile customer IDs, roles, receipt counts, historical amounts and stock against the source. Validate owner access. Keep private databases out of Git and container images.
- [ ] Replace the wildcard origin policy in Application.java with the approved frontend origins for each environment. Keep local development origins separate. Confirm the final frontend domain before building.
- [ ] Test the reviewed revision, record its commit ID and build the actual container. Use JDK 21 and Node 22.

```sh
(cd backend && ./mvnw clean verify)
(cd frontend && npm ci && npm run lint && npm test && npm run build)
docker build -t drivehub-api:release ./backend
```

**Pass condition** — No failed or skipped checks, the image builds and the selected initialization method has been tested twice against disposable storage without duplicate rows.

## 2. Rehearse on staging

Use isolated staging data and a separate signing key. For a low-cost rehearsal, use [Docker Compose](compose.yaml) on a separate host with its own volume and the [setup instructions](README.md#self-hosted-docker-compose). Rehearse the Render disk permissions before real customer traffic.

- [ ] Run the image against a new volume, initialize the approved inventory, then restart normally with initialization disabled. Confirm the owner can log in and the demo accounts are absent.
- [ ] Register a customer, buy two units, verify the receipt and reduced stock, and restock one unit as admin. Confirm a second customer cannot see the first receipt.
- [ ] Record the order ID and quantity. Replace the container using the same volume. Sign in again and verify both values. Test simultaneous checkout of the last unit. Expect exactly one success.
- [ ] Make a consistent SQLite backup using the online backup API or a compatible backup tool. Store it off the disk. Restore to a separate file and start an isolated instance. Require PRAGMA integrity_check to return ok and PRAGMA foreign_key_check to return no rows. Confirm login, inventory and history.
- [ ] Agree on acceptable response time, peak write traffic and downtime. Test the expected load and check for database lock errors. Do not scale this deployment to multiple writers.

## 3. Configure the Render backend

Use [render.yaml](render.yaml) from the reviewed GitHub revision. For an existing service, compare its actual runtime, domain and disk against the proposed configuration before applying the Blueprint. Avoid attaching two independent services to the same production workflow.

| Setting | Value |
|---|---|
| Runtime and region | Docker, Singapore |
| Dockerfile and build context | ./backend/Dockerfile and ./backend |
| Instances | 1 |
| Disk | drivehub-data, 1 GB at /var/data, writable by UID 10001 |
| SQLITE_PATH | /var/data/drivehub.db |
| SECRET_KEY | Private HS256 key of at least 32 bytes. Preserve the existing key when retaining sessions. |
| ALGORITHM and ACCESS_TOKEN_EXPIRE_MINUTES | HS256 and 60 |
| Health check | /healthz |

For a new service generate the key once with `openssl rand -hex 32` and store it in Render. The disk must be available when initializing the database. Build and pre-deploy jobs cannot access it. See [Render disk limitations](https://render.com/docs/disks#limitations-and-considerations).

Run these read-only checks against the live API. For staging, substitute the staging origin.

```sh
API_ORIGIN=https://pw-dealership.onrender.com
curl -fsS "$API_ORIGIN/healthz"
curl -fsS "$API_ORIGIN/api/vehicles"
```

Both requests must return 200. Check the catalog contents because the health route alone does not query SQLite. Confirm the data file resides on the mounted disk. After a controlled redeploy, verify that the same inventory and accounts remain.

## 4. Deploy the frontend on Vercel

Import the same GitHub repository. Select frontend as the root directory, Vite as the preset, Node 22, npm ci, npm run build and dist as the output directory. Keep [the SPA rewrite](frontend/vercel.json).

Set VITE_API_BASE_URL to the verified backend origin followed by /api with no trailing slash. The current public API base is `https://pw-dealership.onrender.com/api`. Set Preview to the staging API and Production to the production API. Keep SECRET_KEY exclusively on the server. Build again after changing variables. See [Vite on Vercel](https://vercel.com/docs/frameworks/frontend/vite) and [Vercel environment variables](https://vercel.com/docs/environment-variables).

Verify catalog, search, sorting, login, reload, profile, customer checkout and admin controls from the deployed preview. Check that browser requests reach the intended API and that cross-origin requests succeed.

## 5. Release updates and recover if needed

- [ ] Before switching traffic, record the last working release, verify the backup and pause writes to the old system for any final transfer. Reconcile totals. Keep one active writer.
- [ ] Promote the tested frontend and API together. Check health, inventory, login and order history on the public domain. Use controlled test records for any production write checks.
- [ ] Watch HTTP errors, login failures, SQLite busy errors, free disk space and stock discrepancies during the first hour and again after 24 hours. Schedule daily off-disk backups and routine restore tests.
- [ ] Stop writes immediately for missing or duplicated receipts, wrong account access or incorrect stock. For a code regression, deploy the last compatible image on the same verified disk and restore the matching frontend. On the first launch, keep traffic paused if there is no compatible release. Preserve all new orders before restoring any data. Reconcile changes on a separate copy before reopening writes.
