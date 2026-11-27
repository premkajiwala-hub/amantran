import path from "node:path";
import type { IncomingMessage } from "node:http";
import { defineConfig, loadEnv, type Plugin } from "vite";
import react from "@vitejs/plugin-react";
import tailwindcss from "@tailwindcss/vite";

/**
 * Serves the Vercel functions in /api during `npm run dev`, so the app can read cards locally.
 * Uses ANTHROPIC_API_KEY and PILOT_CODE from .env.local.
 */
function devApi(): Plugin {
  return {
    name: "amantran-dev-api",
    configureServer(server) {
      const env = loadEnv("development", process.cwd(), "");
      for (const key of ["ANTHROPIC_API_KEY", "PILOT_CODE"]) {
        if (env[key] && !process.env[key]) process.env[key] = env[key];
      }
      server.middlewares.use(async (req: IncomingMessage, res, next) => {
        const match = req.url?.match(/^\/api\/([a-z-]+)(?:\?.*)?$/);
        if (!match) return next();
        try {
          const mod = await server.ssrLoadModule(`/api/${match[1]}.ts`);
          const handler = mod[req.method ?? "GET"] as ((r: Request) => Promise<Response> | Response) | undefined;
          if (!handler) {
            res.statusCode = 405;
            res.end();
            return;
          }
          const chunks: Buffer[] = [];
          for await (const chunk of req) chunks.push(chunk as Buffer);
          const headers = new Headers();
          for (const [k, v] of Object.entries(req.headers)) {
            if (typeof v === "string") headers.set(k, v);
            else if (Array.isArray(v)) headers.set(k, v.join(", "));
          }
          const hasBody = !["GET", "HEAD", "OPTIONS"].includes(req.method ?? "GET");
          const response = await handler(
            new Request(`http://localhost${req.url}`, {
              method: req.method,
              headers,
              body: hasBody ? Buffer.concat(chunks) : undefined,
            }),
          );
          res.statusCode = response.status;
          response.headers.forEach((value, key) => res.setHeader(key, value));
          res.end(Buffer.from(await response.arrayBuffer()));
        } catch (error) {
          next(error);
        }
      });
    },
  };
}

export default defineConfig({
  plugins: [react(), tailwindcss(), devApi()],
  resolve: { alias: { "@": path.resolve(import.meta.dirname, "src") } },
  server: { port: 3000, strictPort: true },
});
