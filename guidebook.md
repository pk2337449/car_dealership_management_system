# DriveHub architecture and API

[Live catalog](https://pw-dealership.vercel.app/) · [Swagger UI](https://pw-dealership.onrender.com/docs) · [OpenAPI JSON](https://pw-dealership.onrender.com/openapi.json)

The React client calls one Spring Boot application. Spring MVC handles HTTP, Spring Security authenticates users, and Spring JDBC binds parameters and maps SQLite rows to Java records. Embedded Tomcat serves the executable JAR.

```mermaid
flowchart LR
  UI[React client] -->|JSON| API[Spring MVC and Security]
  API --> Auth[Identity]
  API --> Inventory
  API --> Purchases
  Purchases -->|Read stock| Inventory
  Auth --> DB[(SQLite)]
  Inventory --> DB
  Purchases --> DB
```

## Where data lives

Vercel hosts the React build. Its API calls go to `https://pw-dealership.onrender.com/api`. Spring Boot reads the SQLite file configured on that server. Running the same code locally opens a separate file. There is no database sync between the two environments.

The [vehicle list](https://pw-dealership.onrender.com/api/vehicles) is public. Signed-in customers can open **Profile → Purchase History** to view their own receipts. Administrators manage stock. The API has no endpoint for browsing all users or all orders. See [local inspection](notes.md#inspect-local-data) for development queries.

## Source map

All Java classes below live in backend/src/main/java/drivehub.

| Class | Responsibility |
|---|---|
| Application | Startup, connection pool, CORS, documentation and health routes |
| CanonicalPaths | Redirect trailing slashes on recognized routes |
| Identity | Registration, bcrypt, login, bearer authentication and role checks |
| Input and Errors | Validate requests and render JSON detail fields |
| Inventory | Public queries, stock updates and admin mutations |
| Purchases | Checkout transaction and customer history |
| CatalogInitializer | Initial inventory on fresh SQLite files and optional local demo accounts |

## HTTP reference

Send JSON bodies with Content-Type application/json. For protected operations send Authorization with the Bearer scheme and the access_token returned at login. The [OpenAPI file](backend/src/main/resources/static/openapi.json) contains request and response schemas.

| Operation | Access | Result |
|---|---|---|
| POST /api/auth/register | Public | 201 customer account. Submitted roles are ignored. |
| POST /api/auth/login | Public | 200 access_token and token_type |
| GET /api/vehicles | Public | Inventory including out-of-stock vehicles |
| GET /api/vehicles/search | Public | Filtered inventory |
| POST /api/vehicles | Admin | 201 created vehicle |
| PUT /api/vehicles/{vehicle_id} | Admin | Update supplied fields and preserve omitted fields |
| DELETE /api/vehicles/{vehicle_id} | Admin | Confirmation message |
| POST /api/vehicles/{vehicle_id}/restock | Admin | Updated vehicle. Query amount defaults to 1. |
| POST /api/vehicles/{vehicle_id}/purchase | Signed in | Receipt with unit price and quantity |
| GET /api/purchases/me | Signed in | Own receipts, newest first |

GET and HEAD on /, /health, /healthz and /api/health report application status. The health response does not query the database. Smoke-test the catalog separately.

### Inventory

Create a vehicle with maker, model, category, year, price and quantity. Year starts at 1886. Price and quantity must be nonnegative. Search combines q across maker or model with separate maker, model, category, min_price and max_price filters. Text uses SQLite LIKE substring matching with case folding for ASCII letters. Price bounds are inclusive.

### Checkout

A supplied object requires buyer_name, buyer_phone and delivery_address. Optional fields are note and quantity, which defaults to one. A bodyless purchase uses the account email prefix and placeholder contact information.

Spring starts an immediate SQLite transaction before reading stock. SQLite allows one writer at a time. Insufficient stock returns 400. A successful checkout decrements inventory and inserts the receipt together. A failed insert rolls back the decrement. Restocking uses the same transaction mode.

The receipt stores the unit price at checkout. A left join supplies current maker and model. Deletion clears vehicle_id through the foreign key and the UI receives Unknown labels. Each history query filters on the authenticated user ID.

### Errors

Responses use detail. A duplicate email or insufficient stock returns 400. Authentication failures return 401, restricted actions return 403, absent vehicles return 404 and validation failures return 422. The client should inspect the response before refreshing inventory.
