import {
  createTelegramLinkAction,
  getTelegramStatusAction,
  unlinkTelegramAction,
} from "@/app/actions/telegram";
import { fromAction, unauthorized } from "@/lib/apiResponse";
import { currentUser } from "@clerk/nextjs/server";

/**
 * Connecting Telegram from the Android app. The website calls the same Server
 * Actions directly, which an app can't do.
 */

export async function GET() {
  if (!(await currentUser())) return unauthorized();
  return fromAction(await getTelegramStatusAction());
}

/** A one-time code, good for 15 minutes; the bot links the chat that sends it. */
export async function POST() {
  if (!(await currentUser())) return unauthorized();
  return fromAction(await createTelegramLinkAction());
}

export async function DELETE() {
  if (!(await currentUser())) return unauthorized();
  return fromAction(await unlinkTelegramAction());
}
