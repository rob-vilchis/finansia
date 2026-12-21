import {
  getNotificationToken,
  getRecentNotificationEvents,
} from "@/lib/services/notificationImport";
import { currentUser } from "@clerk/nextjs/server";
import { headers } from "next/headers";
import { redirect } from "next/navigation";
import NotificationsSetup from "./NotificationsSetup";

export default async function NotificationsPage() {
  const user = await currentUser();
  if (!user) redirect("/");

  const [token, events, h] = await Promise.all([
    getNotificationToken(user.id),
    getRecentNotificationEvents(user.id),
    headers(),
  ]);

  const host = h.get("x-forwarded-host") ?? h.get("host") ?? "localhost:3000";
  const proto =
    h.get("x-forwarded-proto") ?? (host.startsWith("localhost") ? "http" : "https");

  return (
    <NotificationsSetup
      endpoint={`${proto}://${host}/api/notifications/ingest`}
      initialToken={
        token
          ? {
              tokenPrefix: token.tokenPrefix,
              createdAt: token.createdAt.toISOString(),
              lastUsedAt: token.lastUsedAt?.toISOString() ?? null,
            }
          : null
      }
      initialEvents={events.map((e) => ({
        ...e,
        receivedAt: e.receivedAt.toISOString(),
      }))}
    />
  );
}
