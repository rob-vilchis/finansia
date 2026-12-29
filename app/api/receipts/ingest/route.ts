import { authenticateNotificationToken } from "@/lib/services/notificationImport";
import { ingestReceipt } from "@/lib/services/receiptImport";
import * as Sentry from "@sentry/nextjs";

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
 * Receives Rappi/Amazon order emails from the Google Apps Script running in
 * the user's Gmail, and uses them to rename and categorize the matching bank
 * charge. Authenticated with the same personal token as the notification
 * import. Answers synchronously so the script's log shows what happened.
 */
export async function POST(req: Request) {
  const userId = await authenticateNotificationToken(readToken(req));
  if (!userId) {
    return Response.json({ error: "Token inválido" }, { status: 401 });
  }

  let body: Record<string, unknown>;
  try {
    const parsed = await req.json();
    if (!parsed || typeof parsed !== "object") throw new Error("Not an object");
    body = parsed;
  } catch {
    return Response.json({ error: "Se esperaba JSON" }, { status: 400 });
  }

  const messageId = str(body.messageId)?.trim();
  const text = str(body.text);
  if (!messageId || !text?.trim()) {
    return Response.json({ error: "Faltan messageId o text" }, { status: 400 });
  }

  try {
    const result = await ingestReceipt(userId, {
      messageId,
      text,
      from: str(body.from),
      subject: str(body.subject),
      date: str(body.date),
      source: str(body.source),
    });
    return Response.json(result, { status: result.status === "error" ? 500 : 200 });
  } catch (error) {
    console.error("Unhandled receipt ingest error:", error);
    Sentry.captureException(error);
    return Response.json({ error: "No se pudo procesar el recibo" }, { status: 500 });
  }
}
