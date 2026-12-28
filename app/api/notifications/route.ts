import {
  createNotificationTokenAction,
  revokeNotificationTokenAction,
} from "@/app/actions/notifications";
import { fromAction, unauthorized } from "@/lib/apiResponse";
import {
  getNotificationToken,
  getRecentNotificationEvents,
} from "@/lib/services/notificationImport";
import { currentUser } from "@clerk/nextjs/server";
import { NextResponse } from "next/server";

/**
 * The phone-notification import, seen from the Android app: its token and what
 * became of each notification. The notifications themselves go to `ingest`.
 */

export async function GET() {
  const user = await currentUser();
  if (!user) return unauthorized();
  const [token, events] = await Promise.all([
    getNotificationToken(user.id),
    getRecentNotificationEvents(user.id),
  ]);
  return NextResponse.json({ token, events });
}

/** Replaces the token, if there was one: the old one stops working. */
export async function POST() {
  if (!(await currentUser())) return unauthorized();
  return fromAction(await createNotificationTokenAction());
}

export async function DELETE() {
  if (!(await currentUser())) return unauthorized();
  return fromAction(await revokeNotificationTokenAction());
}
