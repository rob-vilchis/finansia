"use server";

import { getRecentReceipts } from "@/lib/services/receiptImport";
import { currentUser } from "@clerk/nextjs/server";

/**
 * Server Actions for the Rappi/Amazon receipt import (Gmail Apps Script).
 */

export async function getReceiptsAction() {
  const user = await currentUser();
  if (!user) return { success: false, message: "No autorizado", data: [] };

  const receipts = await getRecentReceipts(user.id);
  return {
    success: true,
    message: "",
    data: receipts.map(serializeReceipt),
  };
}

export type ReceiptRow = ReturnType<typeof serializeReceipt>;

function serializeReceipt(r: Awaited<ReturnType<typeof getRecentReceipts>>[number]) {
  return {
    ...r,
    chargedAt: r.chargedAt?.toISOString() ?? null,
    receivedAt: r.receivedAt.toISOString(),
  };
}
