# DriveHub migration decisions

[Live catalog](https://pw-dealership.vercel.app/) · [Current deployment](DEPLOYMENT_PLAN.md) · [Architecture](guidebook.md)

This journal is chronological. Earlier entries describe intermediate designs. Use the deployment guide for current settings.

## 2026-12-13 · Scope and tooling

- Created MIGRATION_PLAN.md first to inventory the API and define release gates. Created this decisions.md journal next. Entries cover project files and decisions. Generated build outputs and temporary tooling are excluded.
- Keep backend/ runnable for comparison and rollback. Build backend-java/ separately. Leave frontend/ and schema.sql untouched. No live deployment or production data changes.
- Target Java 21 bytecode using the available JDK 25. Obtain Maven locally and use disposable PostgreSQL for integration tests because Docker and PostgreSQL commands are absent from PATH.
- Maintain README.md, notes.md and guidebook.md alongside a new interviewguide.md. The existing guidebook contains historical Python detail.

## Build and reference contract

- Created backend-java/pom.xml for Spring Boot 3.5.9 with MVC, JDBC, validation, Security, JOSE and PostgreSQL. Generate mvnw, mvnw.cmd and .mvn/wrapper/maven-wrapper.properties for reproducible builds. Ignore target/ in .gitignore.
- Found PostgreSQL 18 under /Library. Use a separate local cluster and dedicated databases instead of Testcontainers for this run. Tests must explicitly select a disposable database.
- Capture contracts/openapi.json from the reference application. Serve the snapshot for API documentation during parity work.

## Service foundation

- Created src/main/resources/application.properties and src/main/java/drivehub/Application.java under backend-java for configuration, database URL conversion and health. Added static/docs.html, static/redoc.html and static/oauth.html from reference documentation responses to retain browser docs.
- Created Errors.java for FastAPI-compatible failures and Identity.java for registration, login and request authorization. Use Spring Security's stateless filter chain, BCrypt and Nimbus JWT with a database lookup on protected requests. Preserve public browsing even with stale bearer headers.

## Inventory and checkout

- Created Input.java to validate JSON with field presence and numeric bounds, Inventory.java for inventory and locked writes, and Purchases.java for checkout and history. Keep SQL next to its feature in this small service. Use typed records and explicit projections to avoid exposing internal columns.
- Use the existing HS256 configuration. Java startup rejects keys under 32 bytes. Verify compatibility before rollout. Do not replace the deployed key automatically.
- The isolated Python baseline passed 29 tests. Keep that count separate from historical coverage statements.

## Cross-runtime tests and documentation

- Created contracts/check_java.py to reuse the existing HTTP assertions with an isolated local database and an HTTP client. Copy test modules to a temporary directory so the original FastAPI fixtures remain unchanged. Use JUnit for Java-specific database and race checks.
- Node 20 failed to load jsdom. Run the existing Vitest suite using temporary Node 22 without modifying frontend dependencies.

## Regression and local setup

- Created DatabaseTest.java and WorkflowTest.java under backend-java/src/test/java/drivehub. Run database tests only when TEST_DATABASE_URL explicitly selects a local java_test database. Use real PostgreSQL, independent threads and Spring MVC.
- Created Demo.java and src/main/resources/vehicles.json from the original seeder for an explicit demo profile. Keep known demo credentials confined to an empty local database.

## Test feedback

- The live HTTP tests passed but MockMvc left servletPath empty, causing five 401 failures. Resolve the path from the request URI when servletPath is empty and retest. Keep the same authorization rules.
- Use a temporary Playwright installation and the installed Chrome for a local browser smoke test. Build artifacts remain ignored.

## Packaging and release

- Created backend-java/Dockerfile, root .dockerignore and render-java.yaml as a staged deployment option with repository-root build context for contracts/openapi.json. Keep render.yaml running the previous backend until a controlled switch. Do not provision a second signing key.
- Document the Java path first in README.md and label the prior implementation for rollback. Add current maintenance and interview material above the existing notes and guidebook.

## Browser and interoperability

- The first Chrome run received successful checkout and history responses but looked for the buyer on the default profile tab. Select Purchase History before checking the receipt. No UI changes required.
- Created contracts/interop.py to exercise Python and Java against the same temporary account records with a test-only shared key. Use only the local demo database for this round trip.

## Final compatibility pass

- Created contracts/browser.cjs from the successful local Chrome run. Keep Playwright outside frontend dependencies. Run against disposable demo data because the test purchases and restocks vehicles.
- Created CanonicalPaths.java for FastAPI-style 307 redirects on known trailing-slash URLs. Keep query parameters intact and use relative paths. Test redirects, CORS, invalid bearer responses and multi-unit checkout. Simplify Java login projections and skip unchanged PUT writes.
- The static OpenAPI snapshot retains FastAPI's duplicate health operation ID warnings. The snapshot is intentional during migration.

## Verified locally · 13 December 2026

- Final Java 21 target build on JDK 25 passed 11 JUnit checks with PostgreSQL 18. The packaged service passed 25 original HTTP tests. The original Python suite passed 29 tests. Two-way account, JWT, documentation, health and Chrome checks passed.
- The unchanged frontend passed 16 Vitest tests under Node 22 and built successfully. Lint exited successfully with existing warnings. Stopped the temporary Java server and PostgreSQL cluster.
- Keep deployment pending. Docker is unavailable locally. Live environment, load, exhaustive validation error parity and staging rollback remain unverified. Updated MIGRATION_PLAN.md and notes.md with results and repeatable checks.

## Dead-code cleanup · 13 December 2026

- Keep backend/ and contracts/ because render.yaml still starts FastAPI and cross-runtime checks depend on its fixtures. Remove unused Python imports only. Keep the original schema and deployment settings.
- Removed frontend/src/components/LandingPage.jsx, frontend/src/App.css, the three unused starter assets in frontend/src/assets, and unused public/icons.svg and public/auth-bg-sunset.png. AuthModal, auth-bg.png and the favicon remain active. Removed unused .dh-input styling, imports, catch bindings, navigation props and their unreachable callback.
- Consolidate the three token-to-user mappings in AuthContext and use the shared API resolver in ProfileModal. Keep the same localStorage key, payload fields and React context. Preserve existing filter behavior. Remove the redundant Hikari pool-size property because Application creates the data source directly.

- Removed the unused named context export while preserving its default export and AuthProvider. Shared the login and registration request code. Kept hook dependencies explicit. Updated README.md, guidebook.md, notes.md and MIGRATION_PLAN.md to reflect the cleanup.
- Cleanup verification passed with 16 frontend tests, clean lint, a production frontend build, 29 baseline tests, 11 Java checks, 25 HTTP comparisons and Chrome and interoperability checks. The temporary database was stopped.

## Java-only cutover · 13 December 2026

This entry supersedes the earlier decision to keep parallel services. The requested repository cutover removes the previous backend, dependency manifests, virtual environments, generated caches, test adapters and obsolete editor interpreter settings. Preserve backend/.env in place without reading it and keep it out of Git and container builds. The historical decisions above remain as an audit trail.

- Move backend-java into backend. Use one render.yaml with the existing service name and region, a backend-only Docker context and externally supplied signing key. Move the Docker allowlist to backend/.dockerignore. Remove render-java.yaml.
- Move the OpenAPI document into the Java static resources, remove the extra Maven resource copy and use HTTP bearer authentication in the documentation. Keep existing URLs, JSON field names and supported database URL formats. Move the browser check to frontend/e2e/browser.cjs outside the Vitest unit test directory.
- Replace the cross-runtime HTTP harness with Java MockMvc tests in WorkflowTest.java. Keep Java, PostgreSQL and browser testing independent of the former runtime. Update all operational and interview documentation for the single backend. No cloud service or live database changes.

### Cutover verification

- Updated README.md, frontend/README.md, guidebook.md, notes.md, interviewguide.md and MIGRATION_PLAN.md to describe only the active service. Kept prior decisions in this journal for traceability.
- Clean Maven verification ran 16 checks with zero skipped against PostgreSQL 18. Verified the JAR contains the API docs. The built client passed Chrome login, reload, two-unit checkout, receipt history and admin restocking. All 16 frontend tests, lint, build and Git whitespace checks passed. Stopped the temporary cluster.
- Docker is unavailable on this workstation. Image execution and cloud rollout remain unverified. The repository contains no second backend or comparison runner.

## SQLite storage · 13 December 2026

- Replace the server database driver with Xerial SQLite JDBC. Move schema.sql to backend/src/main/resources/schema.sql and initialize missing tables on startup. Use SQLITE_PATH for a local file, separate from any preexisting database URL. Do not access or modify a live database.
- Store USD prices as integer cents, expose decimal amounts in the existing DTOs, and store UTC ISO timestamps. Use immediate write transactions, a busy timeout, WAL and connection-level foreign keys. SQLite serializes writers across the database. Keep checkout and receipt insertion atomic.
- Keep the React architecture and API paths. Run integration tests against disposable files created by JUnit. Configure the container for a persistent volume and limit deployment to one instance.
- The sandbox blocked the test framework's automatic JVM agent attachment. Exclude the unused Mockito dependencies so plain Maven verification can run with no agent. Use a non-root container data directory at /var/data and declare a 1 GB disk in render.yaml. Cloud provisioning remains separate.
- Updated README.md, guidebook.md, notes.md, interviewguide.md and MIGRATION_PLAN.md with SQLite startup, persistence, single-writer behavior and a separate transfer checklist for existing data.
- Verified the packaged SQLite driver and schema, a clean offline Maven build and 16 passing Java checks with none skipped. Chrome completed login, two-unit checkout, order history and restock against a temporary demo file. After restarting without the demo profile, the file retained 50 vehicles, two accounts and the two-unit order. Integrity and foreign key checks passed. No live records were copied or modified.

## Persistent SQLite deployment · 13 December 2026

- Keep one Spring Boot instance and the existing Render disk at /var/data. The backend owns the file. React uses the public HTTPS API. The Maven build already includes the SQLite driver and schema.
- Created compose.yaml for a self-hosted deployment with a durable named volume, and .env.example with required configuration names and no credentials. Keep the root .env ignored. Compose requires a stable signing key before startup.
- Consolidate hosting requirements, backup and restart checks in README.md and link them from the release checklist. No paid services are provisioned by these file changes.

## Local database location

- Created backend/drivehub.db from the bundled SQLite schema because the project had no database file. Left the tables empty so the demo profile remains optional. The local file stays ignored by Git.

## Local SQLite seed data

- Confirmed all three tables in backend/drivehub.db were empty. Use the existing Demo initializer to load vehicles.json and the two local demo accounts. Keep purchase_history empty until checkout so no orders or stock changes are fabricated. Start normally without the demo profile afterward.
- Verified each of the 50 vehicle rows against the source, 280 units, both account roles, zero purchases and SQLite integrity and foreign keys.

## Repository publication

- Publish the reviewed migration to origin/main. Include the inventory fixtures and schema. Keep the populated local SQLite file, journal files, build outputs and private environment settings excluded.

## Deployment planning · 13 December 2026

- Created DEPLOYMENT_PLAN.md for the source at 33941b4. Recommend a single Render Docker service with a persistent SQLite disk and a Vercel frontend. Treat production initialization as a release blocker. The existing demo profile creates known credentials. Keep the local database private and plan a separate production bootstrap. This planning step does not deploy or provision services.

## Render startup diagnosis · 13 December 2026

- Tested the packaged backend at 33941b4 with PORT=10000 and a temporary SQLite file. Without SECRET_KEY the process exited with status 1 and a missing placeholder error. With a temporary valid key the health endpoint succeeded. The screenshot ends before the exception, so the remote cause is unconfirmed. Leave the port and signing requirements unchanged pending the actual exception.

## Live catalog repair · 13 December 2026

- The deployed Vercel bundle supplied the bare Render origin with a trailing slash. The resulting //vehicles request returned 400. The working /api/vehicles route returned an empty array. Normalize the origin or API URL in frontend/src/utils/api.js and distinguish loading failures from empty results.
- Replace Demo.java with CatalogInitializer.java. Load the 50 bundled listings transactionally on first use, including a fresh Render file. Check SQLite's AUTOINCREMENT history so deleting all listings deliberately leaves the catalog empty. Keep user creation exclusive to the explicit local demo profile. Allow SEED_INVENTORY=false for imports.
- Add API URL and retry coverage in App.test.jsx and inventory checks in WorkflowTest.java. Publish the tested fix to main with user approval. Keep the database and credentials private.
- Verified 17 Java checks and 21 frontend tests, lint and a production build with the live Vercel setting. Chrome routed the corrected /api/vehicles request to the local JAR and rendered 46 available and four sold-out vehicles, with no demo accounts in the fresh database. Updated the guides and deployment checklist.

## Live site link

- Verified the public Vercel page title and linked the catalog at the top of README.md. Use the Render skip directive for this documentation-only push to avoid restarting the free SQLite instance.

## Documentation refresh · 13 December 2026

- Updated seven companion guides with the live service addresses, catalog initialization rules and database visibility limits. Preserved the original migration history.
- The Render logs later confirmed that the signing configuration failed validation in Identity. After the deployment recovered, the live catalog fix in 8a455eb displayed 46 available and four sold-out listings. These counts describe that check and can change with inventory.
- Verified HTTP 200 for the public frontend, health, vehicles, Swagger UI and OpenAPI document. These checks do not establish that a persistent disk is mounted or that customer records survive a restart.
