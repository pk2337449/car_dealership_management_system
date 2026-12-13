# DriveHub interview guide

[Live catalog](https://pw-dealership.vercel.app/) · [Architecture and API](guidebook.md) · [Engineering notes](notes.md)

## How did you replace the backend without rewriting React?

I kept the API boundary fixed. React still sends JSON through fetch, reads snake_case fields and decodes the token in AuthContext. Spring MVC handles the same routes. The service maps SQLite integer IDs and cent amounts to the same public JSON fields.

## Why did the live catalog show zero vehicles?

The frontend appended `/vehicles` to an origin ending in a slash. That produced `//vehicles` and HTTP 400. The correct route returned HTTP 200 with an empty array because the new SQLite file had no stock. We fixed the URL resolver, separated request errors from empty results and added transactional inventory initialization. The browser check covered both available and sold-out vehicles.

## Does the database sync across deployments?

Each instance reads its own SQLite file. A persistent volume lets a replacement container reopen the same file. A fresh file can recreate the catalog from `vehicles.json`, but it cannot recover customer accounts or purchases. To prove persistence in staging, record a test receipt and stock count, redeploy, then verify both.

## Why choose JDBC?

The important queries involve SQLite write transactions, LIKE, RETURNING and a left join. JdbcClient makes the SQL visible and binds user input as parameters. Java records describe what leaves the application. For example, the registration response omits the password hash.

## What happens if two people buy the last car?

Purchases.purchase opens a transaction. The SQLite driver uses BEGIN IMMEDIATE to reserve the writer before checking stock. This serializes all writers, including updates to different vehicles. The first buyer commits the decrement and the receipt together. The next buyer sees zero and receives HTTP 400. If inserting the receipt fails, the exception leaves the transactional method and Spring rolls back the stock change. WorkflowTest exercises both cases.

## Why does purchase history join inventory?

The receipt stores the historical unit price. It looks up the current maker and model at read time. Deleting a vehicle nulls the foreign key. A left join keeps the receipt visible with Unknown labels. Filtering by the authenticated user ID keeps histories separate.

## How do you preserve existing sessions?

Use the same HS256 signing key and claim types across restarts. The UI uses sub, id, role and exp. Java looks up the account by sub for each protected request, so an admin demotion takes effect server-side immediately. Registration always creates a customer. Existing bcrypt hashes need no bulk rewrite.

## What would you check before switching traffic?

Run the Spring MVC tests against an isolated database, verify existing sessions, test the production UI build, rehearse rollback and compare latency under load. Confirm that rollback preserves orders written after the switch. A passing local suite cannot establish production readiness.

See [decisions](decisions.md), [migration gates](MIGRATION_PLAN.md) and [architecture and API](guidebook.md).
