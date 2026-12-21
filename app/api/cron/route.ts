import { db } from "@/lib/db";
import { financialTips } from "@/lib/db/schema/financial_tips";
import { users } from "@/lib/db/schema/user";
import {
  fetchAllFinancialData,
  getFirst50,
} from "@/lib/financial-data";
import { materializeRecurringTransactions } from "@/lib/services/recurringTransactions";
import { generateObject } from "ai";
import { z } from "zod";

// Allow responses up to 30 seconds
export const maxDuration = 300;

export const dynamic = "force-dynamic";
export const revalidate = 0;

// Define the schema for tips
const tipSchema = z.object({
  title: z.string(),
  description: z.string(),
  category: z.enum(["income", "expenses", "goals"]),
});

const userTipsSchema = z.object({
  tips: z.array(tipSchema).length(3),
});

// OpenAI retired openai/gpt-5 on Dec 11, 2026. Three short tips per user don't
// need its direct replacement (gpt-6.2-sol); gpt-6.1-terra, the gpt-5-mini
// replacement, does the job at half the price.
const TIPS_MODEL = "openai/gpt-6.1-terra";

/** How many users' tips are generated at the same time. */
const TIPS_CONCURRENCY = 4;

/** Runs `fn` over `items`, at most `limit` at a time, keeping every outcome. */
async function mapSettled<T, R>(
  items: T[],
  limit: number,
  fn: (item: T) => Promise<R>,
): Promise<PromiseSettledResult<R>[]> {
  const results: PromiseSettledResult<R>[] = new Array(items.length);
  let next = 0;
  async function worker() {
    while (next < items.length) {
      const index = next++;
      try {
        results[index] = { status: "fulfilled", value: await fn(items[index]) };
      } catch (reason) {
        results[index] = { status: "rejected", reason };
      }
    }
  }
  await Promise.all(
    Array.from({ length: Math.min(limit, items.length) }, worker),
  );
  return results;
}

// Function to save tips to database
async function saveTipsToDatabase(
  userId: string,
  tips: Array<{ title: string; description: string; category: string }>
) {
  const currentMonth = new Date().toISOString().slice(0, 7); // "2025-01" format

  const tipInserts = tips.map((tip) => ({
    userId,
    month: currentMonth,
    category: tip.category,
    title: tip.title,
    fullText: tip.description,
    source: "openai",
  }));

  try {
    const savedTips = await db
      .insert(financialTips)
      .values(tipInserts)
      .returning();

    console.log(
      `Saved ${savedTips.length} tips to database for user ${userId}`
    );
    return savedTips;
  } catch (error) {
    console.error("Error saving tips to database:", error);
    throw error;
  }
}

export async function GET(request: Request) {
  // Verify cron secret (Vercel Cron Jobs send this header automatically)
  const authHeader = request.headers.get("authorization");
  if (authHeader !== `Bearer ${process.env.CRON_SECRET}`) {
    return new Response("Unauthorized", { status: 401 });
  }

  // Materialize any due recurring transactions
  try {
    const result = await materializeRecurringTransactions();
    console.log(
      `Recurring transactions: created ${result.createdCount} from ${result.processedRecurrings} rules`
    );
  } catch (error) {
    console.error("Error materializing recurring transactions:", error);
  }

  // Fetch all users and their financial data in parallel
  const allUsers = await db
    .select({ id: users.id })
    .from(users);

  const usersData = await Promise.all(
    allUsers.map(async (user) => {
      const { transactions, goals, accounts, categorySum } =
        await fetchAllFinancialData(user.id);
      return {
        userId: user.id,
        transactions: getFirst50(transactions),
        goals,
        accounts,
        categorySum,
      };
    })
  );

  const systemContext = `
    Eres un asesor financiero experto especializado en brindar consejos financieros personalizados. Tu tarea es generar exactamente 3 consejos financieros prácticos para un usuario basados en sus datos financieros.

    REQUISITOS DE LA RESPUESTA:
    - Genera EXACTAMENTE 3 consejos por usuario, ni más ni menos
    - Cada consejo debe ser específico y accionable
    - Cada consejo debe tener un título (title), descripción (description) y una categoría (category: income, expenses o goals)
    - Basa los consejos en la situación financiera real del usuario
    - Haz que los consejos sean relevantes para sus patrones de gasto, metas y saldos de cuentas
    - Mantén cada consejo conciso pero informativo
    - Enfócate en consejos prácticos y fáciles de implementar

    FECHA ACTUAL: ${new Date().toLocaleDateString()}

    UBICACIÓN: México
    MONEDA: Pesos Mexicanos

    ENFOQUE DEL ANÁLISIS:
    - Identificar las categorías de mayor gasto y sugerir optimización
    - Evaluar el progreso de las metas y sugerir ajustes si es necesario
    - Evaluar la distribución del saldo de las cuentas y sugerir mejoras
    - Buscar oportunidades de ahorro basadas en patrones de gasto
    - Considerar la suficiencia del fondo de emergencia
    - Sugerir mejoras en el presupuesto basadas en datos reales
  `;

  // One request per user: a malformed answer for one user only skips that
  // user instead of failing the whole run (as happened on Dec 18, 2026).
  const outcomes = await mapSettled(usersData, TIPS_CONCURRENCY, async (userData) => {
    const { object } = await generateObject({
      model: TIPS_MODEL,
      system: systemContext,
      messages: [
        {
          role: "user",
          content: `Genera 3 consejos financieros personalizados para este usuario basándote en sus datos financieros:\n\n${JSON.stringify(userData, null, 2)}`,
        },
      ],
      schema: userTipsSchema,
    });
    await saveTipsToDatabase(userData.userId, object.tips);
    return object.tips;
  });

  const allTips: z.infer<typeof tipSchema>[] = [];
  const failedUserIds: string[] = [];
  outcomes.forEach((outcome, index) => {
    if (outcome.status === "fulfilled") {
      allTips.push(...outcome.value);
    } else {
      failedUserIds.push(usersData[index].userId);
      console.error(
        `Error generating tips for user ${usersData[index].userId}:`,
        outcome.reason,
      );
    }
  });

  const allFailed = usersData.length > 0 && failedUserIds.length === usersData.length;
  return new Response(
    JSON.stringify({ tips: allTips, failedUsers: failedUserIds.length }),
    {
      // 500 only when no user got tips, so the cron run shows as failed.
      status: allFailed ? 500 : 200,
      headers: {
        "Content-Type": "application/json",
        "Cache-Control": "no-store",
      },
    },
  );
}
