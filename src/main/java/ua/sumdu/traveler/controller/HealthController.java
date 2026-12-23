package ua.sumdu.traveler.controller;

import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import ua.sumdu.traveler.shard.ShardRouter;

import java.lang.management.ManagementFactory;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@RestController
@RequiredArgsConstructor
class HealthController {

    private final JdbcTemplate jdbc;
    private final ShardRouter router;

    /** Перевіряє ВСІ 16 баз; якщо хоч одна недоступна, відповідь 503. */
    @GetMapping("/health")
    ResponseEntity<Map<String, Object>> health() {
        long t0 = System.nanoTime();
        List<Boolean> up = router.onAllShards(shard -> {
            try {
                jdbc.queryForObject("select 1", Integer.class);
                return true;
            } catch (Exception e) {
                return false;
            }
        });
        long ms = (System.nanoTime() - t0) / 1_000_000;

        List<String> down = new ArrayList<>();
        for (int i = 0; i < up.size(); i++) {
            if (!up.get(i)) down.add("db_" + Integer.toHexString(i));
        }
        boolean ok = down.isEmpty();
        String status = ok ? "healthy" : "unhealthy";
        Map<String, Object> database = Map.of(
                "status", status, "responseTime", ms,
                "shardsUp", up.size() - down.size(), "shardsDown", down);
        Map<String, Object> body = Map.of(
                "status", status,
                "timestamp", Instant.now().toString(),
                "uptime", ManagementFactory.getRuntimeMXBean().getUptime(),
                "database", database);
        return ResponseEntity.status(ok ? 200 : 503).body(body);
    }
}
