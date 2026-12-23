package ua.sumdu.traveler.shard;

/** Номер шарда, обраний для поточного потоку (читається маршрутизатором з'єднань). */
public final class ShardContext {

    private static final ThreadLocal<Integer> CURRENT = new ThreadLocal<>();

    private ShardContext() {
    }

    public static Integer get() {
        return CURRENT.get();
    }

    public static void set(Integer shard) {
        if (shard == null) {
            CURRENT.remove();
        } else {
            CURRENT.set(shard);
        }
    }

    public static void clear() {
        CURRENT.remove();
    }
}
