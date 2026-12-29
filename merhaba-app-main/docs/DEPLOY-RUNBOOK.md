# Deploy runbook (research only, nothing signed up or deployed)

Needs: Node 20+ web service with WebSocket, Postgres, HTTPS, one instance. Facts below come from the owners' pages on 5 Dec 2026. Free tiers change; recheck before use.

## Recommended free combo (unverified end to end)
**Server: Render free web service. Database: Neon free Postgres.**
- Render free web service: 750 instance hours/month (enough for one service), no credit card per render.com/hosting/nodejs, TLS included, WebSocket supported. Spins down after 15 min without HTTP requests or incoming WebSocket messages, wakes in about 1 minute; outbound SMTP ports blocked; if monthly outbound bandwidth runs out with no payment method, services are suspended rather than billed. https://render.com/docs/free
- Do NOT use Render's free Postgres: it expires 30 days after creation, then is deleted after 14 more days. 1 GB. https://render.com/docs/free
- Neon free: 1 GB storage and 100 CU-hours compute per project per month, scale to zero. https://neon.com/faqs/free-plan-limits-and-quotas . I did not verify whether sign-up needs a card.
- Cost: 0 as long as you stay in these limits. Cold starts mean the first user waits about a minute, and the in-memory matching queue is lost on every spin down.

## Other options checked
| Option | Free? | Catch | Source |
|---|---|---|---|
| Koyeb free instance | 512 MB, 0.1 vCPU, 1 free Postgres (5 h active, 1 GB) | Card required at signup per a third-party page (tahoo.tech, not owner); scales to zero after 1 h | https://www.koyeb.com/docs/reference/instances |
| Fly.io | $1 credit, no card; $5/month usage once a card is added | Real use needs a card, billed beyond credit | https://docs.fly.io/about/free-plan |
| Supabase free Postgres | 2 free projects, 0.5 GB each | Paused after 7 days of low activity | https://supabase.com/docs/guides/platform/free-project-pausing |
| Oracle Cloud Always Free VM | Always Free tier exists | Sign-up requires a credit card for verification | https://docs.oracle.com/en-us/iaas/Content/GSG/Tasks/signingup_topic-Sign_Up_for_Free_Oracle_Cloud_Promotion.htm |

Not recommended for the final product: any free tier that sleeps. Random video chat needs an always-on socket. The first paid step is likely a small always-on instance; flag to Ahmad before any card.

## Steps (when Ahmad approves signing up)
1. Create a private GitHub repo from ~/dev/merhaba (or deploy by Render's git or Docker option). Do not commit .env, keystores.
2. Neon: create project, copy the connection string (with sslmode=require).
3. Run migrations once from any machine with Node: `cd apps/server && npm ci && npm run build && DATABASE_URL=... npm run migrate:prod`.
4. Render web service: root directory apps/server, build `npm ci && npm run build`, start `npm start`, health check path /v1/health.
5. Environment variables (set in the dashboard, never in git): NODE_ENV=production, DATABASE_URL, GOOGLE_WEB_CLIENT_ID, JWT_SECRET (random 48+ chars), TRUST_PROXY=true, ICE_SERVERS_JSON (Metered free TURN, 500 MB), FCM_SERVICE_ACCOUNT_JSON (optional, after Firebase).
6. Google Cloud console (project liqa-app-515718): create Android OAuth client for com.marhaba.app with the signing SHA-1; web client id goes into GOOGLE_WEB_CLIENT_ID.
7. Build the app with MERHABA_API_URL set to the https URL (currently empty in the APK).
8. Create the first admin account directly in the database (deferred by decision). Enable TOTP.
9. Admin UI: `cd apps/admin && npm run build`, host dist/ as a static site (Render static sites are free per render.com/docs/free) and keep it on a URL you do not share.
10. Smoke test with two real phones before anyone else.

## Backups and ops
Neon free keeps limited history; export with pg_dump weekly to private Drive. Watch Render bandwidth and Neon CU-hours.
