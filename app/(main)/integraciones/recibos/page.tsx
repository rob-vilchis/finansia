import { getNotificationToken } from "@/lib/services/notificationImport";
import { getRecentReceipts } from "@/lib/services/receiptImport";
import { currentUser } from "@clerk/nextjs/server";
import { headers } from "next/headers";
import { redirect } from "next/navigation";
import ReceiptsSetup from "./ReceiptsSetup";

export default async function ReceiptsPage() {
  const user = await currentUser();
  if (!user) redirect("/");

  const [token, receipts, h] = await Promise.all([
    getNotificationToken(user.id),
    getRecentReceipts(user.id),
    headers(),
  ]);

  const host = h.get("x-forwarded-host") ?? h.get("host") ?? "localhost:3000";
  const proto =
    h.get("x-forwarded-proto") ?? (host.startsWith("localhost") ? "http" : "https");

  return (
    <ReceiptsSetup
      endpoint={`${proto}://${host}/api/receipts/ingest`}
      initialToken={
        token
          ? {
              tokenPrefix: token.tokenPrefix,
              createdAt: token.createdAt.toISOString(),
              lastUsedAt: token.lastUsedAt?.toISOString() ?? null,
            }
          : null
      }
      initialReceipts={receipts.map((r) => ({
        ...r,
        chargedAt: r.chargedAt?.toISOString() ?? null,
        receivedAt: r.receivedAt.toISOString(),
      }))}
    />
  );
}
