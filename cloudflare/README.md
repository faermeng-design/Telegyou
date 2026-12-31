# Telegyou Cloudflare Edge & Off-Site D1 Backup

This Worker (`telegyou-edge.faermeng.workers.dev`) splits high-frequency read traffic, image delivery, and disaster-recovery backups off Supabase so both platforms stay comfortably inside their Free Plan limits without paid subscriptions.

## Responsibilities

1. **Public Read Cache (`GET /v1/snapshot`, `/v1/badges/*`, `/v1/stats`, `/v1/community-banners`)**
   - Calls Supabase PostgREST RPC `public.public_edge_snapshot()` on cache miss (0 Edge Function invocations, 0 Auth calls) and caches at Cloudflare Edge (`caches.default`, `ETag` / `304 Not Modified`, `stale-while-revalidate`).
   - Mirrors the latest snapshot into Cloudflare D1 (`mirror_state`) for automatic failover if Supabase is ever unreachable.
2. **Static & Storage Asset CDN (`/static/badges/*`, `/assets/badge-assets/*`, `/assets/banners/*`, `/b/:id`, `/bv/:id`)**
   - Serves optimized badge icons from `public/static/badges/` and caches Supabase Storage / profile banners on Cloudflare's free unlimited-egress CDN.
3. **Automatic Off-Site Backups in Cloudflare D1 (`telegyou-backups`)**
   - Cron Trigger `0 */6 * * *` runs every 6 hours:
     - Keeps Supabase Free active (preventing the 7-day inactivity pause).
     - Cleans expired link codes and old quest receipts (>14 days) via `public.edge_backup_export()`.
     - Verifies backup integrity and mirrors permanent Telegram-ID entitlements (`mirror_telegram_entitlements`), profiles (`mirror_telegram_profiles`), and quest progress (`mirror_telegram_quests`), plus point-in-time full JSON snapshots (`backup_snapshots`, retained 14 days @ 6h + daily for 180 days).
   - Owner endpoints (authenticated via Supabase `badge_admins`):
     - `POST /v1/admin/backup` — trigger an immediate D1 backup.
     - `GET /v1/admin/backups` — inspect snapshot count and mirrored row totals.
     - `GET /v1/admin/backups/latest` — download full JSON snapshot.

## Deployment

```bash
cd cloudflare
npx wrangler secret put SUPABASE_EDGE_TOKEN
npx wrangler deploy
```
