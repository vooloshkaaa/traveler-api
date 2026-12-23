package ua.sumdu.traveler.shard;

import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import org.springframework.context.event.ContextRefreshedEvent;
import org.springframework.context.event.EventListener;

import javax.sql.DataSource;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;

/**
 * Створює 16 пулів з'єднань (по одному на базу) і єдиний «маршрутизуючий» DataSource,
 * який Hibernate і Spring використовують як звичайну базу даних.
 */
@Configuration
public class ShardDataSourceConfig {

    @Bean
    public ShardMapping shardMapping(@Value("${shard.mapping-file}") String file) {
        return ShardMapping.load(Path.of(file));
    }

    @Bean
    @Primary
    public ShardRoutingDataSource dataSource(ShardMapping mapping,
                                             @Value("${shard.user}") String user,
                                             @Value("${shard.password}") String password,
                                             @Value("${shard.pool-size:5}") int poolSize) {
        Map<Object, Object> targets = new HashMap<>();
        ShardRoutingDataSource routing = new ShardRoutingDataSource();
        for (ShardMapping.Shard shard : mapping.all()) {
            HikariConfig config = new HikariConfig();
            config.setPoolName("shard-" + shard.hex());
            config.setJdbcUrl(shard.url());
            config.setUsername(user);
            config.setPassword(password);
            config.setMaximumPoolSize(poolSize);
            HikariDataSource pool = new HikariDataSource(config);
            routing.register(pool);
            targets.put(shard.index(), pool);
        }
        routing.setTargetDataSources(targets);
        routing.afterPropertiesSet();
        return routing;
    }

    /** Контекст запущено: Hibernate вже перевірив схему, далі шард обов'язково має бути обраний явно. */
    @EventListener(ContextRefreshedEvent.class)
    public void enableStrictRouting(ContextRefreshedEvent event) {
        event.getApplicationContext().getBean(ShardRoutingDataSource.class).enableStrictMode();
    }
}
