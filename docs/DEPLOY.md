# Putting Amantran online for the pilot

This puts the app on a free Vercel site with a free Neon database, so family members can use it from their phones. It takes about 30 minutes. Nothing here costs money at pilot scale.

## 1. Database (Neon)

1. Create a free account at neon.tech and a project. Pick the region closest to India (Singapore, or Mumbai if offered).
2. Copy the connection string (it starts with `postgres://` and ends with `?sslmode=require`).
3. Create the tables from your computer, in the `D:\Amantran` folder:

   ```powershell
   $env:DATABASE_URL="postgres://…your connection string…"; npm run db:migrate
   ```

Storage estimate: each household's card and link preview take about 150 KB, so a 500-household wedding uses about 75 MB of Neon's free 0.5 GB.

## 2. Google sign-in

1. Go to console.cloud.google.com, create a project called Amantran.
2. **APIs & Services → OAuth consent screen**: choose *External*, leave it in **Testing** mode, and add every host's Gmail address under *Test users* (up to 100). Testing mode needs no Google review.
3. **APIs & Services → Credentials → Create credentials → OAuth client ID → Web application**.
   - Authorized redirect URI: `https://<your-site>.vercel.app/auth/google/callback`
4. Copy the client ID and client secret.

## 3. Hosting (Vercel)

1. Sign in to vercel.com with GitHub and import the private `amantran` repository.
2. In **Settings → Functions**, set the region to Mumbai (`bom1`).
3. In **Settings → Environment Variables**, add:

   | Name | Value |
   | --- | --- |
   | `APP_URL` | `https://<your-site>.vercel.app` |
   | `APP_SECRET` | 32+ random characters (see below) |
   | `DATABASE_URL` | the Neon connection string |
   | `GOOGLE_CLIENT_ID` | from step 2 |
   | `GOOGLE_CLIENT_SECRET` | from step 2 |
   | `ALLOWED_EMAILS` | comma-separated Gmail addresses of the hosts |
   | `CRON_SECRET` | another random string (used by the daily clean-up) |

   Make a random secret:

   ```powershell
   node -e "console.log(require('crypto').randomBytes(32).toString('base64url'))"
   ```

   Keep `APP_SECRET` safe and never change it after guests are imported: phone numbers are encrypted with it.

4. Deploy. Vercel runs the daily clean-up from `vercel.json`, which deletes each wedding's data 30 days after its last function.

## 4. Before inviting real guests

- [ ] Sign in with Google on the live site.
- [ ] Add yourself as a guest, approve, and send yourself an invitation from the send queue.
- [ ] On an Android phone and an iPhone, check that the card shows as the link preview in WhatsApp, and that the invitation page and RSVP work.
- [ ] Ask someone fluent to read the Hindi and Gujarati messages and invitation page text.
- [ ] Send the first 20–30 invitations to close family, then continue in sessions.

## Notes

- Vercel's free (Hobby) plan is for non-commercial use, which fits a free family pilot. Moving to paid plans comes with pricing decisions after the pilot.
- Card images are resized in the browser to stay under Vercel's 4.5 MB request limit.
