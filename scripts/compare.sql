-- Однаковий запит виконується на master і на slave; результати мають збігатися
SELECT (SELECT count(*) FROM travel_plans) AS plans,
       (SELECT count(*) FROM locations)    AS locations,
       md5(coalesce((SELECT string_agg(id::text || title || version::text, ',' ORDER BY id) FROM travel_plans), '') ||
           coalesce((SELECT string_agg(id::text || visit_order::text || version::text, ',' ORDER BY id) FROM locations), '')) AS data_hash;
