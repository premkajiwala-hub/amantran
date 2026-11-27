# Amantran

Send your wedding invitation card to every guest on WhatsApp, with each guest's name written on it, one tap
per guest.

1. **Card:** upload your own card (photo or PDF). AI reads the couple, the functions and where the guest's
   name goes. Drag the name box if needed; the card itself is never edited.
2. **Guests:** pick guests from the phone's contacts (WhatsApp users are marked) or add them by hand.
3. **Names:** names are cleaned ("Prem College" → "Prem"); odd names and duplicates are flagged; Shri, Smt.,
   bhai, ben and "& Family" are one tap. Optionally write names in Gujarati or Hindi letters.
4. **Functions:** untick functions a guest isn't invited to; fill the card's other blanks per guest.
5. **Message:** English, Hindi or Gujarati, with `{name}` for each guest.
6. **Send:** WhatsApp opens on each guest's chat with their card and message ready; the host taps Send.

It's an Android app (Capacitor) plus one small server function that reads cards with Claude.
See [docs/SETUP.md](docs/SETUP.md) to run the pilot and [docs/PHASE1.md](docs/PHASE1.md) for the plan.

## Develop

```bash
npm install
npm run dev        # http://localhost:3000, with sample contacts
npm test
npm run android:apk
```

For card reading during development, put `ANTHROPIC_API_KEY` and `PILOT_CODE` in `.env.local`
(see `.env.example`).

| Folder | What's in it |
| --- | --- |
| `src/screens` | The six steps, settings and the phone check |
| `src/lib` | Name rules, phone checks, text fitting, card drawing, messages, storage |
| `src/native` | Bridge to the Android code (and a browser stand-in) |
| `android/.../AmantranPlugin.java` | Contacts reader and WhatsApp sender |
| `api` | Card reading and name conversion (Vercel functions, Claude) |
