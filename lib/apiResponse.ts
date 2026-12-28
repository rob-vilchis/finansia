import { NextResponse } from "next/server";

/** For API routes that only expose a Server Action to the Android app. */
export function fromAction(result: {
  success: boolean;
  message: string;
  data?: unknown;
}) {
  return result.success
    ? NextResponse.json(result.data ?? {})
    : NextResponse.json({ error: result.message }, { status: 500 });
}

export function unauthorized() {
  return NextResponse.json({ error: "Unauthorized" }, { status: 401 });
}
