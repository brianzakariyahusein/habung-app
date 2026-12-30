-- CreateTable
CREATE TABLE "app_logs" (
    "id" UUID NOT NULL,
    "level" TEXT NOT NULL,
    "category" TEXT NOT NULL,
    "action" TEXT NOT NULL,
    "message" TEXT NOT NULL,
    "user_id" UUID,
    "status_code" INTEGER,
    "duration_ms" INTEGER,
    "meta" JSONB,
    "created_at" TIMESTAMPTZ(6) NOT NULL DEFAULT CURRENT_TIMESTAMP,

    CONSTRAINT "app_logs_pkey" PRIMARY KEY ("id")
);

-- CreateIndex
CREATE INDEX "app_logs_created_at_idx" ON "app_logs"("created_at");
CREATE INDEX "app_logs_level_created_at_idx" ON "app_logs"("level", "created_at");
CREATE INDEX "app_logs_category_created_at_idx" ON "app_logs"("category", "created_at");
