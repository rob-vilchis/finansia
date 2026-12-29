"use client";

import { Search, X, SlidersHorizontal, Loader2 } from "lucide-react";
import { useRouter, useSearchParams } from "next/navigation";
import { useCallback, useEffect, useRef, useState, useTransition } from "react";
import {
  GlassButton,
  GlassInput,
  GlassSegmented,
  GlassSelect,
} from "@/app/components/ui/glass";

interface Category {
  id: string;
  name: string;
  type: string;
}

interface Account {
  id: string;
  name: string;
}

export interface ActiveFilters {
  type?: string;
  category?: string;
  account?: string;
  startDate?: string;
  endDate?: string;
  q?: string;
  sort?: string;
}

const TYPE_OPTIONS = [
  { value: "all", label: "Todos" },
  { value: "expense", label: "Gastos" },
  { value: "income", label: "Ingresos" },
  { value: "transfer", label: "Transferencias" },
];

const SEARCH_DEBOUNCE_MS = 350;

export function hasAnyFilter(filters: ActiveFilters) {
  return Boolean(
    filters.type ||
      filters.category ||
      filters.account ||
      filters.startDate ||
      filters.endDate ||
      filters.q
  );
}

export default function TransactionFilters({
  categories,
  accounts,
  activeFilters,
}: {
  categories: Category[];
  accounts: Account[];
  activeFilters: ActiveFilters;
}) {
  const router = useRouter();
  const searchParams = useSearchParams();
  const [isPending, startTransition] = useTransition();

  const appliedSearch = activeFilters.q || "";
  const [searchInput, setSearchInput] = useState(appliedSearch);
  // Last search term this component sent to the URL. Used to tell our own
  // navigations apart from external ones (back/forward, "Limpiar filtros"),
  // so an in-flight debounce never overwrites what the user is typing.
  const lastAppliedSearch = useRef(appliedSearch);

  const [showFilters, setShowFilters] = useState(
    !!(
      activeFilters.category ||
      activeFilters.account ||
      activeFilters.startDate ||
      activeFilters.endDate
    )
  );

  const updateFilter = useCallback(
    (key: string, value: string | null, options?: { replace?: boolean }) => {
      const params = new URLSearchParams(searchParams.toString());
      if (value === null || value === "" || value === "all") {
        params.delete(key);
      } else {
        params.set(key, value);
      }
      params.delete("page");
      const url = `?${params.toString()}`;
      startTransition(() => {
        if (options?.replace) router.replace(url);
        else router.push(url);
      });
    },
    [searchParams, router]
  );

  const applySearch = useCallback(
    (value: string) => {
      lastAppliedSearch.current = value;
      // Replace rather than push: typing shouldn't fill up the history stack.
      updateFilter("q", value, { replace: true });
    },
    [updateFilter]
  );

  // Adopt search terms that changed outside this input.
  useEffect(() => {
    if (appliedSearch !== lastAppliedSearch.current) {
      lastAppliedSearch.current = appliedSearch;
      setSearchInput(appliedSearch);
    }
  }, [appliedSearch]);

  // Debounced search — results update as the user types.
  useEffect(() => {
    const next = searchInput.trim();
    if (next === appliedSearch) return;
    const timeout = setTimeout(() => applySearch(next), SEARCH_DEBOUNCE_MS);
    return () => clearTimeout(timeout);
  }, [searchInput, appliedSearch, applySearch]);

  const clearAllFilters = useCallback(() => {
    const params = new URLSearchParams();
    const tab = searchParams.get("tab");
    if (tab) params.set("tab", tab);
    lastAppliedSearch.current = "";
    setSearchInput("");
    startTransition(() => router.push(`?${params.toString()}`));
  }, [searchParams, router]);

  const hasActiveFilters = hasAnyFilter(activeFilters);

  // Filters that live in the collapsible panel, badged on the toggle so they
  // aren't invisible while the panel is closed.
  const advancedFilterCount = [
    activeFilters.category,
    activeFilters.account,
    activeFilters.startDate,
    activeFilters.endDate,
  ].filter(Boolean).length;

  const filteredCategories = activeFilters.type
    ? categories.filter((cat) => cat.type === activeFilters.type)
    : categories;

  return (
    <div className="mb-3 space-y-3">
      <div className="flex flex-wrap items-center gap-3">
        <GlassSegmented
          label="Tipo de movimiento"
          className="w-full xl:w-auto"
          value={activeFilters.type || "all"}
          options={TYPE_OPTIONS}
          onChange={(value) => {
            // Categories are type-scoped, so a category filter can't survive
            // a switch to a different type.
            if (value !== "all" && activeFilters.category) {
              const params = new URLSearchParams(searchParams.toString());
              params.delete("category");
              params.delete("page");
              params.set("type", value);
              startTransition(() => router.push(`?${params.toString()}`));
            } else {
              updateFilter("type", value);
            }
          }}
        />

        {/* Free-text search — always visible */}
        <div className="relative grow basis-full sm:basis-60">
          <GlassInput
            type="search"
            inputMode="search"
            aria-label="Buscar por descripción, categoría o cuenta"
            placeholder="Buscar movimientos"
            leadingIcon={
              isPending ? (
                <Loader2 size={18} className="animate-spin" />
              ) : (
                <Search size={18} />
              )
            }
            value={searchInput}
            onChange={(e) => setSearchInput(e.target.value)}
            onKeyDown={(e) => {
              if (e.key === "Enter") {
                e.preventDefault();
                applySearch(searchInput.trim());
              } else if (e.key === "Escape" && searchInput) {
                e.preventDefault();
                setSearchInput("");
              }
            }}
            className="pr-11 [&::-webkit-search-cancel-button]:appearance-none"
          />
          {searchInput && (
            <button
              type="button"
              aria-label="Limpiar búsqueda"
              onClick={() => setSearchInput("")}
              className="absolute right-0 top-0 h-11 w-11 flex items-center justify-center
                text-ink-subtle hover:text-ink transition-colors cursor-pointer"
            >
              <X size={18} />
            </button>
          )}
        </div>

        {/* Sort */}
        <div className="grow sm:grow-0 sm:w-42">
          <GlassSelect
            aria-label="Ordenar"
            value={activeFilters.sort || "date_desc"}
            onChange={(e) => updateFilter("sort", e.target.value)}
          >
            <option value="date_desc">Más reciente</option>
            <option value="date_asc">Más antiguo</option>
            <option value="amount_desc">Mayor monto</option>
            <option value="amount_asc">Menor monto</option>
          </GlassSelect>
        </div>

        {/* Filters toggle */}
        <GlassButton
          type="button"
          variant="secondary"
          onClick={() => setShowFilters(!showFilters)}
          aria-expanded={showFilters}
          className={showFilters ? "bg-surface-strong" : ""}
        >
          <SlidersHorizontal size={16} />
          Filtros
          {advancedFilterCount > 0 && (
            <span className="min-w-5 px-1 rounded-full bg-accent text-on-accent text-xs leading-5 tabular-nums">
              {advancedFilterCount}
            </span>
          )}
        </GlassButton>
      </div>

      {/* Expandable panel — category, account, dates */}
      {showFilters && (
        <div className="grid sm:grid-cols-2 lg:grid-cols-4 gap-3 items-end">
          <label>
            <span className="block text-sm text-ink-muted mb-1.5">Categoría</span>
            <GlassSelect
              value={activeFilters.category || "all"}
              onChange={(e) => updateFilter("category", e.target.value)}
            >
              <option value="all">Todas</option>
              {filteredCategories.map((cat) => (
                <option key={cat.id} value={cat.name}>
                  {cat.name}
                </option>
              ))}
            </GlassSelect>
          </label>
          <label>
            <span className="block text-sm text-ink-muted mb-1.5">Cuenta</span>
            <GlassSelect
              value={activeFilters.account || "all"}
              onChange={(e) => updateFilter("account", e.target.value)}
            >
              <option value="all">Todas</option>
              {accounts.map((account) => (
                <option key={account.id} value={account.name}>
                  {account.name}
                </option>
              ))}
            </GlassSelect>
          </label>
          {(["startDate", "endDate"] as const).map((field) => (
            <label key={field}>
              <span className="block text-sm text-ink-muted mb-1.5">
                {field === "startDate" ? "Desde" : "Hasta"}
              </span>
              <GlassInput
                type="date"
                value={activeFilters[field] || ""}
                max={field === "startDate" ? activeFilters.endDate : undefined}
                min={field === "endDate" ? activeFilters.startDate : undefined}
                onChange={(e) => updateFilter(field, e.target.value)}
              />
            </label>
          ))}
        </div>
      )}

      {hasActiveFilters && (
        <GlassButton
          type="button"
          variant="ghost"
          onClick={clearAllFilters}
          className="-ml-4"
        >
          <X size={16} />
          Limpiar filtros
        </GlassButton>
      )}
    </div>
  );
}
