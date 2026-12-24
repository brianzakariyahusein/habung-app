-- CreateSchema
CREATE SCHEMA IF NOT EXISTS "public";

-- CreateEnum
CREATE TYPE "UserStatus" AS ENUM ('ACTIVE', 'DISABLED', 'DELETED');

-- CreateEnum
CREATE TYPE "Theme" AS ENUM ('SYSTEM', 'LIGHT', 'DARK');

-- CreateEnum
CREATE TYPE "WeekStart" AS ENUM ('MONDAY', 'SUNDAY');

-- CreateEnum
CREATE TYPE "ReminderType" AS ENUM ('UNCATEGORIZED_EVENING', 'BUDGET_ALERT', 'PAYMENT_ROUTINE_7D', 'PAYMENT_ROUTINE_1D', 'SAVINGS_GOAL', 'INVESTMENT_PRICE_CHANGE', 'FINANCE_TIPS', 'NEW_TRANSACTION', 'WEEKLY_SUMMARY');

-- CreateEnum
CREATE TYPE "AccountType" AS ENUM ('DEBIT', 'CREDIT', 'EWALLET', 'CASH', 'OTHER');

-- CreateEnum
CREATE TYPE "AccountStatus" AS ENUM ('ACTIVE', 'ARCHIVED');

-- CreateEnum
CREATE TYPE "AccountBalanceAuditAction" AS ENUM ('EDIT_INITIAL_BALANCE', 'EDIT_ACCOUNT_INFO', 'ARCHIVE', 'RESTORE');

-- CreateEnum
CREATE TYPE "CategoryType" AS ENUM ('INCOME', 'EXPENSE');

-- CreateEnum
CREATE TYPE "CategoryStatus" AS ENUM ('ACTIVE', 'ARCHIVED');

-- CreateEnum
CREATE TYPE "TransactionType" AS ENUM ('INCOME', 'EXPENSE', 'TRANSFER_OUT', 'TRANSFER_IN');

-- CreateEnum
CREATE TYPE "TransactionStatus" AS ENUM ('PENDING_REVIEW', 'POSTED', 'VOIDED');

-- CreateEnum
CREATE TYPE "TransactionSource" AS ENUM ('MANUAL', 'NOTIFICATION', 'EMAIL', 'RECEIPT', 'CHAT', 'VOICE');

-- CreateEnum
CREATE TYPE "CategorizationSource" AS ENUM ('SYSTEM_DEFAULT', 'USER_CORRECTED', 'LEARNED_RULE', 'AI');

-- CreateEnum
CREATE TYPE "TransactionAuditAction" AS ENUM ('CREATED', 'UPDATED', 'CONFIRMED', 'DISMISSED', 'VOIDED', 'CATEGORY_CHANGED', 'DUPLICATE_LINKED', 'SOURCE_MERGED', 'SOURCE_SPLIT', 'ATTACHMENT_LINKED');

-- CreateEnum
CREATE TYPE "IngestionSource" AS ENUM ('NOTIFICATION', 'EMAIL', 'RECEIPT');

-- CreateEnum
CREATE TYPE "IngestionStatus" AS ENUM ('RECEIVED', 'PARSED', 'NEEDS_REVIEW', 'POSTED', 'MERGED', 'REJECTED', 'DUPLICATE', 'FAILED');

-- CreateEnum
CREATE TYPE "OcrStatus" AS ENUM ('NOT_STARTED', 'TEXT_EXTRACTED', 'PARSED', 'FAILED');

-- CreateEnum
CREATE TYPE "ImportRangeOption" AS ENUM ('LAST_7_DAYS', 'LAST_30_DAYS', 'CUSTOM');

-- CreateEnum
CREATE TYPE "ImportStatus" AS ENUM ('UPLOADED', 'VALIDATING', 'PREVIEW_READY', 'IMPORTING', 'COMPLETED', 'PARTIAL', 'FAILED');

-- CreateEnum
CREATE TYPE "HistoricalTransactionType" AS ENUM ('INCOME', 'EXPENSE');

-- CreateEnum
CREATE TYPE "BudgetPeriod" AS ENUM ('DAILY', 'WEEKLY', 'MONTHLY');

-- CreateEnum
CREATE TYPE "BudgetStatus" AS ENUM ('ACTIVE', 'ARCHIVED');

-- CreateEnum
CREATE TYPE "SavingsGoalStatus" AS ENUM ('ACTIVE', 'COMPLETED', 'ARCHIVED');

-- CreateEnum
CREATE TYPE "SavingsContributionStatus" AS ENUM ('CONFIRMED', 'VOIDED');

-- CreateEnum
CREATE TYPE "PaymentPeriod" AS ENUM ('DAILY', 'WEEKLY', 'MONTHLY', 'YEARLY');

-- CreateEnum
CREATE TYPE "PaymentRoutineStatus" AS ENUM ('ACTIVE', 'PAUSED', 'ARCHIVED');

-- CreateEnum
CREATE TYPE "AssetType" AS ENUM ('MUTUAL_FUND', 'STOCK', 'CRYPTO', 'GOLD', 'INDEX');

-- CreateEnum
CREATE TYPE "InstrumentStatus" AS ENUM ('ACTIVE', 'INACTIVE');

-- CreateEnum
CREATE TYPE "MarketFreshness" AS ENUM ('LIVE', 'DELAYED', 'STALE');

-- CreateEnum
CREATE TYPE "MarketInterval" AS ENUM ('INTRADAY', 'DAILY');

-- CreateEnum
CREATE TYPE "InvestmentSide" AS ENUM ('BUY', 'SELL');

-- CreateEnum
CREATE TYPE "InvestmentTransactionStatus" AS ENUM ('POSTED', 'VOIDED');

-- CreateEnum
CREATE TYPE "ChatRole" AS ENUM ('USER', 'ASSISTANT', 'SYSTEM');

-- CreateEnum
CREATE TYPE "InputMode" AS ENUM ('TEXT', 'VOICE');

-- CreateEnum
CREATE TYPE "DraftStatus" AS ENUM ('NONE', 'DRAFT', 'CONFIRMED', 'DISCARDED');

-- CreateEnum
CREATE TYPE "IntegrationProvider" AS ENUM ('GMAIL');

-- CreateEnum
CREATE TYPE "IntegrationType" AS ENUM ('EMAIL');

-- CreateEnum
CREATE TYPE "IntegrationStatus" AS ENUM ('CONNECTED', 'ERROR', 'DISCONNECTED');

-- CreateEnum
CREATE TYPE "AiInsightType" AS ENUM ('SPENDING_PATTERN', 'BUDGET_SUGGESTION', 'UNUSUAL_SPENDING', 'WEEKLY_SUMMARY', 'GENERAL');

-- CreateEnum
CREATE TYPE "ReminderDeliveryStatus" AS ENUM ('SCHEDULED', 'SENT', 'FAILED', 'SKIPPED');

-- CreateEnum
CREATE TYPE "NotificationType" AS ENUM ('NEW_TRANSACTION', 'BUDGET_ALERT', 'PAYMENT_ROUTINE_DUE', 'SAVINGS_PROGRESS', 'INVESTMENT_PRICE_CHANGE', 'UNCATEGORIZED_REMINDER', 'FINANCE_TIP', 'WEEKLY_SUMMARY', 'SYSTEM');

-- CreateEnum
CREATE TYPE "ExportSource" AS ENUM ('ACTIVITY', 'PRIVACY');

-- CreateEnum
CREATE TYPE "ExportFormat" AS ENUM ('CSV');

-- CreateEnum
CREATE TYPE "ExportStatus" AS ENUM ('QUEUED', 'PROCESSING', 'READY', 'FAILED', 'EXPIRED');

-- CreateTable
CREATE TABLE "users" (
    "id" UUID NOT NULL,
    "email" TEXT NOT NULL,
    "phone_number" TEXT,
    "password_hash" TEXT,
    "google_subject" TEXT,
    "google_email_verified" BOOLEAN NOT NULL DEFAULT false,
    "status" "UserStatus" NOT NULL DEFAULT 'ACTIVE',
    "created_at" TIMESTAMPTZ(6) NOT NULL DEFAULT CURRENT_TIMESTAMP,
    "updated_at" TIMESTAMPTZ(6) NOT NULL,

    CONSTRAINT "users_pkey" PRIMARY KEY ("id")
);

-- CreateTable
CREATE TABLE "user_profiles" (
    "user_id" UUID NOT NULL,
    "full_name" TEXT NOT NULL,
    "avatar_storage_key" TEXT,
    "onboarding_completed_at" TIMESTAMPTZ(6),
    "residence_location" TEXT,
    "daily_needs_notes" TEXT,
    "spending_habits_notes" TEXT,
    "financial_preferences" JSONB,
    "created_at" TIMESTAMPTZ(6) NOT NULL DEFAULT CURRENT_TIMESTAMP,
    "updated_at" TIMESTAMPTZ(6) NOT NULL,

    CONSTRAINT "user_profiles_pkey" PRIMARY KEY ("user_id")
);

-- CreateTable
CREATE TABLE "user_preferences" (
    "user_id" UUID NOT NULL,
    "timezone" TEXT NOT NULL DEFAULT 'Asia/Jakarta',
    "language" TEXT NOT NULL DEFAULT 'id-ID',
    "currency" CHAR(3) NOT NULL DEFAULT 'IDR',
    "week_start" "WeekStart" NOT NULL DEFAULT 'MONDAY',
    "budget_month_start_day" SMALLINT NOT NULL DEFAULT 1,
    "date_format" TEXT NOT NULL DEFAULT 'dd/MM/yyyy',
    "theme" "Theme" NOT NULL DEFAULT 'SYSTEM',
    "home_page" TEXT NOT NULL DEFAULT 'BERANDA',
    "hide_balance" BOOLEAN NOT NULL DEFAULT false,
    "usage_analytics_enabled" BOOLEAN NOT NULL DEFAULT false,
    "personalization_enabled" BOOLEAN NOT NULL DEFAULT true,
    "ai_home_suggestions_enabled" BOOLEAN NOT NULL DEFAULT true,
    "weekly_ai_summary_enabled" BOOLEAN NOT NULL DEFAULT true,
    "payment_routines_enabled" BOOLEAN NOT NULL DEFAULT true,
    "created_at" TIMESTAMPTZ(6) NOT NULL DEFAULT CURRENT_TIMESTAMP,
    "updated_at" TIMESTAMPTZ(6) NOT NULL,

    CONSTRAINT "user_preferences_pkey" PRIMARY KEY ("user_id")
);

-- CreateTable
CREATE TABLE "reminder_preferences" (
    "id" UUID NOT NULL,
    "user_id" UUID NOT NULL,
    "type" "ReminderType" NOT NULL,
    "enabled" BOOLEAN NOT NULL DEFAULT true,
    "preferred_time" TIME(0),
    "created_at" TIMESTAMPTZ(6) NOT NULL DEFAULT CURRENT_TIMESTAMP,
    "updated_at" TIMESTAMPTZ(6) NOT NULL,

    CONSTRAINT "reminder_preferences_pkey" PRIMARY KEY ("id")
);

-- CreateTable
CREATE TABLE "devices" (
    "id" UUID NOT NULL,
    "user_id" UUID NOT NULL,
    "device_name" TEXT NOT NULL,
    "platform" TEXT NOT NULL DEFAULT 'ANDROID',
    "fcm_token" TEXT,
    "last_seen_at" TIMESTAMPTZ(6),
    "created_at" TIMESTAMPTZ(6) NOT NULL DEFAULT CURRENT_TIMESTAMP,
    "updated_at" TIMESTAMPTZ(6) NOT NULL,

    CONSTRAINT "devices_pkey" PRIMARY KEY ("id")
);

-- CreateTable
CREATE TABLE "refresh_tokens" (
    "id" UUID NOT NULL,
    "user_id" UUID NOT NULL,
    "device_id" UUID,
    "token_hash" TEXT NOT NULL,
    "expires_at" TIMESTAMPTZ(6) NOT NULL,
    "revoked_at" TIMESTAMPTZ(6),
    "last_used_at" TIMESTAMPTZ(6),
    "created_at" TIMESTAMPTZ(6) NOT NULL DEFAULT CURRENT_TIMESTAMP,
    "updated_at" TIMESTAMPTZ(6) NOT NULL,

    CONSTRAINT "refresh_tokens_pkey" PRIMARY KEY ("id")
);

-- CreateTable
CREATE TABLE "accounts" (
    "id" UUID NOT NULL,
    "user_id" UUID NOT NULL,
    "name" TEXT NOT NULL,
    "institution_code" TEXT,
    "institution_name" TEXT,
    "institution_logo_key" TEXT,
    "account_number" TEXT,
    "holder_name" TEXT,
    "type" "AccountType" NOT NULL,
    "color" TEXT NOT NULL,
    "icon" TEXT NOT NULL,
    "currency" CHAR(3) NOT NULL DEFAULT 'IDR',
    "initial_balance_minor" BIGINT NOT NULL,
    "initial_balance_date" TIMESTAMPTZ(6) NOT NULL,
    "current_balance_minor" BIGINT NOT NULL,
    "status" "AccountStatus" NOT NULL DEFAULT 'ACTIVE',
    "sort_order" INTEGER NOT NULL DEFAULT 0,
    "version" INTEGER NOT NULL DEFAULT 1,
    "archived_at" TIMESTAMPTZ(6),
    "created_at" TIMESTAMPTZ(6) NOT NULL DEFAULT CURRENT_TIMESTAMP,
    "updated_at" TIMESTAMPTZ(6) NOT NULL,

    CONSTRAINT "accounts_pkey" PRIMARY KEY ("id")
);

-- CreateTable
CREATE TABLE "account_balance_audits" (
    "id" UUID NOT NULL,
    "account_id" UUID NOT NULL,
    "user_id" UUID NOT NULL,
    "action" "AccountBalanceAuditAction" NOT NULL,
    "previous_initial_balance_minor" BIGINT NOT NULL,
    "new_initial_balance_minor" BIGINT NOT NULL,
    "previous_initial_balance_date" TIMESTAMPTZ(6) NOT NULL,
    "new_initial_balance_date" TIMESTAMPTZ(6) NOT NULL,
    "previous_current_balance_minor" BIGINT NOT NULL,
    "new_current_balance_minor" BIGINT NOT NULL,
    "reason" TEXT,
    "created_at" TIMESTAMPTZ(6) NOT NULL DEFAULT CURRENT_TIMESTAMP,
    "updated_at" TIMESTAMPTZ(6) NOT NULL,

    CONSTRAINT "account_balance_audits_pkey" PRIMARY KEY ("id")
);

-- CreateTable
CREATE TABLE "categories" (
    "id" UUID NOT NULL,
    "user_id" UUID,
    "name" TEXT NOT NULL,
    "type" "CategoryType" NOT NULL,
    "description" TEXT,
    "icon" TEXT NOT NULL,
    "color" TEXT NOT NULL,
    "is_custom" BOOLEAN NOT NULL DEFAULT false,
    "status" "CategoryStatus" NOT NULL DEFAULT 'ACTIVE',
    "created_at" TIMESTAMPTZ(6) NOT NULL DEFAULT CURRENT_TIMESTAMP,
    "updated_at" TIMESTAMPTZ(6) NOT NULL,

    CONSTRAINT "categories_pkey" PRIMARY KEY ("id")
);

-- CreateTable
CREATE TABLE "transactions" (
    "id" UUID NOT NULL,
    "user_id" UUID NOT NULL,
    "account_id" UUID NOT NULL,
    "type" "TransactionType" NOT NULL,
    "amount_minor" BIGINT NOT NULL,
    "currency" CHAR(3) NOT NULL DEFAULT 'IDR',
    "occurred_at" TIMESTAMPTZ(6) NOT NULL,
    "description" TEXT,
    "notes" TEXT,
    "category_id" UUID,
    "status" "TransactionStatus" NOT NULL DEFAULT 'POSTED',
    "source" "TransactionSource" NOT NULL DEFAULT 'MANUAL',
    "transfer_group_id" UUID,
    "source_integration_id" UUID,
    "source_reference" TEXT,
    "extraction_confidence" DECIMAL(5,4),
    "extraction_metadata" JSONB,
    "categorization_source" "CategorizationSource",
    "categorization_confidence" DECIMAL(5,4),
    "uncategorized" BOOLEAN NOT NULL DEFAULT false,
    "duplicate_of_transaction_id" UUID,
    "client_mutation_id" UUID,
    "posted_at" TIMESTAMPTZ(6),
    "voided_at" TIMESTAMPTZ(6),
    "created_at" TIMESTAMPTZ(6) NOT NULL DEFAULT CURRENT_TIMESTAMP,
    "updated_at" TIMESTAMPTZ(6) NOT NULL,

    CONSTRAINT "transactions_pkey" PRIMARY KEY ("id")
);

-- CreateTable
CREATE TABLE "transaction_audit_logs" (
    "id" UUID NOT NULL,
    "transaction_id" UUID NOT NULL,
    "user_id" UUID NOT NULL,
    "action" "TransactionAuditAction" NOT NULL,
    "before_json" JSONB,
    "after_json" JSONB,
    "created_at" TIMESTAMPTZ(6) NOT NULL DEFAULT CURRENT_TIMESTAMP,
    "updated_at" TIMESTAMPTZ(6) NOT NULL,

    CONSTRAINT "transaction_audit_logs_pkey" PRIMARY KEY ("id")
);

-- CreateTable
CREATE TABLE "ingestion_events" (
    "id" UUID NOT NULL,
    "user_id" UUID NOT NULL,
    "source" "IngestionSource" NOT NULL,
    "source_key" TEXT NOT NULL,
    "dedupe_hash" TEXT NOT NULL,
    "parser_version" TEXT NOT NULL,
    "raw_payload_encrypted" BYTEA,
    "parsed_json" JSONB,
    "processing_status" "IngestionStatus" NOT NULL,
    "transaction_id" UUID,
    "error_code" TEXT,
    "processed_at" TIMESTAMPTZ(6),
    "created_at" TIMESTAMPTZ(6) NOT NULL DEFAULT CURRENT_TIMESTAMP,
    "updated_at" TIMESTAMPTZ(6) NOT NULL,

    CONSTRAINT "ingestion_events_pkey" PRIMARY KEY ("id")
);

-- CreateTable
CREATE TABLE "receipt_attachments" (
    "id" UUID NOT NULL,
    "user_id" UUID NOT NULL,
    "transaction_id" UUID,
    "storage_key" TEXT NOT NULL,
    "mime_type" TEXT NOT NULL,
    "file_size_bytes" INTEGER NOT NULL,
    "ocr_status" "OcrStatus" NOT NULL DEFAULT 'NOT_STARTED',
    "ocr_text" TEXT,
    "ocr_result" JSONB,
    "deleted_at" TIMESTAMPTZ(6),
    "created_at" TIMESTAMPTZ(6) NOT NULL DEFAULT CURRENT_TIMESTAMP,
    "updated_at" TIMESTAMPTZ(6) NOT NULL,

    CONSTRAINT "receipt_attachments_pkey" PRIMARY KEY ("id")
);

-- CreateTable
CREATE TABLE "historical_import_batches" (
    "id" UUID NOT NULL,
    "user_id" UUID NOT NULL,
    "file_name" TEXT NOT NULL,
    "file_type" TEXT NOT NULL,
    "storage_key" TEXT,
    "range_option" "ImportRangeOption" NOT NULL DEFAULT 'CUSTOM',
    "status" "ImportStatus" NOT NULL DEFAULT 'UPLOADED',
    "account_id" UUID,
    "row_count_total" INTEGER,
    "row_count_valid" INTEGER,
    "row_count_invalid" INTEGER,
    "column_mapping" JSONB,
    "error_report" JSONB,
    "completed_at" TIMESTAMPTZ(6),
    "created_at" TIMESTAMPTZ(6) NOT NULL DEFAULT CURRENT_TIMESTAMP,
    "updated_at" TIMESTAMPTZ(6) NOT NULL,

    CONSTRAINT "historical_import_batches_pkey" PRIMARY KEY ("id")
);

-- CreateTable
CREATE TABLE "historical_transactions" (
    "id" UUID NOT NULL,
    "user_id" UUID NOT NULL,
    "import_batch_id" UUID NOT NULL,
    "account_id" UUID,
    "amount_minor" BIGINT NOT NULL,
    "currency" CHAR(3) NOT NULL DEFAULT 'IDR',
    "type" "HistoricalTransactionType" NOT NULL,
    "occurred_at" TIMESTAMPTZ(6) NOT NULL,
    "description" TEXT,
    "merchant_normalized" TEXT,
    "category_id" UUID,
    "raw_row" JSONB,
    "created_at" TIMESTAMPTZ(6) NOT NULL DEFAULT CURRENT_TIMESTAMP,
    "updated_at" TIMESTAMPTZ(6) NOT NULL,

    CONSTRAINT "historical_transactions_pkey" PRIMARY KEY ("id")
);

-- CreateTable
CREATE TABLE "budgets" (
    "id" UUID NOT NULL,
    "user_id" UUID NOT NULL,
    "category_id" UUID NOT NULL,
    "amount_minor" BIGINT NOT NULL,
    "currency" CHAR(3) NOT NULL DEFAULT 'IDR',
    "period_type" "BudgetPeriod" NOT NULL,
    "start_date" DATE NOT NULL,
    "end_date" DATE,
    "status" "BudgetStatus" NOT NULL DEFAULT 'ACTIVE',
    "created_at" TIMESTAMPTZ(6) NOT NULL DEFAULT CURRENT_TIMESTAMP,
    "updated_at" TIMESTAMPTZ(6) NOT NULL,

    CONSTRAINT "budgets_pkey" PRIMARY KEY ("id")
);

-- CreateTable
CREATE TABLE "savings_goals" (
    "id" UUID NOT NULL,
    "user_id" UUID NOT NULL,
    "name" TEXT NOT NULL,
    "target_amount_minor" BIGINT NOT NULL,
    "currency" CHAR(3) NOT NULL DEFAULT 'IDR',
    "target_date" DATE,
    "icon" TEXT NOT NULL,
    "status" "SavingsGoalStatus" NOT NULL DEFAULT 'ACTIVE',
    "created_at" TIMESTAMPTZ(6) NOT NULL DEFAULT CURRENT_TIMESTAMP,
    "updated_at" TIMESTAMPTZ(6) NOT NULL,

    CONSTRAINT "savings_goals_pkey" PRIMARY KEY ("id")
);

-- CreateTable
CREATE TABLE "savings_contributions" (
    "id" UUID NOT NULL,
    "savings_goal_id" UUID NOT NULL,
    "user_id" UUID NOT NULL,
    "amount_minor" BIGINT NOT NULL,
    "contributed_at" DATE NOT NULL,
    "source_account_id" UUID,
    "note" TEXT,
    "status" "SavingsContributionStatus" NOT NULL DEFAULT 'CONFIRMED',
    "created_at" TIMESTAMPTZ(6) NOT NULL DEFAULT CURRENT_TIMESTAMP,
    "updated_at" TIMESTAMPTZ(6) NOT NULL,

    CONSTRAINT "savings_contributions_pkey" PRIMARY KEY ("id")
);

-- CreateTable
CREATE TABLE "payment_routines" (
    "id" UUID NOT NULL,
    "user_id" UUID NOT NULL,
    "name" TEXT NOT NULL,
    "amount_minor" BIGINT NOT NULL,
    "currency" CHAR(3) NOT NULL DEFAULT 'IDR',
    "period_type" "PaymentPeriod" NOT NULL,
    "start_date" DATE NOT NULL,
    "next_due_date" DATE NOT NULL,
    "category_id" UUID,
    "reminder_7d_enabled" BOOLEAN NOT NULL DEFAULT true,
    "reminder_1d_enabled" BOOLEAN NOT NULL DEFAULT true,
    "auto_detected" BOOLEAN NOT NULL DEFAULT false,
    "source_transaction_id" UUID,
    "status" "PaymentRoutineStatus" NOT NULL DEFAULT 'ACTIVE',
    "created_at" TIMESTAMPTZ(6) NOT NULL DEFAULT CURRENT_TIMESTAMP,
    "updated_at" TIMESTAMPTZ(6) NOT NULL,

    CONSTRAINT "payment_routines_pkey" PRIMARY KEY ("id")
);

-- CreateTable
CREATE TABLE "investment_instruments" (
    "id" UUID NOT NULL,
    "symbol" TEXT NOT NULL,
    "name" TEXT NOT NULL,
    "asset_type" "AssetType" NOT NULL,
    "exchange" TEXT,
    "currency" CHAR(3) NOT NULL DEFAULT 'IDR',
    "unit_label" TEXT,
    "is_tradable" BOOLEAN NOT NULL DEFAULT true,
    "status" "InstrumentStatus" NOT NULL DEFAULT 'ACTIVE',
    "created_at" TIMESTAMPTZ(6) NOT NULL DEFAULT CURRENT_TIMESTAMP,
    "updated_at" TIMESTAMPTZ(6) NOT NULL,

    CONSTRAINT "investment_instruments_pkey" PRIMARY KEY ("id")
);

-- CreateTable
CREATE TABLE "market_quotes" (
    "instrument_id" UUID NOT NULL,
    "price" DECIMAL(24,8) NOT NULL,
    "previous_close" DECIMAL(24,8),
    "change_percent" DECIMAL(12,6),
    "quoted_at" TIMESTAMPTZ(6) NOT NULL,
    "source" TEXT NOT NULL,
    "freshness" "MarketFreshness" NOT NULL DEFAULT 'STALE',
    "created_at" TIMESTAMPTZ(6) NOT NULL DEFAULT CURRENT_TIMESTAMP,
    "updated_at" TIMESTAMPTZ(6) NOT NULL,

    CONSTRAINT "market_quotes_pkey" PRIMARY KEY ("instrument_id")
);

-- CreateTable
CREATE TABLE "market_price_history" (
    "id" UUID NOT NULL,
    "instrument_id" UUID NOT NULL,
    "price" DECIMAL(24,8) NOT NULL,
    "quoted_at" TIMESTAMPTZ(6) NOT NULL,
    "interval" "MarketInterval" NOT NULL,
    "source" TEXT NOT NULL,
    "created_at" TIMESTAMPTZ(6) NOT NULL DEFAULT CURRENT_TIMESTAMP,
    "updated_at" TIMESTAMPTZ(6) NOT NULL,

    CONSTRAINT "market_price_history_pkey" PRIMARY KEY ("id")
);

-- CreateTable
CREATE TABLE "investment_transactions" (
    "id" UUID NOT NULL,
    "user_id" UUID NOT NULL,
    "instrument_id" UUID NOT NULL,
    "side" "InvestmentSide" NOT NULL,
    "amount_minor" BIGINT NOT NULL,
    "quantity" DECIMAL(24,8) NOT NULL,
    "unit_price" DECIMAL(24,8) NOT NULL,
    "occurred_at" TIMESTAMPTZ(6) NOT NULL,
    "note" TEXT,
    "status" "InvestmentTransactionStatus" NOT NULL DEFAULT 'POSTED',
    "client_mutation_id" UUID,
    "created_at" TIMESTAMPTZ(6) NOT NULL DEFAULT CURRENT_TIMESTAMP,
    "updated_at" TIMESTAMPTZ(6) NOT NULL,

    CONSTRAINT "investment_transactions_pkey" PRIMARY KEY ("id")
);

-- CreateTable
CREATE TABLE "chat_messages" (
    "id" UUID NOT NULL,
    "user_id" UUID NOT NULL,
    "session_id" UUID NOT NULL,
    "role" "ChatRole" NOT NULL,
    "input_mode" "InputMode" NOT NULL DEFAULT 'TEXT',
    "content" TEXT NOT NULL,
    "intent" TEXT,
    "draft_json" JSONB,
    "draft_status" "DraftStatus" NOT NULL DEFAULT 'NONE',
    "linked_transaction_id" UUID,
    "confirmed_at" TIMESTAMPTZ(6),
    "created_at" TIMESTAMPTZ(6) NOT NULL DEFAULT CURRENT_TIMESTAMP,
    "updated_at" TIMESTAMPTZ(6) NOT NULL,

    CONSTRAINT "chat_messages_pkey" PRIMARY KEY ("id")
);

-- CreateTable
CREATE TABLE "categorization_feedback" (
    "id" UUID NOT NULL,
    "user_id" UUID NOT NULL,
    "transaction_id" UUID NOT NULL,
    "suggested_category_id" UUID,
    "confirmed_category_id" UUID NOT NULL,
    "merchant_key" TEXT NOT NULL,
    "created_at" TIMESTAMPTZ(6) NOT NULL DEFAULT CURRENT_TIMESTAMP,
    "updated_at" TIMESTAMPTZ(6) NOT NULL,

    CONSTRAINT "categorization_feedback_pkey" PRIMARY KEY ("id")
);

-- CreateTable
CREATE TABLE "category_rules" (
    "id" UUID NOT NULL,
    "user_id" UUID NOT NULL,
    "merchant_key" TEXT NOT NULL,
    "category_id" UUID NOT NULL,
    "confidence" DECIMAL(5,4) NOT NULL,
    "hit_count" INTEGER NOT NULL DEFAULT 1,
    "last_confirmed_at" TIMESTAMPTZ(6),
    "created_at" TIMESTAMPTZ(6) NOT NULL DEFAULT CURRENT_TIMESTAMP,
    "updated_at" TIMESTAMPTZ(6) NOT NULL,

    CONSTRAINT "category_rules_pkey" PRIMARY KEY ("id")
);

-- CreateTable
CREATE TABLE "integration_sources" (
    "id" UUID NOT NULL,
    "user_id" UUID NOT NULL,
    "provider" "IntegrationProvider" NOT NULL,
    "integration_type" "IntegrationType" NOT NULL,
    "external_account_ref" TEXT,
    "encrypted_refresh_token" BYTEA NOT NULL,
    "encrypted_access_token" BYTEA,
    "token_expires_at" TIMESTAMPTZ(6),
    "scopes" TEXT[],
    "status" "IntegrationStatus" NOT NULL DEFAULT 'CONNECTED',
    "last_sync_at" TIMESTAMPTZ(6),
    "last_history_id" TEXT,
    "created_at" TIMESTAMPTZ(6) NOT NULL DEFAULT CURRENT_TIMESTAMP,
    "updated_at" TIMESTAMPTZ(6) NOT NULL,

    CONSTRAINT "integration_sources_pkey" PRIMARY KEY ("id")
);

-- CreateTable
CREATE TABLE "oauth_states" (
    "id" UUID NOT NULL,
    "user_id" UUID NOT NULL,
    "provider" "IntegrationProvider" NOT NULL,
    "state_hash" TEXT NOT NULL,
    "encrypted_code_verifier" BYTEA,
    "redirect_uri" TEXT NOT NULL,
    "expires_at" TIMESTAMPTZ(6) NOT NULL,
    "consumed_at" TIMESTAMPTZ(6),
    "created_at" TIMESTAMPTZ(6) NOT NULL DEFAULT CURRENT_TIMESTAMP,
    "updated_at" TIMESTAMPTZ(6) NOT NULL,

    CONSTRAINT "oauth_states_pkey" PRIMARY KEY ("id")
);

-- CreateTable
CREATE TABLE "ai_insights" (
    "id" UUID NOT NULL,
    "user_id" UUID NOT NULL,
    "type" "AiInsightType" NOT NULL,
    "title" TEXT NOT NULL,
    "body" TEXT NOT NULL,
    "data_json" JSONB,
    "provider" TEXT,
    "model" TEXT,
    "generated_at" TIMESTAMPTZ(6) NOT NULL DEFAULT CURRENT_TIMESTAMP,
    "expires_at" TIMESTAMPTZ(6),
    "created_at" TIMESTAMPTZ(6) NOT NULL DEFAULT CURRENT_TIMESTAMP,
    "updated_at" TIMESTAMPTZ(6) NOT NULL,

    CONSTRAINT "ai_insights_pkey" PRIMARY KEY ("id")
);

-- CreateTable
CREATE TABLE "reminder_deliveries" (
    "id" UUID NOT NULL,
    "user_id" UUID NOT NULL,
    "reminder_type" TEXT NOT NULL,
    "period_key" TEXT NOT NULL,
    "status" "ReminderDeliveryStatus" NOT NULL DEFAULT 'SCHEDULED',
    "scheduled_for" TIMESTAMPTZ(6) NOT NULL,
    "sent_at" TIMESTAMPTZ(6),
    "created_at" TIMESTAMPTZ(6) NOT NULL DEFAULT CURRENT_TIMESTAMP,
    "updated_at" TIMESTAMPTZ(6) NOT NULL,

    CONSTRAINT "reminder_deliveries_pkey" PRIMARY KEY ("id")
);

-- CreateTable
CREATE TABLE "notifications" (
    "id" UUID NOT NULL,
    "user_id" UUID NOT NULL,
    "type" "NotificationType" NOT NULL,
    "title" TEXT NOT NULL,
    "body" TEXT NOT NULL,
    "data_json" JSONB,
    "read_at" TIMESTAMPTZ(6),
    "created_at" TIMESTAMPTZ(6) NOT NULL DEFAULT CURRENT_TIMESTAMP,
    "updated_at" TIMESTAMPTZ(6) NOT NULL,

    CONSTRAINT "notifications_pkey" PRIMARY KEY ("id")
);

-- CreateTable
CREATE TABLE "export_jobs" (
    "id" UUID NOT NULL,
    "user_id" UUID NOT NULL,
    "source" "ExportSource" NOT NULL,
    "format" "ExportFormat" NOT NULL DEFAULT 'CSV',
    "filters_json" JSONB,
    "status" "ExportStatus" NOT NULL DEFAULT 'QUEUED',
    "storage_key" TEXT,
    "row_count" INTEGER,
    "error_code" TEXT,
    "expires_at" TIMESTAMPTZ(6),
    "completed_at" TIMESTAMPTZ(6),
    "created_at" TIMESTAMPTZ(6) NOT NULL DEFAULT CURRENT_TIMESTAMP,
    "updated_at" TIMESTAMPTZ(6) NOT NULL,

    CONSTRAINT "export_jobs_pkey" PRIMARY KEY ("id")
);

-- CreateTable
CREATE TABLE "idempotency_keys" (
    "id" UUID NOT NULL,
    "user_id" UUID NOT NULL,
    "key" TEXT NOT NULL,
    "method" TEXT NOT NULL,
    "path" TEXT NOT NULL,
    "request_hash" TEXT NOT NULL,
    "status_code" INTEGER,
    "response_json" JSONB,
    "created_at" TIMESTAMPTZ(6) NOT NULL DEFAULT CURRENT_TIMESTAMP,
    "expires_at" TIMESTAMPTZ(6) NOT NULL,

    CONSTRAINT "idempotency_keys_pkey" PRIMARY KEY ("id")
);

-- CreateIndex
CREATE UNIQUE INDEX "users_email_key" ON "users"("email");

-- CreateIndex
CREATE UNIQUE INDEX "users_phone_number_key" ON "users"("phone_number");

-- CreateIndex
CREATE UNIQUE INDEX "users_google_subject_key" ON "users"("google_subject");

-- CreateIndex
CREATE UNIQUE INDEX "reminder_preferences_user_id_type_key" ON "reminder_preferences"("user_id", "type");

-- CreateIndex
CREATE UNIQUE INDEX "devices_fcm_token_key" ON "devices"("fcm_token");

-- CreateIndex
CREATE INDEX "devices_user_id_idx" ON "devices"("user_id");

-- CreateIndex
CREATE UNIQUE INDEX "refresh_tokens_token_hash_key" ON "refresh_tokens"("token_hash");

-- CreateIndex
CREATE INDEX "refresh_tokens_user_id_revoked_at_idx" ON "refresh_tokens"("user_id", "revoked_at");

-- CreateIndex
CREATE INDEX "accounts_user_id_status_sort_order_idx" ON "accounts"("user_id", "status", "sort_order");

-- CreateIndex
CREATE INDEX "account_balance_audits_account_id_created_at_idx" ON "account_balance_audits"("account_id", "created_at");

-- CreateIndex
CREATE INDEX "account_balance_audits_user_id_created_at_idx" ON "account_balance_audits"("user_id", "created_at");

-- CreateIndex
CREATE INDEX "categories_user_id_type_status_idx" ON "categories"("user_id", "type", "status");

-- CreateIndex
CREATE INDEX "transactions_user_id_occurred_at_idx" ON "transactions"("user_id", "occurred_at");

-- CreateIndex
CREATE INDEX "transactions_user_id_account_id_status_occurred_at_idx" ON "transactions"("user_id", "account_id", "status", "occurred_at");

-- CreateIndex
CREATE INDEX "transactions_user_id_category_id_status_occurred_at_idx" ON "transactions"("user_id", "category_id", "status", "occurred_at");

-- CreateIndex
CREATE INDEX "transactions_user_id_status_idx" ON "transactions"("user_id", "status");

-- CreateIndex
CREATE INDEX "transactions_user_id_status_uncategorized_idx" ON "transactions"("user_id", "status", "uncategorized");

-- CreateIndex
CREATE UNIQUE INDEX "transactions_user_id_client_mutation_id_key" ON "transactions"("user_id", "client_mutation_id");

-- CreateIndex
CREATE UNIQUE INDEX "transactions_user_id_transfer_group_id_type_key" ON "transactions"("user_id", "transfer_group_id", "type");

-- CreateIndex
CREATE INDEX "transaction_audit_logs_transaction_id_created_at_idx" ON "transaction_audit_logs"("transaction_id", "created_at");

-- CreateIndex
CREATE INDEX "transaction_audit_logs_user_id_created_at_idx" ON "transaction_audit_logs"("user_id", "created_at");

-- CreateIndex
CREATE INDEX "ingestion_events_user_id_transaction_id_idx" ON "ingestion_events"("user_id", "transaction_id");

-- CreateIndex
CREATE INDEX "ingestion_events_user_id_dedupe_hash_idx" ON "ingestion_events"("user_id", "dedupe_hash");

-- CreateIndex
CREATE UNIQUE INDEX "ingestion_events_user_id_source_source_key_key" ON "ingestion_events"("user_id", "source", "source_key");

-- CreateIndex
CREATE UNIQUE INDEX "ingestion_events_user_id_source_dedupe_hash_key" ON "ingestion_events"("user_id", "source", "dedupe_hash");

-- CreateIndex
CREATE UNIQUE INDEX "receipt_attachments_storage_key_key" ON "receipt_attachments"("storage_key");

-- CreateIndex
CREATE INDEX "receipt_attachments_user_id_transaction_id_idx" ON "receipt_attachments"("user_id", "transaction_id");

-- CreateIndex
CREATE INDEX "historical_import_batches_user_id_status_idx" ON "historical_import_batches"("user_id", "status");

-- CreateIndex
CREATE INDEX "historical_transactions_user_id_occurred_at_idx" ON "historical_transactions"("user_id", "occurred_at");

-- CreateIndex
CREATE INDEX "historical_transactions_user_id_category_id_idx" ON "historical_transactions"("user_id", "category_id");

-- CreateIndex
CREATE INDEX "budgets_user_id_status_period_type_category_id_idx" ON "budgets"("user_id", "status", "period_type", "category_id");

-- CreateIndex
CREATE INDEX "savings_goals_user_id_status_idx" ON "savings_goals"("user_id", "status");

-- CreateIndex
CREATE INDEX "savings_contributions_user_id_savings_goal_id_contributed_a_idx" ON "savings_contributions"("user_id", "savings_goal_id", "contributed_at");

-- CreateIndex
CREATE INDEX "savings_contributions_user_id_source_account_id_idx" ON "savings_contributions"("user_id", "source_account_id");

-- CreateIndex
CREATE INDEX "payment_routines_user_id_status_next_due_date_idx" ON "payment_routines"("user_id", "status", "next_due_date");

-- CreateIndex
CREATE INDEX "payment_routines_user_id_category_id_idx" ON "payment_routines"("user_id", "category_id");

-- CreateIndex
CREATE UNIQUE INDEX "investment_instruments_symbol_key" ON "investment_instruments"("symbol");

-- CreateIndex
CREATE INDEX "investment_instruments_asset_type_status_idx" ON "investment_instruments"("asset_type", "status");

-- CreateIndex
CREATE INDEX "market_price_history_instrument_id_interval_quoted_at_idx" ON "market_price_history"("instrument_id", "interval", "quoted_at");

-- CreateIndex
CREATE UNIQUE INDEX "market_price_history_instrument_id_interval_quoted_at_key" ON "market_price_history"("instrument_id", "interval", "quoted_at");

-- CreateIndex
CREATE INDEX "investment_transactions_user_id_instrument_id_occurred_at_idx" ON "investment_transactions"("user_id", "instrument_id", "occurred_at");

-- CreateIndex
CREATE INDEX "investment_transactions_user_id_occurred_at_idx" ON "investment_transactions"("user_id", "occurred_at");

-- CreateIndex
CREATE UNIQUE INDEX "investment_transactions_user_id_client_mutation_id_key" ON "investment_transactions"("user_id", "client_mutation_id");

-- CreateIndex
CREATE INDEX "chat_messages_user_id_session_id_created_at_idx" ON "chat_messages"("user_id", "session_id", "created_at");

-- CreateIndex
CREATE INDEX "chat_messages_user_id_linked_transaction_id_idx" ON "chat_messages"("user_id", "linked_transaction_id");

-- CreateIndex
CREATE INDEX "categorization_feedback_user_id_merchant_key_idx" ON "categorization_feedback"("user_id", "merchant_key");

-- CreateIndex
CREATE INDEX "category_rules_user_id_merchant_key_idx" ON "category_rules"("user_id", "merchant_key");

-- CreateIndex
CREATE UNIQUE INDEX "category_rules_user_id_merchant_key_category_id_key" ON "category_rules"("user_id", "merchant_key", "category_id");

-- CreateIndex
CREATE INDEX "integration_sources_user_id_provider_idx" ON "integration_sources"("user_id", "provider");

-- CreateIndex
CREATE UNIQUE INDEX "integration_sources_user_id_provider_external_account_ref_key" ON "integration_sources"("user_id", "provider", "external_account_ref");

-- CreateIndex
CREATE UNIQUE INDEX "oauth_states_state_hash_key" ON "oauth_states"("state_hash");

-- CreateIndex
CREATE INDEX "oauth_states_user_id_provider_idx" ON "oauth_states"("user_id", "provider");

-- CreateIndex
CREATE INDEX "ai_insights_user_id_generated_at_idx" ON "ai_insights"("user_id", "generated_at");

-- CreateIndex
CREATE UNIQUE INDEX "reminder_deliveries_user_id_reminder_type_period_key_key" ON "reminder_deliveries"("user_id", "reminder_type", "period_key");

-- CreateIndex
CREATE INDEX "notifications_user_id_created_at_idx" ON "notifications"("user_id", "created_at");

-- CreateIndex
CREATE INDEX "notifications_user_id_read_at_idx" ON "notifications"("user_id", "read_at");

-- CreateIndex
CREATE INDEX "export_jobs_user_id_created_at_idx" ON "export_jobs"("user_id", "created_at");

-- CreateIndex
CREATE INDEX "idempotency_keys_expires_at_idx" ON "idempotency_keys"("expires_at");

-- CreateIndex
CREATE UNIQUE INDEX "idempotency_keys_user_id_key_key" ON "idempotency_keys"("user_id", "key");

-- AddForeignKey
ALTER TABLE "user_profiles" ADD CONSTRAINT "user_profiles_user_id_fkey" FOREIGN KEY ("user_id") REFERENCES "users"("id") ON DELETE CASCADE ON UPDATE CASCADE;

-- AddForeignKey
ALTER TABLE "user_preferences" ADD CONSTRAINT "user_preferences_user_id_fkey" FOREIGN KEY ("user_id") REFERENCES "users"("id") ON DELETE CASCADE ON UPDATE CASCADE;

-- AddForeignKey
ALTER TABLE "reminder_preferences" ADD CONSTRAINT "reminder_preferences_user_id_fkey" FOREIGN KEY ("user_id") REFERENCES "users"("id") ON DELETE CASCADE ON UPDATE CASCADE;

-- AddForeignKey
ALTER TABLE "devices" ADD CONSTRAINT "devices_user_id_fkey" FOREIGN KEY ("user_id") REFERENCES "users"("id") ON DELETE CASCADE ON UPDATE CASCADE;

-- AddForeignKey
ALTER TABLE "refresh_tokens" ADD CONSTRAINT "refresh_tokens_user_id_fkey" FOREIGN KEY ("user_id") REFERENCES "users"("id") ON DELETE CASCADE ON UPDATE CASCADE;

-- AddForeignKey
ALTER TABLE "refresh_tokens" ADD CONSTRAINT "refresh_tokens_device_id_fkey" FOREIGN KEY ("device_id") REFERENCES "devices"("id") ON DELETE SET NULL ON UPDATE CASCADE;

-- AddForeignKey
ALTER TABLE "accounts" ADD CONSTRAINT "accounts_user_id_fkey" FOREIGN KEY ("user_id") REFERENCES "users"("id") ON DELETE CASCADE ON UPDATE CASCADE;

-- AddForeignKey
ALTER TABLE "account_balance_audits" ADD CONSTRAINT "account_balance_audits_account_id_fkey" FOREIGN KEY ("account_id") REFERENCES "accounts"("id") ON DELETE CASCADE ON UPDATE CASCADE;

-- AddForeignKey
ALTER TABLE "account_balance_audits" ADD CONSTRAINT "account_balance_audits_user_id_fkey" FOREIGN KEY ("user_id") REFERENCES "users"("id") ON DELETE CASCADE ON UPDATE CASCADE;

-- AddForeignKey
ALTER TABLE "categories" ADD CONSTRAINT "categories_user_id_fkey" FOREIGN KEY ("user_id") REFERENCES "users"("id") ON DELETE CASCADE ON UPDATE CASCADE;

-- AddForeignKey
ALTER TABLE "transactions" ADD CONSTRAINT "transactions_user_id_fkey" FOREIGN KEY ("user_id") REFERENCES "users"("id") ON DELETE CASCADE ON UPDATE CASCADE;

-- AddForeignKey
ALTER TABLE "transactions" ADD CONSTRAINT "transactions_account_id_fkey" FOREIGN KEY ("account_id") REFERENCES "accounts"("id") ON DELETE RESTRICT ON UPDATE CASCADE;

-- AddForeignKey
ALTER TABLE "transactions" ADD CONSTRAINT "transactions_category_id_fkey" FOREIGN KEY ("category_id") REFERENCES "categories"("id") ON DELETE SET NULL ON UPDATE CASCADE;

-- AddForeignKey
ALTER TABLE "transactions" ADD CONSTRAINT "transactions_source_integration_id_fkey" FOREIGN KEY ("source_integration_id") REFERENCES "integration_sources"("id") ON DELETE SET NULL ON UPDATE CASCADE;

-- AddForeignKey
ALTER TABLE "transactions" ADD CONSTRAINT "transactions_duplicate_of_transaction_id_fkey" FOREIGN KEY ("duplicate_of_transaction_id") REFERENCES "transactions"("id") ON DELETE SET NULL ON UPDATE CASCADE;

-- AddForeignKey
ALTER TABLE "transaction_audit_logs" ADD CONSTRAINT "transaction_audit_logs_transaction_id_fkey" FOREIGN KEY ("transaction_id") REFERENCES "transactions"("id") ON DELETE CASCADE ON UPDATE CASCADE;

-- AddForeignKey
ALTER TABLE "transaction_audit_logs" ADD CONSTRAINT "transaction_audit_logs_user_id_fkey" FOREIGN KEY ("user_id") REFERENCES "users"("id") ON DELETE CASCADE ON UPDATE CASCADE;

-- AddForeignKey
ALTER TABLE "ingestion_events" ADD CONSTRAINT "ingestion_events_user_id_fkey" FOREIGN KEY ("user_id") REFERENCES "users"("id") ON DELETE CASCADE ON UPDATE CASCADE;

-- AddForeignKey
ALTER TABLE "ingestion_events" ADD CONSTRAINT "ingestion_events_transaction_id_fkey" FOREIGN KEY ("transaction_id") REFERENCES "transactions"("id") ON DELETE SET NULL ON UPDATE CASCADE;

-- AddForeignKey
ALTER TABLE "receipt_attachments" ADD CONSTRAINT "receipt_attachments_user_id_fkey" FOREIGN KEY ("user_id") REFERENCES "users"("id") ON DELETE CASCADE ON UPDATE CASCADE;

-- AddForeignKey
ALTER TABLE "receipt_attachments" ADD CONSTRAINT "receipt_attachments_transaction_id_fkey" FOREIGN KEY ("transaction_id") REFERENCES "transactions"("id") ON DELETE SET NULL ON UPDATE CASCADE;

-- AddForeignKey
ALTER TABLE "historical_import_batches" ADD CONSTRAINT "historical_import_batches_user_id_fkey" FOREIGN KEY ("user_id") REFERENCES "users"("id") ON DELETE CASCADE ON UPDATE CASCADE;

-- AddForeignKey
ALTER TABLE "historical_import_batches" ADD CONSTRAINT "historical_import_batches_account_id_fkey" FOREIGN KEY ("account_id") REFERENCES "accounts"("id") ON DELETE SET NULL ON UPDATE CASCADE;

-- AddForeignKey
ALTER TABLE "historical_transactions" ADD CONSTRAINT "historical_transactions_user_id_fkey" FOREIGN KEY ("user_id") REFERENCES "users"("id") ON DELETE CASCADE ON UPDATE CASCADE;

-- AddForeignKey
ALTER TABLE "historical_transactions" ADD CONSTRAINT "historical_transactions_import_batch_id_fkey" FOREIGN KEY ("import_batch_id") REFERENCES "historical_import_batches"("id") ON DELETE CASCADE ON UPDATE CASCADE;

-- AddForeignKey
ALTER TABLE "historical_transactions" ADD CONSTRAINT "historical_transactions_account_id_fkey" FOREIGN KEY ("account_id") REFERENCES "accounts"("id") ON DELETE SET NULL ON UPDATE CASCADE;

-- AddForeignKey
ALTER TABLE "historical_transactions" ADD CONSTRAINT "historical_transactions_category_id_fkey" FOREIGN KEY ("category_id") REFERENCES "categories"("id") ON DELETE SET NULL ON UPDATE CASCADE;

-- AddForeignKey
ALTER TABLE "budgets" ADD CONSTRAINT "budgets_user_id_fkey" FOREIGN KEY ("user_id") REFERENCES "users"("id") ON DELETE CASCADE ON UPDATE CASCADE;

-- AddForeignKey
ALTER TABLE "budgets" ADD CONSTRAINT "budgets_category_id_fkey" FOREIGN KEY ("category_id") REFERENCES "categories"("id") ON DELETE RESTRICT ON UPDATE CASCADE;

-- AddForeignKey
ALTER TABLE "savings_goals" ADD CONSTRAINT "savings_goals_user_id_fkey" FOREIGN KEY ("user_id") REFERENCES "users"("id") ON DELETE CASCADE ON UPDATE CASCADE;

-- AddForeignKey
ALTER TABLE "savings_contributions" ADD CONSTRAINT "savings_contributions_savings_goal_id_fkey" FOREIGN KEY ("savings_goal_id") REFERENCES "savings_goals"("id") ON DELETE CASCADE ON UPDATE CASCADE;

-- AddForeignKey
ALTER TABLE "savings_contributions" ADD CONSTRAINT "savings_contributions_user_id_fkey" FOREIGN KEY ("user_id") REFERENCES "users"("id") ON DELETE CASCADE ON UPDATE CASCADE;

-- AddForeignKey
ALTER TABLE "savings_contributions" ADD CONSTRAINT "savings_contributions_source_account_id_fkey" FOREIGN KEY ("source_account_id") REFERENCES "accounts"("id") ON DELETE SET NULL ON UPDATE CASCADE;

-- AddForeignKey
ALTER TABLE "payment_routines" ADD CONSTRAINT "payment_routines_user_id_fkey" FOREIGN KEY ("user_id") REFERENCES "users"("id") ON DELETE CASCADE ON UPDATE CASCADE;

-- AddForeignKey
ALTER TABLE "payment_routines" ADD CONSTRAINT "payment_routines_category_id_fkey" FOREIGN KEY ("category_id") REFERENCES "categories"("id") ON DELETE SET NULL ON UPDATE CASCADE;

-- AddForeignKey
ALTER TABLE "payment_routines" ADD CONSTRAINT "payment_routines_source_transaction_id_fkey" FOREIGN KEY ("source_transaction_id") REFERENCES "transactions"("id") ON DELETE SET NULL ON UPDATE CASCADE;

-- AddForeignKey
ALTER TABLE "market_quotes" ADD CONSTRAINT "market_quotes_instrument_id_fkey" FOREIGN KEY ("instrument_id") REFERENCES "investment_instruments"("id") ON DELETE CASCADE ON UPDATE CASCADE;

-- AddForeignKey
ALTER TABLE "market_price_history" ADD CONSTRAINT "market_price_history_instrument_id_fkey" FOREIGN KEY ("instrument_id") REFERENCES "investment_instruments"("id") ON DELETE CASCADE ON UPDATE CASCADE;

-- AddForeignKey
ALTER TABLE "investment_transactions" ADD CONSTRAINT "investment_transactions_user_id_fkey" FOREIGN KEY ("user_id") REFERENCES "users"("id") ON DELETE CASCADE ON UPDATE CASCADE;

-- AddForeignKey
ALTER TABLE "investment_transactions" ADD CONSTRAINT "investment_transactions_instrument_id_fkey" FOREIGN KEY ("instrument_id") REFERENCES "investment_instruments"("id") ON DELETE RESTRICT ON UPDATE CASCADE;

-- AddForeignKey
ALTER TABLE "chat_messages" ADD CONSTRAINT "chat_messages_user_id_fkey" FOREIGN KEY ("user_id") REFERENCES "users"("id") ON DELETE CASCADE ON UPDATE CASCADE;

-- AddForeignKey
ALTER TABLE "chat_messages" ADD CONSTRAINT "chat_messages_linked_transaction_id_fkey" FOREIGN KEY ("linked_transaction_id") REFERENCES "transactions"("id") ON DELETE SET NULL ON UPDATE CASCADE;

-- AddForeignKey
ALTER TABLE "categorization_feedback" ADD CONSTRAINT "categorization_feedback_user_id_fkey" FOREIGN KEY ("user_id") REFERENCES "users"("id") ON DELETE CASCADE ON UPDATE CASCADE;

-- AddForeignKey
ALTER TABLE "categorization_feedback" ADD CONSTRAINT "categorization_feedback_transaction_id_fkey" FOREIGN KEY ("transaction_id") REFERENCES "transactions"("id") ON DELETE CASCADE ON UPDATE CASCADE;

-- AddForeignKey
ALTER TABLE "categorization_feedback" ADD CONSTRAINT "categorization_feedback_suggested_category_id_fkey" FOREIGN KEY ("suggested_category_id") REFERENCES "categories"("id") ON DELETE SET NULL ON UPDATE CASCADE;

-- AddForeignKey
ALTER TABLE "categorization_feedback" ADD CONSTRAINT "categorization_feedback_confirmed_category_id_fkey" FOREIGN KEY ("confirmed_category_id") REFERENCES "categories"("id") ON DELETE RESTRICT ON UPDATE CASCADE;

-- AddForeignKey
ALTER TABLE "category_rules" ADD CONSTRAINT "category_rules_user_id_fkey" FOREIGN KEY ("user_id") REFERENCES "users"("id") ON DELETE CASCADE ON UPDATE CASCADE;

-- AddForeignKey
ALTER TABLE "category_rules" ADD CONSTRAINT "category_rules_category_id_fkey" FOREIGN KEY ("category_id") REFERENCES "categories"("id") ON DELETE RESTRICT ON UPDATE CASCADE;

-- AddForeignKey
ALTER TABLE "integration_sources" ADD CONSTRAINT "integration_sources_user_id_fkey" FOREIGN KEY ("user_id") REFERENCES "users"("id") ON DELETE CASCADE ON UPDATE CASCADE;

-- AddForeignKey
ALTER TABLE "oauth_states" ADD CONSTRAINT "oauth_states_user_id_fkey" FOREIGN KEY ("user_id") REFERENCES "users"("id") ON DELETE CASCADE ON UPDATE CASCADE;

-- AddForeignKey
ALTER TABLE "ai_insights" ADD CONSTRAINT "ai_insights_user_id_fkey" FOREIGN KEY ("user_id") REFERENCES "users"("id") ON DELETE CASCADE ON UPDATE CASCADE;

-- AddForeignKey
ALTER TABLE "reminder_deliveries" ADD CONSTRAINT "reminder_deliveries_user_id_fkey" FOREIGN KEY ("user_id") REFERENCES "users"("id") ON DELETE CASCADE ON UPDATE CASCADE;

-- AddForeignKey
ALTER TABLE "notifications" ADD CONSTRAINT "notifications_user_id_fkey" FOREIGN KEY ("user_id") REFERENCES "users"("id") ON DELETE CASCADE ON UPDATE CASCADE;

-- AddForeignKey
ALTER TABLE "export_jobs" ADD CONSTRAINT "export_jobs_user_id_fkey" FOREIGN KEY ("user_id") REFERENCES "users"("id") ON DELETE CASCADE ON UPDATE CASCADE;

-- AddForeignKey
ALTER TABLE "idempotency_keys" ADD CONSTRAINT "idempotency_keys_user_id_fkey" FOREIGN KEY ("user_id") REFERENCES "users"("id") ON DELETE CASCADE ON UPDATE CASCADE;

-- Domain constraints from TDD Section 5.2 (not directly expressible in Prisma schema)
CREATE UNIQUE INDEX "categories_active_identity_key"
  ON "categories" (COALESCE("user_id", '00000000-0000-0000-0000-000000000000'), lower("name"), "type")
  WHERE "status" = 'ACTIVE';

ALTER TABLE "user_preferences"
  ADD CONSTRAINT "user_preferences_budget_month_start_day_check"
  CHECK ("budget_month_start_day" BETWEEN 1 AND 28);

ALTER TABLE "transactions"
  ADD CONSTRAINT "transactions_amount_positive_check" CHECK ("amount_minor" > 0),
  ADD CONSTRAINT "transactions_transfer_group_check"
  CHECK (
    ("type" IN ('TRANSFER_OUT', 'TRANSFER_IN') AND "transfer_group_id" IS NOT NULL AND "category_id" IS NULL)
    OR
    ("type" IN ('INCOME', 'EXPENSE') AND "transfer_group_id" IS NULL)
  );

ALTER TABLE "historical_transactions"
  ADD CONSTRAINT "historical_transactions_amount_positive_check" CHECK ("amount_minor" > 0);

ALTER TABLE "budgets"
  ADD CONSTRAINT "budgets_amount_positive_check" CHECK ("amount_minor" > 0);

ALTER TABLE "savings_goals"
  ADD CONSTRAINT "savings_goals_target_positive_check" CHECK ("target_amount_minor" > 0);

ALTER TABLE "savings_contributions"
  ADD CONSTRAINT "savings_contributions_amount_positive_check" CHECK ("amount_minor" > 0);

ALTER TABLE "payment_routines"
  ADD CONSTRAINT "payment_routines_amount_positive_check" CHECK ("amount_minor" > 0);

ALTER TABLE "market_quotes"
  ADD CONSTRAINT "market_quotes_price_non_negative_check" CHECK ("price" >= 0);

ALTER TABLE "market_price_history"
  ADD CONSTRAINT "market_price_history_price_non_negative_check" CHECK ("price" >= 0);

ALTER TABLE "investment_transactions"
  ADD CONSTRAINT "investment_transactions_values_positive_check"
  CHECK ("amount_minor" > 0 AND "quantity" > 0 AND "unit_price" > 0);
