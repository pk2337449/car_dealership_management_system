# DriveHub frontend

[Live catalog](https://pw-dealership.vercel.app/) · [Vehicle API](https://pw-dealership.onrender.com/api/vehicles) · [Backend setup](../README.md#start-locally)

React 19, Vite and Tailwind serve the dealership UI. Use Node 22. Start the [Spring Boot service](../README.md) on port 8000 first.

```sh
npm ci
npm run dev
```

## API configuration

[The API resolver](src/utils/api.js) uses `VITE_API_BASE_URL` at build time. It accepts a service origin or an explicit API path and removes trailing slashes.

| Environment | API base |
|---|---|
| Local development | `http://localhost:8000/api` |
| Vercel Production | `https://pw-dealership.onrender.com/api` |
| Preview | Set an isolated staging API explicitly |

Without an override, non-local hosts use the live API. Rebuild after changing the Vercel setting. Never put the signing key in a client variable.

If the catalog shows **Retry**, inspect the request to `/api/vehicles`. A successful response containing `[]` means no listings were returned. See [catalog startup](../notes.md#catalog-startup) before changing any data.

## Checks

Run `npm test`, `npm run lint` and `npm run build` from this directory. The Chrome check writes a two-unit purchase and a restock. Run it only with a disposable local demo database and a frontend built against the local API. Use a fresh demo inventory for repeatability.

Start the built UI with `npm run preview -- --host 127.0.0.1 --port 15173 --strictPort`. With Chrome installed, run these commands from frontend/ in another terminal.

```sh
tools_dir="$(mktemp -d)"
npm install --prefix "$tools_dir" playwright-core
NODE_PATH="$tools_dir/node_modules" node e2e/browser.cjs
```
