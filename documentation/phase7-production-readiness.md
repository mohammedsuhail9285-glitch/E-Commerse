# ShopSphere 2.0 — Phase 7 Production Readiness

## Classification

**READY WITH LIMITATIONS**

The repository has passed local migration, concurrency, backend, frontend, security, and mocked browser verification. Production Razorpay, Cloudinary, Docker image execution, and remote deployment remain externally unverified.

## Production Configuration Matrix

| Variable | Required | Safe default | Notes |
|---|---|---|---|
| `DB_URL` | Yes | None | PostgreSQL-only JDBC URL |
| `DB_USERNAME` | Yes | None | Dedicated application database account |
| `DB_PASSWORD` | Yes | None | Never commit or log |
| `JWT_SECRET` | Yes in production | None | At least 32 bytes/256 bits |
| `JWT_COOKIE_SECURE` | Yes in HTTPS production | `true` in prod profile | |
| `JWT_COOKIE_SAME_SITE` | Yes in cross-site production | `None` in prod profile | Requires secure cookies |
| `JWT_REQUIRE_PERSISTENT_SECRET` | Yes in production | `true` in prod profile | |
| `CORS_ALLOWED_ORIGINS` | Yes | None | Explicit HTTPS origins only in production; no wildcard or local origin |
| `RAZORPAY_KEY_ID` | For Razorpay | None | Test key for sandbox; no live key in CI |
| `RAZORPAY_KEY_SECRET` | For Razorpay | None | Backend only |
| `RAZORPAY_WEBHOOK_SECRET` | For webhooks | None | Backend only |
| `CLOUDINARY_CLOUD_NAME` | For uploads | None | Isolated account or sandbox |
| `CLOUDINARY_API_KEY` | For uploads | None | Backend only |
| `CLOUDINARY_API_SECRET` | For uploads | None | Backend only |
| `FORWARD_HEADERS_STRATEGY` | Behind proxy | `native` in prod | Configure trusted proxies |

## Routing and Security Requirements

- Frontend API base URL must point to the deployed backend `/api` path.
- Production CORS origins must be explicit and match the actual frontend origin exactly.
- `JWT_COOKIE_SECURE=true` is required for HTTPS production cookies.
- Cross-site frontend/backend cookies require `SameSite=None` and `Secure=true`.
- Login, registration, seller registration and mutating authenticated requests require CSRF where applicable.
- Razorpay webhooks use provider signature verification and are excluded from browser CSRF protection.
- Production startup rejects missing or weak JWT secrets and invalid `SameSite=None` cookie combinations.

## Database Migration and Backup Checklist

1. Use only an approved PostgreSQL production/staging database.
2. Capture a verified database backup and test restore access before migration.
3. Apply Flyway migrations V1–V10 in order.
4. Use `spring.jpa.hibernate.ddl-auto=validate`.
5. Verify migration history and JPA startup.
6. Verify stock, payout, legacy backfill and order-splitting invariants against a restored staging copy.
7. Do not run migrations against Neon or remote databases from this local Phase 7 process.

### Rollback

- Keep the previous application image available.
- Flyway V1–V10 have forward migrations but no tested automatic rollback migrations.
- Database rollback requires a pre-migration backup or a separately reviewed reverse migration plan.
- Restore the previous application binary first only after database compatibility is confirmed.
- Never drop or truncate application data as a generic rollback.

## Payment and Cloudinary Requirements

### Razorpay

- Use test/sandbox credentials for verification.
- Never require live credentials in unit or CI tests.
- Verify server-calculated INR paise amounts.
- Verify HMAC signatures and duplicate webhook event handling.
- Live capture/refund behavior is not verified until an approved sandbox account is supplied.

### Cloudinary

- Use an isolated sandbox account and dedicated folders.
- Never use production assets in automated tests.
- Preserve private delivery settings for seller KYC documents.
- Verify upload, replacement, deletion and provider/database consistency in an approved account.

## Health and Incident Response

- Liveness: `GET /api/health/live`
- Readiness: `GET /api/health/ready`
- Combined safe health: `GET /api/health`
- Actuator liveness: `/actuator/health/liveness`
- Actuator readiness: `/actuator/health/readiness`
- Readiness returns HTTP 503 when database connectivity is unavailable.
- Health payloads do not expose database URLs, credentials or internal exception details.
- Docker can use the live endpoint as its container health probe.

### Incident Checks

1. Check liveness and readiness.
2. Verify PostgreSQL reachability and pool status.
3. Check application logs for request, provider or migration failures.
4. Verify Flyway migration history.
5. Check payment reservation expiry and refund reconciliation.
6. Check Cloudinary/KYC upload errors.
7. Roll back only after database compatibility and backup validation.

## Go/No-Go Checklist

- [ ] Isolated PostgreSQL migration and concurrency evidence available
- [x] Backend suite passes locally
- [x] Frontend tests, lint and build pass locally
- [x] Mocked browser smoke suite passes locally
- [ ] GitHub-hosted CI run passes
- [ ] Security matrix and secret scan pass
- [ ] Production JWT secret is set
- [ ] CORS origins match deployment routing
- [ ] Secure cookie settings match HTTPS deployment
- [ ] Database backup/restore was tested
- [ ] Razorpay sandbox verification is complete
- [ ] Cloudinary sandbox verification is complete
- [ ] Docker image and readiness behavior are verified
- [ ] Rollback owner and procedure are approved

## Known Limitations

- Live Razorpay sandbox and live Cloudinary sandbox accounts were not supplied.
- Docker CLI was unavailable locally, so Docker image execution was not tested.
- Browser journeys use deterministic mocked APIs and do not replace real provider or database E2E tests.
- GitHub-hosted CI execution was not available locally; the workflow exists but has not been verified by a hosted run.
- Backend dependency CVE scanning is represented through CI dependency review; no local CVE database was executed.
- Automated security checks do not replace a penetration test or formal compliance review.
