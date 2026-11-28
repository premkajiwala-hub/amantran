# Amantran

Send your wedding invitation card to every guest on WhatsApp, with each guest's name written on it, one tap
per guest.

1. **Card:** choose your own card (photo or PDF). Drag a sample name onto the blank once; every guest's name
   goes in that spot. Long names shrink or wrap to fit. The card itself is never edited.
2. **Guests:** pick guests from the phone's contacts (WhatsApp users are marked), type them, paste a list, or
   import a .vcf / .csv file.
3. **Names:** names are cleaned ("Prem College" → "Prem"); odd names and duplicates are flagged; Shri, Smt.,
   bhai, ben and "& Family" are one tap. Optionally write names in Gujarati or Hindi letters (AI).
4. **Functions & groups:** add functions, put guests in groups (Family, Friends…) that decide which functions
   they're invited to and how many people are invited (whole family, 2…).
5. **Message:** English, Hindi or Gujarati. Tags like `{name}` and `{couple}` explain themselves and ask for
   their value; bold, italic and strikethrough use WhatsApp's own formatting.
6. **Send:** WhatsApp opens on each guest's chat with their card and message ready; the host taps Send.
   A floating panel over WhatsApp confirms "Sent" and opens the next guest. Any guest's card or message can
   be edited for them alone.

It's a native Android app (Kotlin, Jetpack Compose) plus an optional server function that reads cards with
Claude. Without the server, the host places the name and types the details by hand.
See [docs/PHASE1.md](docs/PHASE1.md) for the plan.

## Develop

Needs the Android SDK and a JDK 21 (both come with Android Studio), and Node 22 for the scripts.

```bash
npm install
npm run android:test      # unit tests
npm run android:apk       # debug build  -> apk/amantran-debug.apk
npm run android:release   # signed build -> apk/amantran-v<version>.apk (needs android/keystore.properties)
npm run typecheck         # the card-reading server
```

Or open the `android` folder in Android Studio.

| Folder | What's in it |
| --- | --- |
| `android/app/src/main/java/com/amantran/app/ui` | The six steps, the name placer, contacts picker and settings |
| `.../logic` | Name rules, phone checks, text fitting, messages, list imports (unit-tested) |
| `.../platform` | Card drawing and fonts, opening photos/PDFs, contacts reader, WhatsApp sender |
| `.../data` | Saving the project on the phone, and the card-reading client |
| `api` | Card reading and name conversion (Vercel functions, Claude) |

The release key (`android/keystore/`, `android/keystore.properties`) is never committed. Keep a backup:
without it, updates can't be installed over the existing app.
