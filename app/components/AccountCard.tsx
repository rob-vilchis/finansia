"use client";

import { Account } from "@/app/(main)/data/DataDashboard";
import { formatMXN } from "@/lib/format";

interface AccountCardProps {
  account: Account;
  onEdit: (account: Account) => void;
}

/** One line of the balances list. Pressing it opens the account. */
export default function AccountCard({ account, onEdit }: AccountCardProps) {
  return (
    <button
      type="button"
      onClick={() => onEdit(account)}
      className="w-full flex items-center justify-between gap-4 min-h-11 py-2.5 text-left
        border-b border-edge-soft hover:bg-surface transition-colors cursor-pointer"
    >
      <span className="min-w-0 truncate">{account.name}</span>
      <span className="shrink-0 font-medium tabular-nums">
        {formatMXN(account.balance, true)}
      </span>
    </button>
  );
}

export function AccountsTotal({ accounts }: { accounts: Account[] }) {
  if (accounts.length < 2) return null;
  // /api/accounts sends the balance as text.
  const total = accounts.reduce((sum, a) => sum + Number(a.balance), 0);
  return (
    <div className="flex justify-between gap-4 py-2.5 font-bold tabular-nums">
      <span>Total</span>
      <span>{formatMXN(total, true)}</span>
    </div>
  );
}
