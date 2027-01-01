-- Revision 2: human-readable transaction codes and transfer admin fees.
ALTER TABLE "transactions" ADD COLUMN "code" TEXT;
ALTER TABLE "transactions" ADD COLUMN "admin_fee_minor" BIGINT NOT NULL DEFAULT 0;

CREATE TABLE "transaction_code_sequences" (
    "user_id" UUID NOT NULL,
    "prefix" VARCHAR(8) NOT NULL,
    "day" VARCHAR(8) NOT NULL,
    "value" INTEGER NOT NULL DEFAULT 0,
    CONSTRAINT "transaction_code_sequences_pkey" PRIMARY KEY ("user_id","prefix","day"),
    CONSTRAINT "transaction_code_sequences_user_id_fkey" FOREIGN KEY ("user_id") REFERENCES "users"("id") ON DELETE CASCADE ON UPDATE CASCADE
);

CREATE INDEX "transactions_user_id_code_idx" ON "transactions"("user_id","code");
CREATE UNIQUE INDEX "transactions_user_id_code_type_key" ON "transactions"("user_id","code","type");

-- Backfill existing transactions with deterministic per-user, per-prefix, per-day codes.
WITH base AS (
    SELECT
        t."id",
        t."user_id",
        t."type",
        t."occurred_at",
        t."transfer_group_id",
        CASE
            WHEN t."type" IN ('TRANSFER_OUT', 'TRANSFER_IN') THEN 'TRF'
            WHEN t."type" = 'INCOME' THEN 'IN'
            WHEN (t."extraction_metadata"->>'directionHint') = 'TRANSFER' THEN 'TRF'
            ELSE 'EXP'
        END AS prefix,
        to_char((t."occurred_at" AT TIME ZONE 'UTC') AT TIME ZONE 'Asia/Jakarta', 'YYYYMMDD') AS day
    FROM "transactions" t
),
units AS (
    SELECT
        b."user_id",
        b.prefix,
        b.day,
        COALESCE(b."transfer_group_id"::text, b."id"::text) AS unit,
        MIN(b."occurred_at") AS first_at,
        MIN(b."id"::text) AS min_id
    FROM base b
    GROUP BY b."user_id", b.prefix, b.day, COALESCE(b."transfer_group_id"::text, b."id"::text)
),
ranked AS (
    SELECT
        u."user_id",
        u.prefix,
        u.day,
        u.unit,
        row_number() OVER (PARTITION BY u."user_id", u.prefix, u.day ORDER BY u.first_at, u.min_id) AS seq
    FROM units u
),
final AS (
    SELECT
        b."id",
        r.prefix || '-' || r.day || lpad(r.seq::text, 4, '0') AS code
    FROM base b
    JOIN units u
      ON u."user_id" = b."user_id"
     AND u.prefix = b.prefix
     AND u.day = b.day
     AND u.unit = COALESCE(b."transfer_group_id"::text, b."id"::text)
    JOIN ranked r
      ON r."user_id" = u."user_id"
     AND r.prefix = u.prefix
     AND r.day = u.day
     AND r.unit = u.unit
)
UPDATE "transactions" t
SET "code" = final.code
FROM final
WHERE t."id" = final."id";

WITH base AS (
    SELECT
        t."user_id",
        CASE
            WHEN t."type" IN ('TRANSFER_OUT', 'TRANSFER_IN') THEN 'TRF'
            WHEN t."type" = 'INCOME' THEN 'IN'
            WHEN (t."extraction_metadata"->>'directionHint') = 'TRANSFER' THEN 'TRF'
            ELSE 'EXP'
        END AS prefix,
        to_char((t."occurred_at" AT TIME ZONE 'UTC') AT TIME ZONE 'Asia/Jakarta', 'YYYYMMDD') AS day,
        t."id",
        t."occurred_at",
        t."transfer_group_id"
    FROM "transactions" t
),
units AS (
    SELECT
        b."user_id",
        b.prefix,
        b.day,
        COALESCE(b."transfer_group_id"::text, b."id"::text) AS unit,
        MIN(b."occurred_at") AS first_at,
        MIN(b."id"::text) AS min_id
    FROM base b
    GROUP BY b."user_id", b.prefix, b.day, COALESCE(b."transfer_group_id"::text, b."id"::text)
),
ranked AS (
    SELECT
        u."user_id",
        u.prefix,
        u.day,
        row_number() OVER (PARTITION BY u."user_id", u.prefix, u.day ORDER BY u.first_at, u.min_id) AS seq
    FROM units u
)
INSERT INTO "transaction_code_sequences" ("user_id", "prefix", "day", "value")
SELECT r."user_id", r.prefix, r.day, MAX(r.seq)
FROM ranked r
GROUP BY r."user_id", r.prefix, r.day
ON CONFLICT ("user_id", "prefix", "day") DO NOTHING;
