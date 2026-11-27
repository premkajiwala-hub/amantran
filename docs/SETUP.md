# Setting up the Amantran pilot

Three parts, about 30 minutes in all:

1. **The card-reading server** on Vercel (free), which asks Claude to read each uploaded card.
2. **The Android app (APK)**, built on your PC with the server's address inside it.
3. **Installing it** on your phone and relatives' phones.

Without the server the app still works: on the Card step choose **Fill in by hand instead**, drag the
name box onto the card's blank and type the functions yourself.

## 1. Card-reading server (Vercel)

1. Get a Claude API key at **console.anthropic.com** → API keys. Reading one card costs a few US cents.
2. Choose a **pilot code**: any word or number, e.g. `rita-parth-2026`. The app sends it with every card so
   strangers can't use your Claude budget.
3. Go to **vercel.com/new**, sign in with GitHub and import the private **amantran** repository.
4. Before deploying, open **Environment Variables** and add:

   | Name | Value |
   | --- | --- |
   | `ANTHROPIC_API_KEY` | your Claude API key |
   | `PILOT_CODE` | your pilot code |

5. Click **Deploy** and note the address, e.g. `https://amantran-xyz.vercel.app`.

Card reading uses Claude Opus 5.5, with Anthropic's automatic fallback model if a request is ever declined.

## 2. Build the APK

On your PC, in `D:\Amantran`, create a file named `.env.production.local` (it's never committed):

```
VITE_API_BASE=https://amantran-xyz.vercel.app
VITE_PILOT_CODE=rita-parth-2026
```

Then build:

```powershell
npm run android:apk
```

The app is written to `D:\Amantran\apk\amantran-debug.apk` (about 6 MB). The build finds the Android SDK
in `D:\Android\Sdk` and Java 21 automatically.

`VITE_PILOT_CODE` builds the code into the app so relatives don't have to type it. Leave it out to have
each person enter it under **Settings**.

## 3. Install on a phone

1. Send `amantran-debug.apk` to the phone (WhatsApp it to yourself, Google Drive, or a USB cable).
2. Open it on the phone. Android asks to **allow installing apps from this source**: allow it for that app
   (WhatsApp, Files or Drive). If Play Protect warns about an unknown app, tap **Install anyway**.
3. Open Amantran → **⚙ Settings → Check this phone**:
   - **Read my contacts** should show how many contacts are on WhatsApp.
   - **Open my chat with the test card**, with your own number, should open WhatsApp on your chat with a
     test card attached and the caption filled in. Tap Send.
   - If WhatsApp opens but asks which chat to send to, the direct chat option doesn't work on that phone.
     Use **Pick the chat in WhatsApp** while sending instead (two extra taps per guest).

## Before inviting real guests

- [ ] Upload the real card and check the name box on the Card step.
- [ ] Add yourself as a guest and send yourself the invitation first.
- [ ] Ask someone fluent to read the Hindi or Gujarati message.
- [ ] Send in sessions of 30–50 guests. WhatsApp doesn't publish a safe pace for personal accounts.

## Privacy

Contacts, guest names and numbers never leave the phone. Only the card image is sent to the server, and from
there to Claude, to be read. Messages are always sent by the host, from their own WhatsApp.
