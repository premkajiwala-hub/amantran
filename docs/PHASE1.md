# Amantran — Phase 1 (Guided pilot), revised

**Goal:** deliver a personalized invitation card photo and message to as many guests as possible, as fast as possible.
The host uploads their own card, picks guests from their contacts, fixes names, and then sends each guest
their card with their name on it, with one tap per guest in WhatsApp.

Decisions (27 Nov 2026):

- **Android app** for the pilot. Only an Android app can open a guest's WhatsApp chat with the card photo
  attached and the message typed in. iPhones are not supported in the pilot.
- **No RSVP.** The message is the card photo plus text.
- **No event setup, no card designer.** The app reads everything from the uploaded card. The card itself is never edited
  or created in the app; the app only writes each guest's name (and any other guest blanks) onto it.
- **No sign-in for the pilot.** Contacts come from the phone itself (WhatsApp has no sign-in or contacts access for other apps).
  Google sign-in can come later, for backup across phones.
- **Everything stays on the phone** (contacts, names, cards). Only the card image is sent to Amantran's server, which asks an AI to read it.

## The six screens

1. **Upload your card** (photo or PDF; for a PDF with several pages, pick the page with the name blank).
   - **Place the name once:** drag a sample name onto the blank (or tap where it goes), set its size, width,
     colour and font. Every guest's name goes in that same spot; long names shrink or wrap to fit.
   - Other blanks (e.g. "sahparivar", number of persons) can be added as extra text boxes.
   - Couple's names, host and functions are typed in, or read by AI when the optional server is set up.
2. **Contacts.** With permission, the phone's contacts load; those on WhatsApp are marked. Pick invitees
   (search, "select all on WhatsApp") or add someone by name and number.
3. **Names.** Names are cleaned automatically ("Prem College" → "Prem"). Awkward names and duplicates
   (same number twice, same name with different numbers) are flagged. Every name and number is visible and editable,
   with quick buttons for Shri / Smt., bhai / ben and "& Family". Optional: convert names to Gujarati or Hindi letters (AI), then check them.
4. **Functions.** Everyone is invited to every function on the card by default; untick per guest or for a selection.
   Fill per-guest blanks found on the card (e.g. "Family" or "4").
5. **Message.** Pick the English, Hindi or Gujarati message (already filled with the couple's names and dates from the card),
   edit it, and preview it for any guest. `{name}` is replaced with each guest's name.
6. **Send.** The final list in order. Tap **Start sending**: WhatsApp opens on the first guest's chat with their card photo
   and message ready, you tap Send, come back, and the next guest is ready. Progress is saved; skip, undo and
   "not on WhatsApp" are one tap.

## How it's built

- **Native Android app in Kotlin with Jetpack Compose** (rebuilt from the Capacitor version in v0.3.0 for real
  buttons, back navigation and smoother screens). It includes:
  - a contacts reader that also marks contacts who are on WhatsApp (from WhatsApp's own entries in the phone's contacts);
  - a WhatsApp sender that opens a specific chat with the card photo and caption.
- Cards are drawn on the phone with the same code for the preview and the sent picture; Gujarati, Hindi and
  English fonts are built into the app, so it works offline.
- **Card reading (optional):** a small server function (Vercel) sends the card image to Claude, which returns the
  functions, the couple's names and the blanks' positions. It needs an Anthropic API key and a pilot access code.
  Without it, everything is done by hand in the app.
- **Install:** share the APK file with relatives; Android asks once to allow installing it.

Reused from the first version: phone number checks, name-cleaning rules, text fitting, card drawing,
message templates, and CSV/vCard import (as a manual fallback).
Removed (kept in git history under the tag `web-prototype`): web event setup, card designer and starter cards,
groups, RSVP and invitation pages, server database, web sign-in.

## Risks, tested first

| Risk | If it happens |
| --- | --- |
| Opening a specific WhatsApp chat with a photo uses an undocumented WhatsApp option | Fall back to WhatsApp's share screen with the guest's name ready to search (2–3 extra taps) |
| AI puts the name spot slightly off on unusual cards | Drag the name to the right place once; every guest's card follows |
| WhatsApp marks are missing in a phone's contacts | All contacts are shown; numbers not on WhatsApp are caught when sending |

## Build order (a commit after each step)

- [x] Tag the old version; set up the Android app (Vite, React, Tailwind, Capacitor) and build a test APK.
- [x] Native parts: contacts reader and WhatsApp sender, with a "Check this phone" screen.
- [x] Card reading: server functions with Claude (card reading, name conversion), upload screen, confirm the name spot and functions, "fill in by hand" fallback.
- [x] Contacts screen and manual add (plus .vcf/.csv files and pasted lists).
- [x] Names screen: cleaning, duplicates, editing, quick Shri / Smt. / bhai / ben / & Family, optional Gujarati/Hindi letters.
- [x] Functions and per-guest blanks screen.
- [x] Message screen in three languages, with live card and message preview.
- [x] Final list and sending flow, with undo, skip and "pick the chat in WhatsApp".
- [x] Unit tests (59) and a setup guide.
- [x] v0.3.0: rebuilt as a native Kotlin app; name placed once by dragging; fixed the freeze after choosing a card;
  back arrow, Back/Next buttons and the phone's back button on every screen. 27 unit tests.
- [ ] **On a real phone:** contacts with WhatsApp marks, and a card photo opening in the right chat.
- [ ] **With your Claude key:** card reading on the real card, and name conversion.

## Needed from you

- An Android phone with WhatsApp, to test steps 2 and 8 (install the APK or connect with USB debugging).
- An Anthropic API key at step 3, which you'll paste into Vercel yourself.
