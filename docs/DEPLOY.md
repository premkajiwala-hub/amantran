# Putting Amantran online for the pilot

About 30 minutes, all on free plans: Vercel hosts the app, Neon (added from inside Vercel) is the database, and Google handles sign-in. Database tables are created automatically on every deploy.

You'll create accounts and paste secrets yourself; nothing here needs a credit card.

## Step 1: Put the site on Vercel (5 min)

1. Go to **vercel.com/new** and sign in with GitHub.
2. Under *Import Git Repository*, allow Vercel to see the private **amantran** repository, then click **Import**.
3. Leave every setting as it is and click **Deploy**.
4. When it finishes, note the site address, e.g. `https://amantran-xyz.vercel.app`. The page will say sign-in isn't set up yet; that's expected.
5. **Settings → Functions → Function Region**: choose **Mumbai, India (bom1)** and save.

## Step 2: Add the database (3 min)

1. In the project, open **Storage → Create Database → Neon (Serverless Postgres)**.
2. Pick the region closest to India (Singapore, or Mumbai if listed) and the free plan.
3. Connect it to the project for **all environments**. Vercel adds `DATABASE_URL` for you.

Storage estimate: each household's card and preview take about 150 KB, so a 500-household wedding uses about 75 MB of the free 0.5 GB.

## Step 3: Create the two secrets (1 min)

In the `D:\Amantran` folder on your computer:

```powershell
npm run secrets
```

This creates `.env.deploy.local` (never committed). Open it and keep it private. **Never change `APP_SECRET` after guests are imported**: phone numbers are encrypted with it.

## Step 4: Google sign-in (10 min)

1. Go to **console.cloud.google.com** and create a project named *Amantran*.
2. Open **Google Auth Platform** (older screens call it *OAuth consent screen*) and click **Get started**:
   - App name *Amantran*, your email as support and contact email.
   - Audience: **External**.
3. **Audience → Test users**: add the Gmail address of every host who'll use the pilot (up to 100). Leaving the app in *Testing* means Google doesn't need to review it.
4. **Clients → Create client → Web application**:
   - Authorized redirect URI: `https://<your-site>.vercel.app/auth/google/callback`
5. Copy the **Client ID** and **Client secret**.

## Step 5: Add the settings in Vercel (5 min)

**Settings → Environment Variables**, for all environments:

| Name | Value |
| --- | --- |
| `APP_URL` | your site address, e.g. `https://amantran-xyz.vercel.app` |
| `APP_SECRET` | from `.env.deploy.local` |
| `CRON_SECRET` | from `.env.deploy.local` |
| `GOOGLE_CLIENT_ID` | from step 4 |
| `GOOGLE_CLIENT_SECRET` | from step 4 |
| `ALLOWED_EMAILS` | hosts' Gmail addresses, comma-separated (same as the test users) |

Then **Deployments → ⋯ on the latest → Redeploy**. This deploy also creates the database tables.

## Step 6: Check it end to end

- [ ] Open the site and **Continue with Google**.
- [ ] Create the wedding, add yourself as a guest, approve, and send yourself the invitation from the send queue.
- [ ] On an Android phone and an iPhone: the card shows as the link preview in WhatsApp, and the invitation page and RSVP work.
- [ ] Someone fluent reads the Hindi and Gujarati messages and invitation page.
- [ ] Send the first 20–30 invitations to close family, then continue in sessions.

## If something goes wrong

| What you see | Fix |
| --- | --- |
| Login page shows no Google button | `GOOGLE_CLIENT_ID` / `GOOGLE_CLIENT_SECRET` missing; add them and redeploy |
| Google says *redirect_uri_mismatch* | The redirect URI in step 4 must match the site address exactly, ending in `/auth/google/callback` |
| *This email isn't on the pilot list* | Add the address to `ALLOWED_EMAILS` and redeploy |
| Google says *access blocked* | Add the address as a test user in step 3 |
| Error page after sign-in | Check `APP_SECRET` is set and the database is connected, then redeploy |

## Notes

- Vercel's free plan is for non-commercial use, which fits a free family pilot.
- A daily job (`vercel.json`) deletes each wedding's data 30 days after its last function.
- Every push to `main` on GitHub redeploys the site automatically.
