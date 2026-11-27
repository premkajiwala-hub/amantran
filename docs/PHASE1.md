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
  Postgres (Neon or Supabase) for the pilot via `DATABASE_URL`.

## Checklist

### 1. Setup
- [x] `D:\Amantran`, git repo, private GitHub repo `amantran`
- [ ] README and this plan

### 2. Foundation
- [ ] Next.js, TypeScript, Tailwind
- [ ] Drizzle schema and migrations (PGlite locally, hosted Postgres for the pilot)
- [ ] Sign-in: dev login locally, Google sign-in for the hosted pilot

### 3. Events and functions
- [ ] Couple, hosts, default language, RSVP deadline
- [ ] Functions with date, time, venue, map link, dress code; presets

### 4. Guest import
- [ ] CSV, Excel, vCard, paste, manual entry, Android contact picker
- [ ] Phone normalization (+91 default) and number statuses
- [ ] Duplicate detection

### 5. Households and names
- [ ] Salutation builder (Shri/Smt., bhai/ben/ji, "& Family")
- [ ] Rule-based flags (qualifiers, initials, relationship-only names, business names)
- [ ] Review grid with keyboard flow, bulk edits, merge, find and replace
- [ ] Optional AI name suggestions (off unless an API key is set)

### 6. Groups and languages
- [ ] Groups with name style, language (English, Hindi, Gujarati) and default functions
- [ ] Per-household language override
- [ ] Households × functions matrix

### 7. Card designer
- [ ] Upload a card, draw the name box
- [ ] Fonts for Latin, Devanagari and Gujarati
- [ ] Auto-fit and stress previews
- [ ] Browser rendering and storage of final cards and link-preview images

### 8. Message templates
- [ ] Ready-made templates in English, Hindi and Gujarati
- [ ] Placeholders and live preview per household

### 9. Invitation page and RSVP
- [ ] Private link per household, in the household's language
- [ ] Invited functions only; RSVP per function with headcount
- [ ] Calendar file; Open Graph card preview

### 10. Review and approval
- [ ] Pre-send checklist and frozen snapshot

### 11. Guided send queue
- [ ] Open WhatsApp with the message typed in; auto-advance on return
- [ ] Skip, Not on WhatsApp, Undo; resume on any device

### 12. RSVP dashboard
- [ ] Counts per function; CSV and Excel export

### 13. Privacy
- [ ] Masked numbers, delete event, auto-delete 30 days after the last function

### 14. Testing and pilot readiness
- [ ] Unit tests: name rules, phone handling, text fitting
- [ ] Browser check of the full flow
- [ ] Deploy guide for the pilot
