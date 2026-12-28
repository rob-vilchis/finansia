import { getUnverifiedTransactions } from "@/lib/services/transactions";
import { currentUser } from "@clerk/nextjs/server";
import { cache, Suspense } from "react";
import {
  Skeleton,
  TransactionListSkeleton,
} from "@/app/components/LoadingSkeleton";
import ReviewPageClient from "./ReviewPageClient";

// Per-request deduplication with React.cache()
// This ensures the query only runs once per request even if called multiple times
const getCachedUnverifiedTransactions = cache(async (userId: string) => {
  return await getUnverifiedTransactions(userId);
});

async function ReviewPageContent() {
  const user = await currentUser();
  if (!user) {
    return (
      <div className="flex justify-center items-center min-h-screen">
        <p className="text-ink-subtle">No autorizado</p>
      </div>
    );
  }

  const transactions = await getCachedUnverifiedTransactions(user.id);

  return <ReviewPageClient initialTransactions={transactions} />;
}

function LoadingSkeleton() {
  return (
    <div
      role="status"
      aria-label="Cargando"
      className="w-full max-w-6xl mx-auto px-5 md:px-10 lg:px-16 pt-6 md:pt-9 pb-32 min-h-screen"
    >
      <Skeleton width="w-72 max-w-full" height="h-8" className="mt-12" />
      <TransactionListSkeleton />
    </div>
  );
}

export default function ReviewPage() {
  return (
    <Suspense fallback={<LoadingSkeleton />}>
      <ReviewPageContent />
    </Suspense>
  );
}
