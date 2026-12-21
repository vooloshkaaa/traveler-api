-- На master: хто підключений і наскільки відстає (для логічної та фізичної реплікації)
SELECT application_name, state, sync_state, write_lag, flush_lag, replay_lag FROM pg_stat_replication;
SELECT slot_name, slot_type, active, restart_lsn FROM pg_replication_slots;
