import React from "react";

interface SkeletonProps {
  className?: string;
  width?: string;
  height?: string;
}

export const Skeleton: React.FC<SkeletonProps> = ({
  className = "",
  width = "w-full",
  height = "h-4",
}) => {
  return (
    <div
      className={`${width} ${height} bg-surface-strong rounded animate-pulse ${className}`}
    />
  );
};

export const TextSkeleton: React.FC<{ lines?: number }> = ({ lines = 1 }) => {
  return (
    <div className="space-y-2">
      {Array.from({ length: lines }).map((_, index) => (
        <Skeleton
          key={index}
          width={index === 0 ? "w-full" : index === lines - 1 ? "w-3/4" : "w-5/6"}
          height="h-3"
        />
      ))}
    </div>
  );
};

/** Stands in for a grouped transaction list while it loads. */
export const TransactionListSkeleton: React.FC = () => (
  <div aria-hidden="true">
    {[4, 3].map((rows, group) => (
      <div key={group}>
        <div className="pt-6 pb-3 border-b border-edge">
          <Skeleton width="w-52" />
        </div>
        {Array.from({ length: rows }).map((_, row) => (
          <div
            key={row}
            className="flex items-center justify-between min-h-11 border-b border-edge-soft"
          >
            <Skeleton width="w-2/5" />
            <Skeleton width="w-20" />
          </div>
        ))}
      </div>
    ))}
  </div>
);
