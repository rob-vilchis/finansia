CREATE TABLE "purchase_receipts" (
	"id" varchar(191) PRIMARY KEY NOT NULL,
	"user_id" varchar(191) NOT NULL,
	"source" text NOT NULL,
	"message_id" varchar(191) NOT NULL,
	"order_id" varchar(191),
	"status" text NOT NULL,
	"reason" text,
	"merchant" text,
	"items" jsonb,
	"total" numeric(12, 2),
	"charged_at" timestamp with time zone,
	"card_last4" varchar(4),
	"short_description" text,
	"category_id" varchar(191),
	"transaction_id" varchar(191),
	"matched_at" timestamp with time zone,
	"received_at" timestamp with time zone DEFAULT now() NOT NULL,
	CONSTRAINT "purchase_receipts_transaction_id_unique" UNIQUE("transaction_id")
);
--> statement-breakpoint
ALTER TABLE "purchase_receipts" ADD CONSTRAINT "purchase_receipts_user_id_users_id_fk" FOREIGN KEY ("user_id") REFERENCES "public"."users"("id") ON DELETE cascade ON UPDATE no action;--> statement-breakpoint
ALTER TABLE "purchase_receipts" ADD CONSTRAINT "purchase_receipts_category_id_categories_id_fk" FOREIGN KEY ("category_id") REFERENCES "public"."categories"("id") ON DELETE set null ON UPDATE no action;--> statement-breakpoint
ALTER TABLE "purchase_receipts" ADD CONSTRAINT "purchase_receipts_transaction_id_transactions_id_fk" FOREIGN KEY ("transaction_id") REFERENCES "public"."transactions"("id") ON DELETE set null ON UPDATE no action;--> statement-breakpoint
CREATE UNIQUE INDEX "uq_purchase_receipts_user_message" ON "purchase_receipts" USING btree ("user_id","message_id");--> statement-breakpoint
CREATE INDEX "idx_purchase_receipts_user_status_charged" ON "purchase_receipts" USING btree ("user_id","status","charged_at");--> statement-breakpoint
CREATE INDEX "idx_purchase_receipts_user_received" ON "purchase_receipts" USING btree ("user_id","received_at");