# DriveHub engineering notes

[Live catalog](https://pw-dealership.vercel.app/) · [API health](https://pw-dealership.onrender.com/healthz) · [Vehicle API](https://pw-dealership.onrender.com/api/vehicles)

## SQLite storage

- [schema.sql](backend/src/main/resources/schema.sql) ships in the JAR. Startup creates missing tables and indexes. Existing tables require an explicit migration when their structure changes.
- Set SQLITE_PATH to a writable file. Use the same absolute path and signing key after a restart. If the catalog unexpectedly appears empty, check the working directory and configured file before creating new data.
- Use one application instance with local persistent storage. SQLite creates journal files beside the database. Take consistent backups using the SQLite backup API or the CLI backup command. Copying the main file alone while writes are in progress can miss committed changes.
- Store USD unit prices in integer cents. The API exposes decimal dollar amounts. The React client performs the INR conversion. Timestamps use UTC ISO text, with receipt ID as the secondary sort key.
- Each connection enables foreign keys and a ten-second busy timeout. WAL allows readers during writes. Immediate transactions reserve the writer before stock is read. Keep transactions short because writes to different vehicles still compete for the same writer.
- A receipt retains its historical unit price. The current vehicle name comes from a left join. Deleting a vehicle clears its receipt link and preserves the order.

## Inspect local data

From the repository root, run these read-only queries with the SQLite CLI. Substitute your actual file if you set `SQLITE_PATH` or used the demo filename. The local file contains only local activity. It does not receive purchases from Vercel.

```sh
sqlite3 -readonly -header -column backend/drivehub.db <<'SQL'
SELECT id, role, created_at FROM users ORDER BY id;
SELECT id, user_id, vehicle_id, quantity,
       quantity * price_at_purchase_cents AS total_cents, purchased_at
FROM purchase_history ORDER BY purchased_at DESC, id DESC LIMIT 20;
SQL
```

To see your own live orders, sign in on the live site and open **Profile → Purchase History**. The inventory dashboard has no global order or user list. For an authorized production audit, inspect a private, consistent backup of the server database. Keep it out of Git.

## Verification

Run `./mvnw clean verify` from backend/. DatabaseTest covers cent rounding and WorkflowTest creates its own temporary database. It exercises authorization, checkout, concurrent purchases, failed inserts, restocking, history isolation and API documentation.

The browser test requires a disposable demo file. Follow [frontend instructions](frontend/README.md). Configure VITE_API_BASE_URL at build time for deployed environments. The health endpoint confirms application availability. Fetch inventory as a separate database check.

## Catalog startup

CatalogInitializer imports vehicles.json when SQLite has no vehicle rows, prior vehicle IDs or order history. Existing customer accounts are preserved. For an empty catalog or external import set SEED_INVENTORY=false. An entirely new disk gets the original inventory, so use persistent storage to keep edits and purchases.

The client accepts the bare service origin or an API URL. A failed request shows a retry button. Check /api/vehicles for an empty array before diagnosing a missing inventory.
