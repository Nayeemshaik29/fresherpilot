#!/bin/bash
# Runs once, on first start of an empty data volume. One Postgres, two isolated databases:
# each app user owns only its own database and cannot read the other.
set -euo pipefail

psql -v ON_ERROR_STOP=1 --username postgres <<SQL
CREATE ROLE fp_prod LOGIN PASSWORD '${FP_PROD_PASSWORD}';
CREATE ROLE fp_staging LOGIN PASSWORD '${FP_STAGING_PASSWORD}';
CREATE DATABASE fresherpilot_prod OWNER fp_prod;
CREATE DATABASE fresherpilot_staging OWNER fp_staging;
REVOKE ALL ON DATABASE fresherpilot_prod FROM PUBLIC;
REVOKE ALL ON DATABASE fresherpilot_staging FROM PUBLIC;
SQL

# pgvector must be created by a superuser; Flyway's CREATE EXTENSION IF NOT EXISTS then no-ops.
for db in fresherpilot_prod fresherpilot_staging; do
  psql -v ON_ERROR_STOP=1 --username postgres --dbname "$db" -c "CREATE EXTENSION IF NOT EXISTS vector;"
done
