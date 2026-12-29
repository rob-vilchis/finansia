import {
  authenticateNotificationToken,
  ingestNotification,
  type NotificationPayload,
} from "@/lib/services/notificationImport";
import * as Sentry from "@sentry/nextjs";
import { waitUntil } from "@vercel/functions";

export const maxDuration = 60;
export const dynamic = "force-dynamic";

function readToken(req: Request): string | null {
  const auth = req.headers.get("authorization");
  if (auth?.toLowerCase().startsWith("bearer ")) return auth.slice(7).trim();
  return req.headers.get("x-finansia-token")?.trim() || null;
}

function str(value: unknown): string | null {
  return typeof value === "string" ? value : null;
}

/**
 * Accepts JSON (`{ app, title, text, account }`), form-encoded fields with
 * the same names, or a plain-text body holding the notification text. `app`,
 * `title` and `account` can also come as query parameters, which is the
 * easiest setup in MacroDroid because it URL-encodes them for us and the
 * notification text never has to be escaped as JSON.
 */
async function readPayload(req: Request): Promise<NotificationPayload | null> {
  const url = new URL(req.url);
  const query = {
    app: url.searchParams.get("app"),
    title: url.searchParams.get("title"),
    text: url.searchParams.get("text"),
    account: url.searchParams.get("account"),
  };
  const contentType = req.headers.get("content-type") ?? "";
  const raw = await req.text();

  let body: Record<string, unknown> = {};
  if (contentType.includes("application/json")) {
    try {
      const parsed = JSON.parse(raw);
      if (parsed && typeof parsed === "object") body = parsed;
    } catch {
      // Broken JSON (e.g. unescaped quotes from the notification): keep the
      // raw body as the text so the notification isn't lost.
      body = { text: raw };
    }
  } else if (contentType.includes("application/x-www-form-urlencoded")) {
    body = Object.fromEntries(new URLSearchParams(raw));
  } else if (raw.trim()) {
    body = { text: raw };
  }

  const text = str(body.text) ?? query.text;
  if (!text?.trim()) return null;
  return {
    app: str(body.app) ?? query.app,
    title: str(body.title) ?? query.title,
    text,
    account: str(body.account) ?? query.account,
  };
}

/**
 * Receives bank/card notifications forwarded from the user's phone
 * (MacroDroid) and turns them into transactions. Authenticated with the
 * personal token from /integraciones/notificaciones.
 */
export async function POST(req: Request) {
  const userId = await authenticateNotificationToken(readToken(req));
  if (!userId) {
    return Response.json({ error: "Token inválido" }, { status: 401 });
  }

  const payload = await readPayload(req);
  if (!payload) {
    return Response.json({ error: "Falta el texto de la notificación" }, { status: 400 });
  }

  // Answer right away; the model call can take several seconds and the phone
  // has nothing to do with the result (it's shown in the app and Telegram).
  waitUntil(
    ingestNotification(userId, payload).catch((error) => {
      console.error("Unhandled notification ingest error:", error);
      Sentry.captureException(error);
    }),
  );

  return Response.json({ ok: true }, { status: 202 });
}
