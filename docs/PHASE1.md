# Amantran — Phase 1 (Guided pilot)

Phase 1 is a free, Guided-only version of Amantran, piloted with one family wedding.
Invitations are sent from the host's own WhatsApp: the app prepares each message and
opens the chat, and the host taps Send. Nothing is ever sent automatically.

Out of scope for Phase 1: Auto mode (WhatsApp Business API), payments, Meta setup,
company registration.

## Decisions for Phase 1

- Product name: **Amantran**. Domain to be decided.
- Free during the pilot. Pricing is decided after the pilot.
- Guest-facing content in **English, Hindi and Gujarati**, selectable per group and per household.
- Cards are rendered in the browser (correct Gujarati and Devanagari shaping, no render server),
  then stored and served as the WhatsApp link preview.
- Database: Postgres through Drizzle. Embedded PGlite for local development; any hosted
  Postgres (Neon or Supabase) for the pilot via `DATABASE_URL`. Card images are stored in the
  database for the pilot (about 150 KB per household).
- Two Gujarati fonts (Hind Vadodara, Baloo Bhai) draw some joined letters as half-forms
  (ગ્ન reads like ગન), so they're labelled "simpler joins" and aren't the defaults.

## Checklist

### 1. Setup
- [x] `D:\Amantran`, git repo, private GitHub repo `amantran`
- [x] README and this plan

### 2. Foundation
- [x] Next.js 16, TypeScript, Tailwind 4
- [x] Drizzle schema and migrations (PGlite locally, hosted Postgres for the pilot)
- [x] Sign-in: dev login locally, Google sign-in for the hosted pilot, optional email allow-list

### 3. Events and functions
- [x] Couple, hosts (in three languages), default language, RSVP deadline, host's WhatsApp
- [x] Functions with date, time, venue, map link, dress code; presets with Hindi and Gujarati names

### 4. Guest import
- [x] CSV, Excel (.xlsx), vCard, paste, manual entry, Android contact picker
- [x] Phone normalization (+91 default) and number statuses; numbers encrypted at rest
- [x] Duplicate detection (by number, across the whole event)

### 5. Households and names
- [x] Salutation builder (Shri/Smt., bhai/ben/ji, "& Family")
- [x] Rule-based flags (qualifiers, initials, relationship-only names, business names, emoji)
- [x] Review grid with keyboard flow, bulk edits, merge, Hindi/Gujarati script name lines
- [ ] Optional AI name suggestions — **deferred** until the pilot shows the rules aren't enough

### 6. Groups and languages
- [x] Groups with name style, language (English, Hindi, Gujarati) and default functions
- [x] Per-household language override
- [x] Households × functions matrix

### 7. Card designer
- [x] Upload a card, draw the name and functions boxes
- [x] Fonts for Latin, Devanagari and Gujarati
- [x] Auto-fit and stress previews (longest real name, Gujarati, Hindi, long, short)
- [x] Two simple starter cards for families without a designed card
- [x] Browser rendering and storage of final cards and link-preview images

### 8. Message templates
- [x] Ready-made templates in English, Hindi and Gujarati
- [x] Per-group versions, placeholders and a live preview per household

### 9. Invitation page and RSVP
- [x] Private link per household, in the household's language
- [x] Invited functions only; RSVP per function with adults and children
- [x] Calendar file (.ics); Open Graph card preview; "message the family" button

### 10. Review and approval
- [x] Checklist, problems with links to fix them, and a frozen message per household
- [x] Re-approval updates unsent households only

### 11. Guided send queue
- [x] Open WhatsApp (app or Web) with the message typed in; auto-advance on return
- [x] Skip, Not on WhatsApp, Mark as sent, Undo; resume on any device; break reminder every 50

### 12. RSVP dashboard
- [x] Headcount per function; host can record phone replies; CSV and Excel export

### 13. Privacy
- [x] Masked numbers, delete event, daily auto-delete 30 days after the last function

### 14. Testing and pilot readiness
- [x] Unit tests: phone handling, name rules, text fitting, import parsers, messages, calendar, clean-up
- [x] Browser check of the full flow on a test wedding
- [x] Deploy guide for the pilot ([DEPLOY.md](DEPLOY.md))
- [ ] Real-phone check: WhatsApp link preview on Android and iPhone (see DEPLOY.md)
- [ ] Native speaker review of the Hindi and Gujarati text
