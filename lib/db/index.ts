import "server-only";
import "dotenv/config";
import { attachDatabasePool } from "@vercel/functions";
import { drizzle } from "drizzle-orm/node-postgres";
import { Pool } from "pg";

// One pool per function instance. Neon closes connections that sit idle, and
// an idle pg client whose socket is closed emits "Connection terminated
// unexpectedly" on the pool. Without an `error` listener that event is thrown
// as an uncaught exception, which crashes the instance and drops any work
// still running in waitUntil (e.g. a notification being imported).
const pool = new Pool({
  connectionString: process.env.DATABASE_URL,
  // Release idle clients before Neon or a suspended instance cuts them off.
  idleTimeoutMillis: 5_000,
});

pool.on("error", (error) => {
  // The broken client is already removed from the pool; the next query opens
  // a fresh connection, so logging is all that is needed here.
  console.error("Idle database client error:", error.message);
});

// Lets Vercel Fluid compute close idle clients before the instance suspends.
attachDatabasePool(pool);

export const db = drizzle({ client: pool });
