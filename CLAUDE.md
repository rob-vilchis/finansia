# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## Project Overview

**Finansia** — A personal finance management app built for Mexico (Spanish-language UI, Mexican Pesos). Features AI-powered chat for managing transactions, bank statement PDF parsing, financial tips generation, expense tracking with categories, financial goals, and spending analysis charts.

## Commands

- `npm run dev` — Start Next.js dev server
- `npm run build` — Production build
- `npm run lint` — ESLint
- `npm run db:generate` — Generate Drizzle migrations
- `npm run db:push` — Push schema to database (no migration files)
- `npm run db:migrate` — Run migrations
- `npm run telegram:setup -- <https-url>` — Register the Telegram webhook + bot commands

## Tech Stack

- **Framework**: Next.js 15 (App Router, React 19)
- **Auth**: Clerk (`@clerk/nextjs`)
- **Database**: PostgreSQL via Neon (`@neondatabase/serverless`), ORM is Drizzle
- **AI**: Vercel AI SDK v5 (`ai` package) via AI Gateway — Claude Sonnet for chat, the Telegram bot and statement parsing; GPT-5 for tips
- **UI**: Tailwind CSS v4, Radix UI Themes, MUI (date pickers), Vaul (drawers), Lucide icons
- **Forms**: react-hook-form + zod + @hookform/resolvers
- **Styling**: `clsx` + `tailwind-merge` via `lib/utils.ts`

## Architecture

### Routing (App Router)

- `/` — Landing/redirect page
- `/home` — Dashboard with accounts, goals, tips
- `/data` — Transaction list with DataDashboard
- `/data/review` — Review unverified transactions (from PDF imports)
- `/categories` — Category management
- `/categories/[id]` — Category detail
- `/analysis` — Spending analysis with charts
- `/integraciones` — Hub for every integration (one sidebar entry); `/telegram` and `/notificaciones` redirect to the pages below
- `/integraciones/telegram` — Connect/disconnect the Telegram bot
- `/integraciones/notificaciones` — Token, MacroDroid setup steps and activity log for phone-notification import
- `/integraciones/recibos` — Token, Gmail Apps Script and recent receipts for the Rappi/Amazon receipt import

### API Routes (`app/api/`)

All API routes authenticate via `currentUser()` from Clerk. Key routes:
- `chat/` — AI chat with tool-calling (create/retrieve/delete transactions)
- `transactions/` — CRUD for transactions (GET, POST, PATCH, DELETE)
- `upload-statement/` — PDF bank statement upload and AI-powered parsing (background processing)
- `tips/` — Financial tips
- `cron/` — Scheduled tasks (tips generation)
- `accounts/`, `categories/`, `goals/`, `expenses/`, `pie-chart/`

### Server Actions (`app/actions/`)

Used for goals and accounts CRUD. Return `{ success, message, data? }` pattern. Error messages are in Spanish.

### Database (`lib/db/`)

- `lib/db/index.ts` — Drizzle client, uses `DATABASE_URL` env var
- `lib/db/schema/` — Table definitions (transactions, accounts, categories, financial_goals, financial_tips, users, statementUploads, resources, expenses)
- IDs use `nanoid()` from `lib/utils.ts`
- Account balances are computed dynamically via SQL (sum of incoming minus outgoing transactions)
- Goal progress is computed similarly from linked account transactions

### Services (`lib/services/`)

Business logic layer between API routes and database:
- `transactions.ts` — Create, query, delete transactions; resolves names to IDs for accounts/categories
- `statements.ts` — Statement upload management
- `goals.ts` — Goal operations

### Client State

- `TransactionsContext` — Provides `refreshTransactions()` trigger (counter-based) for re-fetching after mutations
- `ChatContext` — Wraps Vercel AI SDK's `useChat`, provides shared chat state across the app; auto-refreshes transactions on tool calls

### AI Chat System (`lib/ai/financeAssistant.ts`)

`buildFinanceAssistant(userId, { extraInstructions })` returns the system prompt and the full tool set scoped to one user. It is shared by the web chat (`app/api/chat/route.ts`, `streamText`) and the Telegram bot (`generateText`), so **add or change tools there, not in a route**. Tools include:
- `createTransaction` — Creates transactions with zod validation (category-type cross-validation via `superRefine`)
- `retrieveTransactions` — Query transactions by any combination of filters
- `deleteTransactions` — Delete matching transactions

Tool input schemas dynamically build `z.enum()` arrays from the user's actual categories and accounts.

### Telegram Bot (`lib/telegram/`, `app/api/telegram/webhook/route.ts`)

- Webhook is public in `middleware.ts` and authenticated by the `X-Telegram-Bot-Api-Secret-Token` header (`TELEGRAM_WEBHOOK_SECRET`). It returns 200 immediately and processes the update in `waitUntil` so Telegram never re-delivers (which would duplicate transactions).
- Linking: `/telegram` page → `createTelegramLinkAction` creates a 15-min one-time code → deep link `t.me/<bot>?start=<code>` → bot consumes it (`lib/services/telegram.ts`). One chat per user.
- Memory: each exchange (user message + `response.messages`, including tool calls/results) is one `telegram_turns` row; the last 10 turns from the past 12h are replayed. Images/PDFs are passed to the model but stored only as a text placeholder.
- Replies: model Markdown → Telegram HTML (`lib/telegram/format.ts`), chunked under 4096 chars, plain-text fallback on 400.
- Statements: when a message carries a PDF, `buildFinanceAssistant` gets an `importStatement` callback and exposes an `importStatement` tool. The model decides statement vs. single receipt and picks the account; the bot runs the shared importer in the background, replies right away, then sends a summary (created / duplicates / to review). The PDF placeholder stored in memory keeps the Telegram `file_id` (`(ref:…)`), so the import can still happen on the next message (e.g. after asking which account).
- Commands: `/start`, `/ayuda`, `/nuevo`, `/desvincular`. Voice notes are not supported yet.

### Phone Notification Import (`lib/services/notificationImport.ts`, `app/api/notifications/ingest/route.ts`)

- Android only: MacroDroid forwards bank-app notifications to `POST /api/notifications/ingest`. The route is public in `middleware.ts` and authenticated by a personal token (`Authorization: Bearer fin_…`, only its SHA-256 is stored in `notification_tokens`, one per user, managed on `/notificaciones`). It accepts JSON, form-encoded or a text/plain body (`app`, `title`, `account` may be query params), answers 202 and processes in `waitUntil`.
- Flow: same app+title+text within 10 min → ignored as a repeat; no money-looking text → ignored without calling the model; otherwise Claude (`generateObject`) decides whether it's a movement and picks type, amount, account and category. A transaction with the same type/amount/account within ±24h is treated as a duplicate. Notification text is only stored (`notification_events`) when it became a transaction, so OTPs are never kept. When Telegram is linked the bot announces each import.
- Statement reconciliation: `processStatement` calls `claimNotificationMatch` for each row first; a notification transaction on the same account/type/amount within ±4 days absorbs the row (atomic UPDATE, one row per notification, re-importing the same statement still matches).

### Purchase Receipt Import (`lib/services/receiptImport.ts`, `app/api/receipts/ingest/route.ts`)

- Bank notifications only say "RAPPI" or "AMAZON". A Google Apps Script that the user pastes into their own Gmail (shown on `/integraciones/recibos`) posts new Rappi/Amazon order emails every 10 min to `POST /api/receipts/ingest` (public in `middleware.ts`, same `fin_` token as notifications, JSON `{ messageId, from, subject, date, text }`, answers synchronously). The script labels threads `finansia-importado` only when every post succeeded.
- Claude (`generateObject`) extracts store, short name, items, total, charge time, card last 4, order id and an expense category. Only those fields are stored in `purchase_receipts` (never the raw email, address or courier). Same Gmail message id → repeat; a stored `error` row is deleted and retried; a cancellation email cancels the pending receipt with the same order id.
- Receipts never create transactions. Matching: an expense whose description or notification mentions the platform, amount within ±10% (exact wins), not linked to another receipt, within ±12h (Rappi) or −1/+10 days (Amazon, charged at shipment). It runs when the receipt arrives and when a notification creates an expense (`applyPendingReceipt` in `ingestNotification`). On match the transaction becomes "Rappi · <tienda>" / "Amazon · <producto>" and takes the receipt's category; the review flag is left as is.

### Statement Processing (`app/api/upload-statement/route.ts`)

The parser lives in `lib/services/statementImport.ts` (`startStatementUpload` + `processStatement`) and is shared by the web upload route and the Telegram bot. Flow: PDF → Claude Sonnet via `generateObject` (native PDF input) → `createTransactionIfUnique` (skips date+amount+type duplicates) against the user-chosen account. Runs as background processing. Unverified transactions (where AI couldn't classify) are flagged with `isUnverified: true` for user review.

## Key Patterns

- Path alias: `@/*` maps to project root
- Transaction types: `"income"`, `"expense"`, `"transfer"` — each has different source/target account semantics
- Categories have a `type` field matching transaction types; transfers have no category
- All user-facing error messages and UI text are in **Spanish**
- `force-dynamic` is set on the root layout — all pages are server-rendered on every request

## Design System

Dark only. The page says one thing first (what is left of the month) and then lists. All design tokens live in `app/globals.css` under `:root` and are exposed as Tailwind utilities via `@theme inline`. **Never use raw color values like `bg-white/6`, `text-cyan-400` or `bg-gray-950` — always use the semantic tokens below.** The Android app copies these tokens in `android/app/src/main/kotlin/app/finansia/ui/Theme.kt`: change them here first, then there.

### Rules

- **The month strip** (`MonthStrip`) is the signature: the full width is what came in, each piece is a category, the hollow cyan end is what is left. Budgets, goals and the six-month history use the same idea (`Meter`, `IncomeExpensesBarChart`). No pies, no other chart shapes.
- **Lists, not cards.** Rows separated by `border-edge-soft`, amounts aligned right with `tabular-nums`. Never put a box inside a box. `GlassCard` is only for one block of settings.
- **Color has a job.** Cyan (`accent`) is what you can press, what is selected and what is left. Green (`income`) is income, with a `+`. A normal expense is plain `text-ink` with a `−`; rose (`expense`) is for overspending, errors and deleting. Amber (`warn`) is close to a limit.
- **Categories** have one fixed color each, from `categoryColor()` in `lib/categoryColors.ts`, always next to the category's name.
- **Type:** Chivo for everything (`font-sans`); Geist Mono only for real codes in `<code>`. Page title `text-[1.75rem] md:text-[2rem]`, section title `SectionHeading`, body 16px, nothing under 14px except the filter counter. Sentence case: no uppercase tracked labels and no small label above a title.
- **Money** goes through `formatMXN` / `formatMovement` in `lib/format.ts`.
- **Icons** from Lucide, without a circle or tile behind them. No sparkles for AI.
- **Accessibility:** text keeps 4.5:1 on every surface, touch targets are 44px, rows that open something are real `<button>`s or links, and `:focus-visible` is styled globally.
- **Motion** only shows a change of state (150 to 300ms). No entrance animations.

### Tailwind Utilities (generated from tokens)

| Category | Utilities |
|---|---|
| Page background | `bg-app`, `bg-app-secondary` (navigation), `bg-app-elevated` (dialogs) |
| Surfaces | `bg-surface`, `bg-surface-strong`, `bg-surface-hover` |
| Borders | `border-edge` (controls), `border-edge-strong`, `border-edge-soft` (rows) |
| Text | `text-ink`, `text-ink-muted`, `text-ink-subtle`, `text-ink-faint` |
| Accent (cyan) | `bg-accent` with `text-on-accent`, `text-accent`, `bg-accent-soft`, `border-accent-border` |
| Income (emerald) | `text-income`, `bg-income-soft`, `border-income-border` |
| Over / error (rose) | `text-expense`, `bg-expense-soft`, `border-expense-border` |
| Warning (amber) | `text-warn`, `bg-warn-soft`, `border-warn-border` |

### Shared controls — `app/components/ui/glass.tsx`

The `Glass` names are from the first design and stayed to keep imports stable; the surfaces are solid now. Always prefer these over re-inventing inline styles:

- `GlassInput`, `GlassTextarea`, `GlassSelect` — 44px fields, optional `leadingIcon`
- `GlassButton` — variants: `primary` (solid cyan, one per view), `secondary` (outline), `danger`, `ghost` (cyan text)
- `GlassSegmented` — a few options, one chosen; `UnderlineTabs` — sections of a page; `GlassSwitch`
- `Meter` — a goal or a budget, `tone` `accent` / `warn` / `over`
- `GlassDialogShell` — dialog title + subtitle; `glassDialogContent` — className for Radix `Dialog.Content`
- `FieldLabel` / `FieldError`, `SectionHeading`

Lists: `TransactionCard` + `TransactionGroupHeading`, `SpendingList`, `AccountCard`, `GoalCard`, `CategoryCard`. States: `EmptyState` / `ErrorState` in `ui/states.tsx`, skeletons in `LoadingSkeleton.tsx`.

### Dialog Pattern

All dialogs use Radix `Dialog.Root` / `Dialog.Content` (kept as chrome, restyled) with:

```tsx
import { Dialog, VisuallyHidden } from "@radix-ui/themes";
import { GlassDialogShell, glassDialogContent } from "@/app/components/ui/glass";

<Dialog.Content maxWidth="420px" className={glassDialogContent}>
  <VisuallyHidden><Dialog.Title>…</Dialog.Title></VisuallyHidden>
  <GlassDialogShell title="…" subtitle="…">
    {/* form content */}
    <div className="flex justify-end gap-2 pt-3">
      <GlassButton variant="secondary" …>Cancelar</GlassButton>
      <GlassButton variant="primary" …>Guardar</GlassButton>
    </div>
  </GlassDialogShell>
</Dialog.Content>
```

### Page Layout Pattern

```tsx
<div className="w-full max-w-6xl mx-auto px-5 md:px-10 lg:px-16 pt-6 md:pt-9 pb-32 min-h-screen">
  <header>…title and the page's one primary button…</header>
  …
</div>
```

`pb-32` leaves room for the assistant's question bar, which is fixed at the bottom.

### Tailwind v4 Notes

- Important modifier suffix: `p-2!` not `!p-2`
- Color scheme: `scheme-dark` class (sets `color-scheme: dark` — required on `<select>` so native option popups render dark)
- Native `<option>` elements have a global base style in `globals.css` that sets `background-color: var(--app-elevated)` and `color: var(--ink)` for consistent dark popup rendering across browsers
