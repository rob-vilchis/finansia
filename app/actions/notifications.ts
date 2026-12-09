"use server";

import {
  createNotificationToken,
  getRecentNotificationEvents,
  revokeNotificationToken,
} from "@/lib/services/notificationImport";
import { currentUser } from "@clerk/nextjs/server";

/**
 * Server Actions for the phone-notification import (MacroDroid).
 */

export async function createNotificationTokenAction() {
  try {
    const user = await currentUser();
    if (!user) return { success: false, message: "No autorizado" };

    const { token, tokenPrefix, createdAt } = await createNotificationToken(
      user.id,
    );
    return {
      success: true,
      message: "Token generado",
      data: { token, tokenPrefix, createdAt: createdAt.toISOString() },
    };
  } catch (error) {
    console.error("Error creating notification token:", error);
    return { success: false, message: "No se pudo generar el token" };
  }
}

export async function revokeNotificationTokenAction() {
  try {
    const user = await currentUser();
    if (!user) return { success: false, message: "No autorizado" };

    const removed = await revokeNotificationToken(user.id);
    return removed
      ? { success: true, message: "Token revocado" }
      : { success: false, message: "No había ningún token activo" };
  } catch (error) {
    console.error("Error revoking notification token:", error);
    return { success: false, message: "No se pudo revocar el token" };
  }
}

export async function getNotificationEventsAction() {
  const user = await currentUser();
  if (!user) return { success: false, message: "No autorizado", data: [] };

  const events = await getRecentNotificationEvents(user.id);
  return {
    success: true,
    message: "",
    data: events.map((e) => ({
      ...e,
      receivedAt: e.receivedAt.toISOString(),
    })),
  };
}
