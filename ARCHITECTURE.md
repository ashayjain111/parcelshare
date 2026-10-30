# ParcelShare architecture

A short tour for engineers: what the system is made of, how a parcel moves through it, and the decisions that matter.

## The shape of the system

```mermaid
flowchart LR
  subgraph Browser
    SPA["React 19 SPA<br/>(installable PWA)"]
  end
  subgraph Vercel
    CDN["Static hosting + edge cache"]
  end
  subgraph Render["Render (Docker)"]
    API["Spring Boot 3.5 API<br/>JWT, rate limiting, OpenAPI"]
    JOBS["@Scheduled jobs<br/>auto-release, expiry, cleanup"]
  end
  DB[("PostgreSQL on Neon<br/>Flyway-managed schema")]
  MAIL["SMTP (Brevo)"]
  DL["DigiLocker via API Setu<br/>(OAuth 2 + PKCE)"]

  SPA -- "static files" --> CDN
  SPA -- "REST / JSON" --> API
  API --> DB
  JOBS --> DB
  API -- "async mail" --> MAIL
  API -- "identity (optional)" --> DL
```

Everything runs on free tiers. A GitHub Actions cron pings the API every 10 minutes so the free server rarely sleeps.

## The life of a parcel

```mermaid
stateDiagram-v2
  [*] --> REQUESTED: sender books a trip
  REQUESTED --> ACCEPTED: traveller accepts
  REQUESTED --> REJECTED
  REQUESTED --> CANCELLED
  ACCEPTED --> HANDED_OVER: one-time code + contents inspected
  ACCEPTED --> CANCELLED
  HANDED_OVER --> IN_TRANSIT
  IN_TRANSIT --> DELIVERED: recipient code
  IN_TRANSIT --> DELIVERY_FAILED
  DELIVERY_FAILED --> IN_TRANSIT
  DELIVERED --> [*]: payment released after the dispute window
  HANDED_OVER --> DISPUTED
  IN_TRANSIT --> DISPUTED
  DELIVERED --> DISPUTED
  DISPUTED --> RESOLVED: admin releases, refunds or splits
```

Transitions are explicit in `BookingStatus`; anything not listed is rejected. Every transition appends a tracking event.

## Backend modules (`com.parcelshare.*`)

| Package | Responsibility |
|---|---|
| `identity` | Accounts, JWT, profile, data export and deletion, public profiles, DigiLocker (`idp/`) |
| `trip`, `parcel` | Listings, the category/weight/value/keyword policy engine, traveller offers |
| `matching` | Hard SQL constraints, then a transparent 0-100 score (`MatchScorer`) |
| `booking` | The state machine and `BookingService` (row-locked mutations) |
| `custody` | Hash-chained tracking events, single-use handover and delivery codes |
| `payment` | `PaymentGateway` interface, mock gateway, double-entry ledger |
| `evidence` | Photo upload, server-side re-encoding (strips GPS), per-photo SHA-256 in the chain |
| `message` | Booking chat, unread counts, one notification per burst |
| `alert` | Route alerts, fan-out when a matching trip is posted |
| `notification` | In-app bell and email, after-commit event listener |
| `rating`, `dispute` | Bayesian-smoothed reputation, admin dispute resolution |
| `admin` | Verification queue, policy editor, analytics, audit log |
| `jobs` | Scheduled auto-release, request/listing expiry, evidence retention |

## Decisions worth knowing

- **Concurrency is handled in the database, not in hope.** Capacity is reserved with an atomic `UPDATE ... WHERE remaining >= ?`;
  booking mutations take a pessimistic row lock, so double-clicks and races cannot oversell a trip or double-pay.
- **Tamper-evident custody.** Each event stores the hash of the previous one (and of any photo). `Verify` recomputes the chain;
  editing history after the fact breaks it, so disputes are settled on evidence.
- **Money is a ledger, not a column.** Payments move through a state machine and every movement is a double-entry row.
  The gateway is an interface: the mock is used today, a real provider (for example Razorpay) is one class.
- **No secrets in the database.** Handover codes are stored as hashes; the recipient's delivery code is derived by HMAC, so nothing secret is persisted.
- **Privacy by default.** Public pages show only a short name ("Priya S."); contact details are shared only after a booking is accepted;
  accounts can be exported and deleted (anonymised, messages and alerts erased). From DigiLocker only the verified name and a pseudonymous id are kept.
- **Fail closed in production.** The app refuses to start on a real database with the development JWT secret or the default admin password (`ProductionGuard`).
- **Rate limiting that survives a proxy.** Client IPs come from forwarded headers, so one visitor cannot exhaust everyone's quota behind Render's proxy.
- **Schema as code.** Flyway migrations V1-V7; the same migrations run on H2 (tests) and PostgreSQL (production).

## Testing

`./mvnw test` runs 59 JUnit tests with full-stack HTTP calls (state machine, concurrency, privacy, identity, chat, alerts, analytics, rate limiting, the DigiLocker client against a fake server).
The suite also passes against real PostgreSQL via `TEST_DB_URL` (see README). CI runs the backend tests and the frontend build on every push.

## API documentation

Interactive OpenAPI docs are served at `/swagger-ui.html` (JSON at `/v3/api-docs`). Use **Authorize** with a token from `POST /auth/login`.

## Frontend

React 19 + TypeScript + Vite, Tailwind 4, React Router 7, TanStack Query. Every route is its own lazy chunk and the commonly visited ones
are prefetched when the browser is idle. The landing page's 3D story (react-three-fiber) is loaded only there and has a "calm motion" mode.
A service worker (`public/sw.js`) caches built assets and an offline shell; API calls are never cached.
