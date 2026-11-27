// Applies database migrations to the hosted Postgres database.
// Local development uses embedded PGlite, which migrates itself on first use.
//
//   npm run db:migrate                      uses DATABASE_URL (or .env.local)
//   node scripts/migrate.mjs --if-configured skips quietly when no database is set
//                                            (used by Vercel builds)
import pg from "pg";
import { drizzle } from "drizzle-orm/node-postgres";
import { migrate } from "drizzle-orm/node-postgres/migrator";

// Neon's Vercel integration also sets an unpooled URL, which suits migrations best.
const url = process.env.DATABASE_URL_UNPOOLED || process.env.DATABASE_URL;
if (!url) {
  if (process.argv.includes("--if-configured")) {
    console.warn("No DATABASE_URL yet: skipping migrations. Connect a database and redeploy.");
    process.exit(0);
  }
  console.error("DATABASE_URL is not set.");
  process.exit(1);
}

const pool = new pg.Pool({ connectionString: url, max: 1 });
try {
  await migrate(drizzle(pool), { migrationsFolder: "drizzle" });
  console.log("Database migrations applied.");
} finally {
  await pool.end();
}
