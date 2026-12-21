-- Користувач для реплікації. Значення беруться з psql-змінних (див. 500_orchestrate.sh)
CREATE ROLE :"repuser" WITH LOGIN REPLICATION PASSWORD :'reppass';
GRANT CONNECT ON DATABASE :"dbname" TO :"repuser";
GRANT USAGE ON SCHEMA public TO :"repuser";
-- Для початкового копіювання даних (copy_data = true) потрібне право SELECT
GRANT SELECT ON ALL TABLES IN SCHEMA public TO :"repuser";
ALTER DEFAULT PRIVILEGES IN SCHEMA public GRANT SELECT ON TABLES TO :"repuser";
