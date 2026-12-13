# DriveHub Dealership

**[Browse the live vehicle catalog](https://pw-dealership.vercel.app/)**

DriveHub runs a Java 21 Spring Boot API in [backend/](backend/) with embedded SQLite and a React 19, Vite and Tailwind client in [frontend/](frontend/). The catalog supports search, sorting and INR price display. Customers can buy multiple vehicles and review their orders. Administrators can add, edit, restock and delete inventory.

[Architecture and API](guidebook.md) · [Engineering notes](notes.md) · [Interview guide](interviewguide.md) · [Release checklist](MIGRATION_PLAN.md) · [Decisions](decisions.md)

## Start locally

Install JDK 21 or newer and Node 22. The Maven wrapper downloads Maven and the SQLite JDBC driver. Spring Boot creates the database file and missing tables at startup. No separate database server or SQLite command-line tools are required.

For a **new disposable demo database**, run these commands from the repository root.

```sh
cd backend
export SQLITE_PATH="$PWD/drivehub-demo.db"
export SECRET_KEY="$(openssl rand -hex 32)"
./mvnw package
java -jar target/dealership-1.0.0.jar --spring.profiles.active=demo
```

The demo profile requires an empty SQLite file. It inserts 50 vehicles and two demo accounts. On subsequent starts omit the profile and keep the same environment variables.

| Demo role | Email | Password |
|---|---|---|
| Customer | user@dealership.com | user123 |
| Administrator | admin@dealership.com | admin123 |

For normal use, set SECRET_KEY once and run `./mvnw spring-boot:run` from backend/. The default file is `backend/drivehub.db` when launched there. To reopen the demo data, keep the demo file path and omit the demo profile. Use an absolute SQLITE_PATH if your working directory changes. The file’s parent directory must exist and be writable. Spring Boot reads exported variables and does not automatically load backend/.env.

Existing data in another database is not imported automatically. See the [data transfer checklist](MIGRATION_PLAN.md) before deploying with existing accounts or orders.

Start the client from the repository root in another terminal.

```sh
cd frontend
npm ci
npm run dev
```

Open Vite's printed address. The local API defaults to http://localhost:8000/api. See [Swagger UI](http://localhost:8000/docs), [ReDoc](http://localhost:8000/redoc) and [health](http://localhost:8000/healthz).

## Configuration

| Variable | Purpose |
|---|---|
| SEED_INVENTORY | Defaults to true. Set false before startup for an empty catalog or data transfer. |
| SQLITE_PATH | SQLite file path. Defaults to ./drivehub.db locally and /var/data/drivehub.db in Docker. |
| SECRET_KEY | Required HS256 signing secret of at least 32 bytes. Preserve it across deployments. |
| ALGORITHM | HS256 |
| ACCESS_TOKEN_EXPIRE_MINUTES | Defaults to 60 |
| PORT | Defaults to 8000 |
| VITE_API_BASE_URL | Client build-time API address including /api without a trailing slash |

## Test

The Java suite creates a temporary SQLite database. Run it from the repository root.

```sh
cd backend
./mvnw clean verify
```

See [frontend checks](frontend/README.md) for unit tests and Chrome.

## Deploy

The backend image includes SQLite JDBC and the [schema](backend/src/main/resources/schema.sql). The first start creates missing tables. An unused catalog automatically receives the 50 bundled vehicles. This creates no user accounts. Existing stock and intentional deletions survive restarts on the same disk. Deploy one API instance with a writable, persistent directory at `/var/data`. Users, vehicles and orders share `/var/data/drivehub.db`. The directory also holds SQLite journal files. Keep the same disk and signing key across releases. Leave the demo profile disabled.

### Render and Vercel

1. Apply [render.yaml](render.yaml) on a **paid Render web service** with a [persistent disk](https://render.com/docs/disks). The blueprint requests 1 GB at `/var/data`. Verify the mounted directory is writable by container UID 10001. The free service filesystem loses local changes when the service restarts or redeploys.
2. Set SECRET_KEY in Render. Reuse the existing value for deployed sessions. For a fresh install, generate a value once with `openssl rand -hex 32`. The blueprint sets SQLITE_PATH, the signing algorithm and token lifetime.
3. Set VITE_API_BASE_URL in Vercel to the public HTTPS backend URL ending in /api, then rebuild the client. Keep the signing key and database on the backend only.
4. Check /healthz and /api/vehicles. On staging, create a test order, redeploy and confirm the same user can see that order and the updated inventory.

### Self-hosted Docker Compose

Install Docker with Compose. From the repository root, copy [.env.example](.env.example) to .env if one does not already exist. Set SECRET_KEY there. The root file is for Compose. Render reads its own environment settings.

```sh
docker compose up -d --build
curl -fsS http://127.0.0.1:8000/healthz
```

[compose.yaml](compose.yaml) binds the API to localhost for use behind a reverse proxy. Rebuild with the same command on the same Docker host. Keep the drivehub-data volume. Running `docker compose down -v` deletes that volume.

### Backups and existing data

Use SQLite's online backup API or the SQLite CLI .backup command to create a consistent backup. Keep backups off the application disk and test recovery on a separate file. Check PRAGMA integrity_check and PRAGMA foreign_key_check before switching to a restored file. A fresh volume loads the bundled inventory by default. Follow the [release checklist](MIGRATION_PLAN.md) when transferring existing records.

## Screenshots

[Login](images/02-login-modal.png) · [Customer dashboard](images/04-customer-dashboard.png) · [Profile](images/05-profile-modal.png) · [Admin inventory](images/06-admin-dashboard.png) · [Add vehicle](images/07-add-vehicle-modal.png) · [Checkout](images/08-purchase-checkout-modal.png) · [Restock](images/09-restock-modal.png)

[MIT license](LICENSE)
