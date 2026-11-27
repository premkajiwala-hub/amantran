# Setting up the Amantran pilot

1. **Install the app** on your Android phone (5 minutes).
2. **Step 1 — check your phone:** contacts load and WhatsApp opens with a card attached (5 minutes).
3. **Step 2 — turn on card reading:** a Claude API key and a free Vercel server (20 minutes).

Without step 2 the app still works: on the Card step choose **Fill in by hand instead**, drag the name box
onto the card's blank, and type the functions yourself.

---

## Install the app

The latest version is on GitHub: **Releases → v0.2.0 → amantran-v0.2.0.apk**
(https://github.com/premkajiwala-hub/amantran/releases/latest).

**Option A — download on the phone**

1. On the phone, open the link above in Chrome and sign in to GitHub (the repository is private).
2. Tap **amantran-v0.2.0.apk** under *Assets*. Chrome may say the file can be harmful: tap **Download anyway**.
3. Open the download. Android asks to allow installs from Chrome: **Settings → Allow from this source**, then go back.
4. Tap **Install**. If Play Protect warns about an unknown app: **More details → Install anyway**.

**Option B — send it from your PC**

1. Send `D:\Amantran\apk\amantran-v0.2.0.apk` to yourself: WhatsApp's *Message yourself* chat, Google Drive, or a USB cable.
2. Open the file on the phone and follow steps 3–4 above (allow installs from WhatsApp, Drive or Files).

If you installed the earlier test build (`amantran-debug.apk`), uninstall it first: it was signed with a
different key, so Android won't install the release over it.

Relatives install it the same way. Works on Android 7 and newer; iPhones aren't supported in the pilot.

---

## Step 1 — check your phone

Open Amantran → **⚙ (top right) → Check this phone**.

1. **WhatsApp:** should say *installed*. If you have both WhatsApp and WhatsApp Business, pick which one sends.
2. **Read my contacts:** allow access when asked. Expect something like *"612 contacts with numbers; 430 marked as on WhatsApp"*.
   - *"WhatsApp marks not available"* means this phone doesn't expose them. Everything still works; contacts just aren't marked.
3. **Send a test card to yourself:** type your own number, tap **Open my chat with the test card**.

| What happens | What it means |
| --- | --- |
| WhatsApp opens **on your own chat**, test card attached, caption filled in | Perfect: one tap per guest works. Tap Send. |
| WhatsApp opens and **asks which chat** to send to | The direct option doesn't work on this phone. When sending, use **Pick the chat in WhatsApp** (search the name, tap, send). |
| Card attached but **no caption** | Tell me which phone and WhatsApp version; the caption may need a different approach. |
| Nothing opens / an error | Tell me the message shown. |

---

## Step 2 — turn on card reading

### 2a. Claude API key (Anthropic)

1. Go to **console.anthropic.com** and create an account.
2. **Billing → Add credits.** The minimum top-up (about US$5) reads roughly a hundred cards.
3. **API keys → Create key**, name it *Amantran*, and copy it (it starts with `sk-ant-`). It's shown only once.
4. Choose a **pilot code**: any word, e.g. `rita-parth-2026`. The app sends it with every card so strangers
   can't spend your credits.

Keep the key private: don't send it in chat, email or WhatsApp.

### 2b. Server on Vercel (free)

1. Go to **vercel.com** → **Sign up → Continue with GitHub**.
2. **Add New… → Project.** Under *Import Git Repository*, find **amantran**. If it isn't listed, click
   **Adjust GitHub App Permissions** and give Vercel access to that repository.
3. Click **Import**. Leave *Framework Preset* as **Vite** and the other settings as they are.
4. Open **Environment Variables** and add two:

   | Key | Value |
   | --- | --- |
   | `ANTHROPIC_API_KEY` | the key from 2a |
   | `PILOT_CODE` | your pilot code |

5. Click **Deploy** and wait about a minute.
6. Copy the address shown under **Domains**, e.g. `https://amantran-xyz.vercel.app`.

Changed a variable later? **Deployments → ⋯ → Redeploy** so it takes effect.

### 2c. Connect the app

1. In Amantran: **⚙ → Card reading**.
2. **Server address:** `https://amantran-xyz.vercel.app` (yours). **Pilot code:** your code.
3. Tap **Save and test**. You should see *"Saved. Card reading is ready."*
4. Go to the **Card** step and choose your real card. Reading takes about half a minute.

| Message | Fix |
| --- | --- |
| *The pilot code is wrong* | The code in the app must match `PILOT_CODE` on Vercel exactly. |
| *ANTHROPIC_API_KEY isn't set* / *PILOT_CODE isn't set* | Add it on Vercel, then Redeploy. |
| *The server's Claude API key is invalid* | Create a new key in the Anthropic console, update it on Vercel, Redeploy. |
| *Couldn't reach the card-reading server* | Check the address starts with `https://` and the phone has internet. |
| Card reading failed (400) | Usually no credits left: add credits in the Anthropic console. |

---

## Before inviting real guests

- [ ] On the Card step, check the dashed name box sits on the card's blank.
- [ ] Add yourself as a guest and send yourself the invitation first.
- [ ] Ask someone fluent to read the Hindi or Gujarati message.
- [ ] Send in sessions of 30–50 guests. WhatsApp doesn't publish a safe pace for personal accounts.

---

## For later: new versions

1. Raise `version` in `package.json` and `versionName`/`versionCode` in `android/app/build.gradle`.
2. Run `npm run android:release`; the APK appears in `apk/`.
3. Publish it as a new GitHub release. Installing it over the old app keeps the guest list.

**Back up `android/keystore/` and `android/keystore.properties`** (for example to Google Drive). They're the
app's signing key and are deliberately not on GitHub. Without them, a new version can't be installed over
the old one; people would have to uninstall first and would lose their guest lists.

To build the server address and pilot code into the APK (so relatives skip 2c), put them in
`.env.production.local` before building:

```
VITE_API_BASE=https://amantran-xyz.vercel.app
VITE_PILOT_CODE=rita-parth-2026
```

## Privacy

Contacts, guest names and numbers stay on the phone. Only the card image goes to your Vercel server and
on to Claude to be read. Messages are always sent by you, from your own WhatsApp.
