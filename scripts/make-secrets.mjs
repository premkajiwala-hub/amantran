// Creates .env.deploy.local with the two random secrets the hosted app needs.
// The file is git-ignored. It's never overwritten: changing APP_SECRET later would make
// every stored phone number unreadable.
import { existsSync, writeFileSync } from "node:fs";
import { randomBytes } from "node:crypto";

const file = ".env.deploy.local";
if (existsSync(file)) {
  console.log(`${file} already exists. Open it to copy the values into Vercel.`);
  process.exit(0);
}

const secret = () => randomBytes(32).toString("base64url");
writeFileSync(
  file,
  [
    "# Copy these into Vercel > Settings > Environment Variables. Keep this file private.",
    "# Never change APP_SECRET after guests are imported: phone numbers are encrypted with it.",
    `APP_SECRET=${secret()}`,
    `CRON_SECRET=${secret()}`,
    "",
  ].join("\n"),
  { flag: "wx" },
);
console.log(`Created ${file}. Open it to copy APP_SECRET and CRON_SECRET into Vercel.`);
