# DriveHub frontend

React 19, Vite and Tailwind serve the dealership UI. Use Node 22. Start the [Spring Boot service](../README.md) on port 8000 first.

```sh
npm ci
npm run dev
```

Set VITE_API_BASE_URL before building for a different API host. Include /api and omit the trailing slash.

## Checks

Run `npm test`, `npm run lint` and `npm run build` from this directory. The Chrome check writes a two-unit purchase and a restock. Run it only with a disposable local demo database and a frontend built against the local API. Use a fresh demo inventory for repeatability.

Start the built UI with `npm run preview -- --host 127.0.0.1 --port 15173 --strictPort`. With Chrome installed, run these commands from frontend/ in another terminal.

```sh
tools_dir="$(mktemp -d)"
npm install --prefix "$tools_dir" playwright-core
NODE_PATH="$tools_dir/node_modules" node e2e/browser.cjs
```
