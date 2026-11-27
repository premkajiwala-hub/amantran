# Amantran

Personalized wedding invitations on WhatsApp, with every guest's name on their card and an RSVP page per household.

Phase 1 is a free, **Guided** pilot: Amantran prepares each household's card and message and opens WhatsApp with the message typed in; the host taps Send. Nothing is sent automatically. See [docs/PHASE1.md](docs/PHASE1.md) for the plan.

## Run locally

Requirements: Node.js 22 or newer.

```bash
npm install
npm run dev
```

Open http://localhost:3000 and choose **Continue as test host**. Local data lives in `.data/` (an embedded Postgres database), which is git-ignored. Delete that folder to start fresh.

## Scripts

| Command | What it does |
| --- | --- |
| `npm run dev` | Start the app at http://localhost:3000 |
| `npm test` | Run unit tests |
| `npm run typecheck` | Type-check the project |
| `npm run lint` | Lint the project |
| `npm run db:generate` | Create a migration after changing `src/db/schema.ts` |
| `npm run db:migrate` | Apply migrations to the database in `DATABASE_URL` |

## Configuration

Copy `.env.example` to `.env.local` to change settings. Nothing is required for local development. Hosting the pilot needs `APP_URL`, `APP_SECRET`, `DATABASE_URL` and Google sign-in keys.
