# DTRA Quantum Price Oracle API

Read-only JSON endpoints exposing USD reference prices for all three native DTRA-DLT tokens so exchanges, wallets, and aggregators can read prices directly:

| Symbol | Token Name | Base Price (USD) | Pricing Model | Update Cadence Limit | Contract Address | Max Supply |
|---|---|---|---|---|---|---|
| **`SAFETH`** | Safeth Cash | **`$0.10`** | Fixed USD peg (`FIXED_USD_PEG`) | **1x / 24h (`86,400s`)** | `0.0.1464649-CASH` | `UNLIMITED` (mintable) |
| **`SFT`** | Safeth Token | **`$1.00`** | Fixed USD peg (`FIXED_USD_PEG`) | **1x / 24h (`86,400s`)** | `0.0.1464649-SFT` | `21,000,000` (fixed) |
| **`DTRA`** | DTRA Token | **`$10.00`** | Dynamic DAG supply/demand (`DYNAMIC_ORACLE`, clamped `$1.00–$100.00`) | **Every 2h (`7,200s`)** | `0.0.1464649-DTRA-T` | `10,000,000` (fixed) |

---

## Option 1: Live Node HTTP API & HTML Site (Built Into the App)

Open **Market → Live Token Price Oracle → Exchange Price API & Site → Start API** (or **Preview Site** / **Open in Browser**).

The node starts a read-only HTTP/1.1 JSON server on port **`8787`** (`PriceOracleApiServer.kt`). It exposes **only public price, peg, cadence, and aggregate supply data** — never private keys, wallet addresses, balances, or user information.

### Endpoints

| Method | Path | Description |
|---|---|---|
| `GET` | `/api/v1/prices` | Full payload with `prices` map, `updateCadenceSeconds`, `tokens` details, and `tickers` array |
| `GET` | `/api/v1/prices/{symbol}` | Single token quote (`SAFETH`, `SFT`, or `DTRA`, case-insensitive) with `lastUpdatedEpochMs` & `nextUpdateEpochMs` |
| `GET` | `/api/v1/ticker` | Compact symbol-to-USD map (`{ "SAFETH": 0.1, "SFT": 1.0, "DTRA": 10.0 }`) |
| `GET` | `/api/v1/health` | Service health and endpoint discovery |
| `GET` | `/site` (or `/website`) | Self-contained HTML version of the DTRA Quantum dark-web portal |
| `OPTIONS` | `*` | CORS preflight (`204 No Content`, `Access-Control-Allow-Origin: *`) |

Write methods (`POST`, `PUT`, `DELETE`, etc.) return `405 Method Not Allowed`.

### Example Requests

```bash
# All tokens
curl -s http://<DEVICE_IP>:8787/api/v1/prices

# Single token (SAFETH, SFT, or DTRA)
curl -s http://<DEVICE_IP>:8787/api/v1/prices/DTRA

# Compact exchange ticker
curl -s http://<DEVICE_IP>:8787/api/v1/ticker
```

### Example Response (`GET /api/v1/prices`)

See [`docs/api/v1/prices.json`](api/v1/prices.json) for the exact live schema.

```json
{
  "schema": "dtra-price-oracle-v1",
  "network": "dtra-pqc-p2p-mainnet-v1",
  "baseCurrency": "USD",
  "oracleSource": "DTRA_DAG_CONSENSUS_STATE",
  "demandRegime": "BALANCED",
  "dtraDemandOps": 0,
  "updatedAtEpochMs": 1797797588000,
  "updatedAtIso": "2026-12-20T20:13:08Z",
  "updateCadenceSeconds": {
    "SAFETH": 86400,
    "SFT": 86400,
    "DTRA": 7200
  },
  "prices": {
    "SAFETH": 0.1,
    "SFT": 1.0,
    "DTRA": 10.0
  }
}
```

---

## Option 2: Public 24/7 HTTPS Feed for External Exchanges

An Android phone on Wi-Fi/cellular NAT cannot serve reliable 24/7 public HTTPS traffic to external exchanges. For external exchange listings, use one of:

1. **Netlify / GitHub Pages HTTPS static baseline:** Deploy `netlify-site/` (configured in `netlify.toml`) or GitHub Pages on `docs/` so `https://<your-site>/api/v1/prices` serves [`prices.json`](api/v1/prices.json) over HTTPS. *(Static snapshot — reflects the committed baseline `$0.10` / `$1.00` / `$10.00` unless updated by CI/automation.)*
2. **Always-on reverse proxy (recommended for live dynamic `DTRA` price):** Run an always-on HTTPS reverse proxy or tunnel (e.g., Caddy, Nginx, or Cloudflare Tunnel) in front of a dedicated DTRA node exposing port `8787` with TLS.

---

## Security & Caching Notes
- **Strictly read-only:** `GET`, `HEAD`, and `OPTIONS` only.
- **Per-token rate limits:** Both the node (`DltViewModel` + `DtraPriceOracle.applyUpdateCadence`) and the HTTP API (`PriceOracleApiServer`) strictly cap updates to **1x / 24h** for `SAFETH` & `SFT`, and **every 2h** for `DTRA`.
- **CORS enabled:** `Access-Control-Allow-Origin: *` for browser/exchange dashboards.
- **Headers:** `X-Content-Type-Options: nosniff`, `Cache-Control: public, max-age=86400` for `SAFETH`/`SFT` endpoints, `max-age=7200` for `DTRA`/`prices`/`ticker`.
- **No secrets or PII:** Returns public token reference prices and supply metadata only.
