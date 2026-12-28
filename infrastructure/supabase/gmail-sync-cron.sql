-- Habung: run the backend Gmail auto-sync every minute on Supabase Free.
--
-- The Vercel deployment is serverless, so the always-on Docker worker is
-- replaced by Supabase pg_cron + pg_net calling the protected internal endpoint:
--   POST <VERCEL_API_URL>/v1/internal/gmail-sync
--   header: x-cron-secret: <CRON_SECRET>
--
-- BEFORE RUNNING in Supabase Dashboard -> SQL Editor:
--   1. Replace __VERCEL_API_URL__ with your production URL without trailing slash
--      (for example https://habung-api.vercel.app).
--   2. Replace __CRON_SECRET__ with the same strong random value configured as
--      CRON_SECRET in Vercel (and in backend/.env if you want to test locally).
--
-- Running this script again is safe: it replaces the existing schedule.

create extension if not exists pg_cron with schema pg_catalog;
grant usage on schema cron to postgres;
grant all privileges on all tables in schema cron to postgres;

create schema if not exists extensions;
create extension if not exists pg_net with schema extensions;

do $do$
begin
  if exists (select 1 from cron.job where jobname = 'habung-gmail-sync') then
    perform cron.unschedule('habung-gmail-sync');
  end if;
end
$do$;

select cron.schedule(
  'habung-gmail-sync',
  '* * * * *',
  $cmd$
  select net.http_post(
    url := '__VERCEL_API_URL__/v1/internal/gmail-sync',
    headers := jsonb_build_object(
      'Content-Type', 'application/json',
      'x-cron-secret', '__CRON_SECRET__'
    ),
    body := '{}'::jsonb,
    timeout_milliseconds := 120000
  ) as request_id;
  $cmd$
);

-- Verify the job was created:
--   select jobid, jobname, schedule, active from cron.job where jobname = 'habung-gmail-sync';
-- Verify recent HTTP calls (status_code 200 means the endpoint responded):
--   select id, status_code, timed_out, error_msg, created
--   from net._http_response order by id desc limit 5;
