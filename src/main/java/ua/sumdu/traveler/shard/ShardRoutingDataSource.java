package ua.sumdu.traveler.shard;

import org.springframework.jdbc.datasource.lookup.AbstractRoutingDataSource;

import java.util.ArrayList;
import java.util.List;

/**
 * DataSource, що на кожне getConnection() обирає один із 16 пулів за ShardContext.
 */
public class ShardRoutingDataSource extends AbstractRoutingDataSource {

    /**
     * Під час запуску Hibernate перевіряє схему (ddl-auto: validate) ще до того, як хтось обрав шард:
     * тоді використовуємо шард 0. Після завершення запуску відсутність шарда стає помилкою,
     * щоб випадково не записати дані «не в ту» базу.
     */
    private volatile boolean strict = false;

    /** Пули, створені для шардів: закриваємо їх при зупинці застосунку (Spring викличе close() автоматично). */
    private final List<AutoCloseable> pools = new ArrayList<>();

    public void register(AutoCloseable pool) {
        pools.add(pool);
    }

    public void close() {
        for (AutoCloseable pool : pools) {
            try {
                pool.close();
            } catch (Exception ignored) {
                // під час зупинки помилка закриття одного пулу не повинна заважати іншим
            }
        }
    }

    public void enableStrictMode() {
        this.strict = true;
    }

    @Override
    protected Object determineCurrentLookupKey() {
        Integer shard = ShardContext.get();
        if (shard == null) {
            if (strict) {
                throw new IllegalStateException(
                        "Шард не обрано: звертайтеся до БД лише всередині ShardRouter.on(...) / onShard(...)");
            }
            return 0;
        }
        return shard;
    }
}
