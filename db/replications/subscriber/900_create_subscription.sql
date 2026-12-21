-- Виконується на subscriber ПІСЛЯ застосування схеми (логічна реплікація не переносить DDL)
CREATE SUBSCRIPTION :"subname"
  CONNECTION :'conninfo'
  PUBLICATION :"pubname"
  WITH (create_slot = true, slot_name = :'slotname', copy_data = true, enabled = true);
