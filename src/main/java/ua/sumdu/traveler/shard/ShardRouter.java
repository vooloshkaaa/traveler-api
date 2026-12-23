package ua.sumdu.traveler.shard;

import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Function;
import java.util.function.Supplier;

import jakarta.annotation.PreDestroy;

/**
 * Єдине місце, де обирається шард. Виклик on(...) має бути ЗОВНІ методу з @Transactional:
 * з'єднання з БД бере транзакція у момент свого початку, тому шард потрібно знати вже тоді.
 */
@Component
public class ShardRouter {

    private final ExecutorService scatterPool = Executors.newFixedThreadPool(ShardMapping.SHARD_COUNT, r -> {
        Thread t = new Thread(r, "shard-scatter");
        t.setDaemon(true);
        return t;
    });

    /** Виконати роботу на шарді, що відповідає ідентифікатору (плану або локації). */
    public <T> T on(UUID id, Supplier<T> work) {
        return onShard(ShardMapping.indexOf(id), work);
    }

    public void on(UUID id, Runnable work) {
        on(id, () -> {
            work.run();
            return null;
        });
    }

    public <T> T onShard(int shard, Supplier<T> work) {
        Integer previous = ShardContext.get();
        ShardContext.set(shard);
        try {
            return work.get();
        } finally {
            ShardContext.set(previous);
        }
    }

    /** Scatter-gather: виконати роботу паралельно на всіх 16 шардах і зібрати результати. */
    public <T> List<T> onAllShards(Function<Integer, T> work) {
        List<CompletableFuture<T>> futures = new ArrayList<>();
        for (int shard = 0; shard < ShardMapping.SHARD_COUNT; shard++) {
            int s = shard;
            futures.add(CompletableFuture.supplyAsync(() -> onShard(s, () -> work.apply(s)), scatterPool));
        }
        List<T> results = new ArrayList<>();
        try {
            for (CompletableFuture<T> future : futures) {
                results.add(future.join());
            }
        } catch (CompletionException e) {
            throw e.getCause() instanceof RuntimeException re ? re : e;
        }
        return results;
    }

    @PreDestroy
    void shutdown() {
        scatterPool.shutdown();
    }
}
