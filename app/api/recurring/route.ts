import {
  createRecurringTransactionAction,
  deleteRecurringTransactionAction,
  getRecurringTransactionsAction,
  toggleRecurringTransactionAction,
  updateRecurringTransactionAction,
} from "@/app/actions/recurringTransactions";
import { fromAction, unauthorized } from "@/lib/apiResponse";
import {
  FREQUENCY_LABELS,
  type Frequency,
} from "@/lib/db/schema/recurringTransactions";
import { currentUser } from "@clerk/nextjs/server";
import { NextResponse } from "next/server";
import { z } from "zod";

/**
 * Recurring transactions for the Android app. The website calls the same
 * Server Actions directly, which an app can't do.
 */

const recurringSchema = z.object({
  description: z.string().trim().min(1),
  amount: z.string().regex(/^\d+(\.\d+)?$/),
  type: z.enum(["expense", "income", "transfer"]),
  frequency: z.enum(
    Object.keys(FREQUENCY_LABELS) as [Frequency, ...Frequency[]],
  ),
  startDate: z.string().date(),
  endDate: z.string().date().nullable(),
  categoryName: z.string().nullable(),
  sourceAccountId: z.string().nullable(),
  targetAccountId: z.string().nullable(),
});

const updateSchema = recurringSchema
  .partial()
  .extend({ id: z.string(), isActive: z.boolean().optional() });

const invalid = (error: z.ZodError) =>
  NextResponse.json({ error: error.message }, { status: 400 });

export async function GET() {
  if (!(await currentUser())) return unauthorized();
  return fromAction(await getRecurringTransactionsAction());
}

export async function POST(request: Request) {
  if (!(await currentUser())) return unauthorized();
  const body = recurringSchema.safeParse(await request.json());
  if (!body.success) return invalid(body.error);
  return fromAction(await createRecurringTransactionAction(body.data));
}

/**
 * Changes only the fields that are sent. Sending `frequency` or `startDate`
 * also moves the next payment to the first one from today on.
 */
export async function PATCH(request: Request) {
  if (!(await currentUser())) return unauthorized();
  const body = updateSchema.safeParse(await request.json());
  if (!body.success) return invalid(body.error);
  const { id, isActive, ...changes } = body.data;

  if (Object.keys(changes).length > 0) {
    const result = await updateRecurringTransactionAction(id, changes);
    if (!result.success || isActive === undefined) return fromAction(result);
  }
  if (isActive === undefined) {
    return NextResponse.json({ error: "Nothing to change" }, { status: 400 });
  }
  return fromAction(await toggleRecurringTransactionAction(id, isActive));
}

export async function DELETE(request: Request) {
  if (!(await currentUser())) return unauthorized();
  const body = z.object({ id: z.string() }).safeParse(await request.json());
  if (!body.success) return invalid(body.error);
  return fromAction(await deleteRecurringTransactionAction(body.data.id));
}
