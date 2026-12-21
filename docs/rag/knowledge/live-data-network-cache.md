---
id: know-network-cache
title: Live Data Pipelines, Network Resilience, and Local Caching
kind: knowledge
domain: market
modules: [":core:network", ":core:database", ":core:common", ":data:market", ":data:coingecko", ":data:coinbase", ":data:rssfeeds"]
keywords: [ktor, okhttp, websocket, coingecko, coinbase, marketstreamhub, circuitbreaker, cache, listcache, fx, rate, rss, refresh, coordinator]
triggers: ["editing HTTP/WebSocket clients, MarketStreamHub, circuit breaker, FX conversion, or list caching"]
summary: Details Ktor OkHttp setup, NetworkCircuitBreaker, CoinGecko/Coinbase live streaming in MarketStreamHub, Room ListCacheStore, FX rates, and DataRefreshCoordinator.
last_verified: 2026-12-21
source_of_truth: ["core/network/src/main/java/br/com/terras/app/network/client/HttpClientFactory.kt", "core/network/src/main/java/br/com/terras/app/network/resilience/NetworkCircuitBreaker.kt", "data/market/src/main/java/br/com/terras/app/market/hub/MarketStreamHub.kt", "core/database/src/main/java/br/com/terras/app/database/cache/ListCacheStore.kt"]
related_ids: ["know-architecture-modules", "know-onchain-whales", "know-simbot"]
---

# Live Data Pipelines, Network Resilience, and Local Caching

Use this reference when changing API calls, WebSocket streams, FX conversion, or caching behavior.

## Networking & Resilience (`:core:network`)

- **HTTP Client**: Ktor `3.0.3` with the **OkHttp engine** (`ktor-client-okhttp`), GZip encoding, WebSockets, ContentNegotiation (`kotlinx.serialization`), and logging configured via `HttpClientFactory` and qualifiers in `NetworkQualifiers`.
- **Circuit Breaker**: `NetworkCircuitBreaker` guards upstream calls (CoinGecko, RSS, on-chain endpoints) against cascading retries/429 storms and triggers clean fallback to Room cache.
- **API Keys**: Public endpoints work out of the box. Optional `COINGECKO_API_KEY` / `COINGECKO_BASE_URL` live in `.env.example` / AI Studio Secrets and are injected via `BuildConfig` — never hardcoded and never placed in `local.properties`.

## Data Providers & Live Streaming (`:data:*`)

| Module | Key Services | Role |
| :--- | :--- | :--- |
| `:data:coingecko` | `CoinGeckoSimplePriceService`, `UsdFxRateService` | Spot prices, global metrics, metadata, RWA, FX USD->BRL rates |
| `:data:coinbase` | `AdvancedTradeWsProtocol`, `CoinbaseProductsService` | Coinbase Advanced Trade WebSocket framing and product catalog |
| `:data:market` | `MarketStreamHub`, `CoinWebSocketService`, `CoinbaseHistoricalCandlesService`, `CoinbaseMarketTradesService`, `CoinbaseOrderBookService`, `StreamingL2FrameParser` | Unified real-time price ticks, L2 Order Book streaming, 15m candles, and technical math |
| `:data:rssfeeds` | `CryptoRssFeedsService` | PT/EN crypto news RSS aggregation |

## Crucial Candle Integrity Invariant (`MarketStreamHub`)

- Live candle streams feeding confluence & SimBot **must never mix `1D` historical candles with `5m` live candles** — `MarketStreamHub` uses pure **`15m`** candles so ATR, EMA, and confluence levels remain mathematically consistent.

## Caching & Cross-Screen Refresh Coordination

- **List & Icon Cache (`:core:database`)**: `ListCacheStore` (`ListCacheEntity`) caches market/feed payloads in Room; `LocalCoinIconRepository` caches coin icon URLs/metadata for fast list & widget rendering.
- **Refresh Coordination (`:core:common`)**: `DataRefreshCoordinator` broadcasts refresh events across screens without tight coupling between feature ViewModels.

## See Also

- [17-Module Architecture Knowledge](./architecture-modules.md)
- [On-Chain, Order Book, Liquidity, and Whales Knowledge](./onchain-orderbook-whales.md)
