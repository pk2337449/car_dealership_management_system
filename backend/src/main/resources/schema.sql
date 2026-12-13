CREATE TABLE IF NOT EXISTS users (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    email TEXT UNIQUE NOT NULL CHECK (length(email) <= 255),
    hashed_password TEXT NOT NULL,
    role TEXT NOT NULL DEFAULT 'user' CHECK (role IN ('user','admin')),
    created_at TEXT NOT NULL DEFAULT (strftime('%Y-%m-%dT%H:%M:%fZ','now'))
) STRICT;

CREATE TABLE IF NOT EXISTS vehicles (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    maker TEXT NOT NULL CHECK (length(maker) <= 100),
    model TEXT NOT NULL CHECK (length(model) <= 100),
    year INTEGER NOT NULL CHECK (year >= 1886),
    category TEXT NOT NULL CHECK (length(category) <= 50),
    price_cents INTEGER NOT NULL CHECK (price_cents BETWEEN 0 AND 9999999999),
    quantity INTEGER NOT NULL DEFAULT 0 CHECK (quantity BETWEEN 0 AND 2147483647),
    created_at TEXT NOT NULL DEFAULT (strftime('%Y-%m-%dT%H:%M:%fZ','now')),
    updated_at TEXT NOT NULL DEFAULT (strftime('%Y-%m-%dT%H:%M:%fZ','now'))
) STRICT;

CREATE INDEX IF NOT EXISTS idx_vehicles_search ON vehicles (maker,model,category);
CREATE INDEX IF NOT EXISTS idx_vehicles_price ON vehicles (price_cents);

CREATE TABLE IF NOT EXISTS purchase_history (
    id INTEGER PRIMARY KEY AUTOINCREMENT,
    user_id INTEGER NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    vehicle_id INTEGER REFERENCES vehicles(id) ON DELETE SET NULL,
    quantity INTEGER NOT NULL DEFAULT 1 CHECK (quantity > 0),
    price_at_purchase_cents INTEGER NOT NULL CHECK (price_at_purchase_cents BETWEEN 0 AND 9999999999),
    buyer_name TEXT NOT NULL CHECK (length(buyer_name) <= 255),
    buyer_phone TEXT NOT NULL CHECK (length(buyer_phone) <= 50),
    delivery_address TEXT NOT NULL,
    note TEXT,
    purchased_at TEXT NOT NULL DEFAULT (strftime('%Y-%m-%dT%H:%M:%fZ','now'))
) STRICT;

CREATE INDEX IF NOT EXISTS idx_purchase_history_user_id ON purchase_history (user_id,purchased_at DESC,id DESC);
