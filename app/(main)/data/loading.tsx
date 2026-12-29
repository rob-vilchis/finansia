import {
  Skeleton,
  TransactionListSkeleton,
} from "@/app/components/LoadingSkeleton";

export default function Loading() {
  return (
    <div
      role="status"
      aria-label="Cargando"
      className="w-full max-w-6xl mx-auto px-5 md:px-10 lg:px-16 pt-6 md:pt-9 pb-32 min-h-screen"
    >
      <div className="flex items-center min-h-11 mb-3">
        <h1 className="text-[1.75rem] md:text-[2rem] font-bold tracking-[-0.02em] leading-tight">
          Datos
        </h1>
      </div>
      <div className="h-11 border-b border-edge mb-5" />
      <Skeleton height="h-11" />
      <TransactionListSkeleton />
    </div>
  );
}
