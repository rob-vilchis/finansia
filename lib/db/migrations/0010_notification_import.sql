CREATE TABLE "notification_events" (
	"id" varchar(191) PRIMARY KEY NOT NULL,
	"user_id" varchar(191) NOT NULL,
	"fingerprint" varchar(64) NOT NULL,
	"app" text,
	"title" text,
	"text" text,
	"status" text NOT NULL,
	"reason" text,
	"transaction_id" varchar(191),
	"reconciled_at" timestamp with time zone,
	"reconciled_key" text,
	"received_at" timestamp with time zone DEFAULT now() NOT NULL
);
--> statement-breakpoint
CREATE TABLE "notification_tokens" (
	"id" varchar(191) PRIMARY KEY NOT NULL,
	"user_id" varchar(191) NOT NULL,
	"token_hash" varchar(64) NOT NULL,
	"token_prefix" varchar(16) NOT NULL,
	"created_at" timestamp with time zone DEFAULT now() NOT NULL,
	"last_used_at" timestamp with time zone,
	CONSTRAINT "notification_tokens_user_id_unique" UNIQUE("user_id"),
	CONSTRAINT "notification_tokens_token_hash_unique" UNIQUE("token_hash")
);
--> statement-breakpoint
ALTER TABLE "notification_events" ADD CONSTRAINT "notification_events_user_id_users_id_fk" FOREIGN KEY ("user_id") REFERENCES "public"."users"("id") ON DELETE cascade ON UPDATE no action;--> statement-breakpoint
ALTER TABLE "notification_events" ADD CONSTRAINT "notification_events_transaction_id_transactions_id_fk" FOREIGN KEY ("transaction_id") REFERENCES "public"."transactions"("id") ON DELETE set null ON UPDATE no action;--> statement-breakpoint
ALTER TABLE "notification_tokens" ADD CONSTRAINT "notification_tokens_user_id_users_id_fk" FOREIGN KEY ("user_id") REFERENCES "public"."users"("id") ON DELETE cascade ON UPDATE no action;--> statement-breakpoint
CREATE INDEX "idx_notification_events_user_received" ON "notification_events" USING btree ("user_id","received_at");--> statement-breakpoint
CREATE INDEX "idx_notification_events_user_fingerprint" ON "notification_events" USING btree ("user_id","fingerprint");--> statement-breakpoint
CREATE INDEX "idx_notification_events_transaction" ON "notification_events" USING btree ("transaction_id");