package ua.sumdu.traveler.shard.cli;

import ua.sumdu.traveler.shard.ShardMapping;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;

/**
 * Застосовує SQL-файл(и) (DDL/DML) до всіх 16 баз у транзакціях.
 * COMMIT виконується лише якщо сценарій успішно виконався на ВСІХ 16 базах; інакше ROLLBACK скрізь.
 *
 * Запуск (див. README):
 *   java -cp "target/classes;target/dependency/*" ua.sumdu.traveler.shard.cli.ShardSqlTool \
 *        --mapping mapping/mapping.json --file db/V3__add_column.sql [--track] [--two-phase]
 */
public final class ShardSqlTool {

    private record Options(Path mapping, List<Path> files, String user, String password,
                           boolean track, boolean twoPhase) {
    }

    private record Script(String name, String sql, String checksum) {
    }

    public static void main(String[] args) {
        Options options;
        try {
            options = parse(args);
        } catch (IllegalArgumentException e) {
            System.err.println("Помилка аргументів: " + e.getMessage());
            usage();
            System.exit(2);
            return;
        }
        System.exit(new ShardSqlTool().run(options));
    }

    private static void usage() {
        System.err.println("""
                Використання: ShardSqlTool --mapping <mapping.json> (--file <script.sql> [--file ...] | --dir <каталог>)
                              [--user U] [--password P] [--track] [--two-phase]
                  --track      записувати застосовані скрипти в таблицю shard_migrations і пропускати вже застосовані
                  --two-phase  двофазний коміт (PREPARE TRANSACTION): потрібен max_prepared_transactions > 0 на серверах
                Користувач і пароль за замовчуванням беруться зі змінних SHARD_DB_USER та SHARD_DB_PASSWORD.""");
    }

    private static Options parse(String[] args) {
        Path mapping = null;
        List<Path> files = new ArrayList<>();
        String user = System.getenv("SHARD_DB_USER");
        String password = System.getenv("SHARD_DB_PASSWORD");
        boolean track = false;
        boolean twoPhase = false;
        for (int i = 0; i < args.length; i++) {
            switch (args[i]) {
                case "--mapping" -> mapping = Path.of(value(args, ++i));
                case "--file" -> files.add(Path.of(value(args, ++i)));
                case "--dir" -> files.addAll(sqlFilesIn(Path.of(value(args, ++i))));
                case "--user" -> user = value(args, ++i);
                case "--password" -> password = value(args, ++i);
                case "--track" -> track = true;
                case "--two-phase" -> twoPhase = true;
                default -> throw new IllegalArgumentException("невідомий аргумент " + args[i]);
            }
        }
        if (mapping == null) throw new IllegalArgumentException("потрібен --mapping");
        if (files.isEmpty()) throw new IllegalArgumentException("потрібен хоча б один --file або --dir із *.sql");
        if (user == null || password == null) {
            throw new IllegalArgumentException("задайте користувача й пароль (--user/--password або SHARD_DB_USER/SHARD_DB_PASSWORD)");
        }
        return new Options(mapping, files, user, password, track, twoPhase);
    }

    /** Усі *.sql каталогу: V1__, V2__, ..., V10__ у порядку номерів версій (потім за назвою). */
    private static List<Path> sqlFilesIn(Path dir) {
        try (java.util.stream.Stream<Path> stream = Files.list(dir)) {
            return stream.filter(f -> f.getFileName().toString().endsWith(".sql"))
                    .sorted(java.util.Comparator.comparingInt((Path f) -> versionOf(f.getFileName().toString()))
                            .thenComparing(f -> f.getFileName().toString()))
                    .toList();
        } catch (IOException e) {
            throw new IllegalArgumentException("не вдалося прочитати каталог " + dir + ": " + e.getMessage());
        }
    }

    private static int versionOf(String name) {
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("^[Vv](\\d+)__").matcher(name);
        return m.find() ? Integer.parseInt(m.group(1)) : Integer.MAX_VALUE;
    }

    private static String value(String[] args, int i) {
        if (i >= args.length) throw new IllegalArgumentException("після " + args[i - 1] + " очікується значення");
        return args[i];
    }

    /** Повертає код завершення: 0 успіх, 1 помилка (усе відкочено), 3 частковий коміт (потрібне ручне втручання). */
    int run(Options o) {
        ShardMapping mapping;
        List<Script> scripts = new ArrayList<>();
        try {
            mapping = ShardMapping.load(o.mapping());
            for (Path file : o.files()) {
                String sql = Files.readString(file, StandardCharsets.UTF_8);
                scripts.add(new Script(file.getFileName().toString(), sql, sha256(sql)));
            }
        } catch (IOException | RuntimeException e) {
            System.err.println("Помилка підготовки: " + e.getMessage());
            return 1;
        }

        List<ShardMapping.Shard> shards = mapping.all();
        List<Connection> conns = new ArrayList<>();
        try {
            // 1. З'єднання з усіма 16 базами. Якщо хоч одна недоступна, нічого не змінюємо.
            for (ShardMapping.Shard shard : shards) {
                conns.add(DriverManager.getConnection(shard.url(), o.user(), o.password()));
            }
            System.out.println("З'єднано з усіма " + shards.size() + " базами.");

            // 2. Які скрипти справді треба застосувати
            List<Script> pending = o.track() ? selectPending(conns, shards, scripts) : scripts;
            if (pending.isEmpty()) {
                System.out.println("Усі скрипти вже застосовано на всіх базах, нічого робити.");
                return 0;
            }

            // 3. Одна транзакція на базу з усіма скриптами
            for (Connection c : conns) c.setAutoCommit(false);
            for (int i = 0; i < shards.size(); i++) {
                ShardMapping.Shard shard = shards.get(i);
                long t0 = System.nanoTime();
                try (Statement st = conns.get(i).createStatement()) {
                    for (Script script : pending) {
                        st.execute(script.sql());
                        if (o.track()) record(conns.get(i), script);
                    }
                } catch (SQLException e) {
                    System.err.printf("[%s] ПОМИЛКА: %s%n", shard.database(), e.getMessage());
                    rollbackAll(conns);
                    System.err.println("ROLLBACK на всіх " + shards.size() + " базах. Жодних змін не збережено.");
                    return 1;
                }
                System.out.printf("[%s] скрипт виконано за %d мс (ще не збережено)%n",
                        shard.database(), (System.nanoTime() - t0) / 1_000_000);
            }

            // 4. Усе пройшло: фіксуємо
            return o.twoPhase() ? commitTwoPhase(conns, shards) : commitAll(conns, shards);
        } catch (SQLException e) {
            System.err.println("Помилка підключення/виконання: " + e.getMessage());
            rollbackAll(conns);
            return 1;
        } finally {
            for (Connection c : conns) {
                try {
                    c.close();
                } catch (SQLException ignored) {
                    // нічого: з'єднання закривається наприкінці
                }
            }
        }
    }

    private int commitAll(List<Connection> conns, List<ShardMapping.Shard> shards) {
        List<String> committed = new ArrayList<>();
        for (int i = 0; i < conns.size(); i++) {
            try {
                conns.get(i).commit();
                committed.add(shards.get(i).database());
                System.out.printf("[%s] COMMIT%n", shards.get(i).database());
            } catch (SQLException e) {
                System.err.printf("[%s] COMMIT НЕ ВДАВСЯ: %s%n", shards.get(i).database(), e.getMessage());
                if (committed.isEmpty()) {
                    rollbackAll(conns);
                    System.err.println("Жодна база ще не зафіксована: ROLLBACK скрізь.");
                    return 1;
                }
                System.err.println("УВАГА: бази " + committed + " вже зафіксовано, а ця ні. "
                        + "Дані розійшлися! Повторіть скрипт на решті баз вручну або використовуйте --two-phase.");
                rollbackAll(conns);
                return 3;
            }
        }
        System.out.println("Успіх: зафіксовано на всіх " + conns.size() + " базах.");
        return 0;
    }

    /** PREPARE на всіх, і лише тоді COMMIT PREPARED: ризик розбіжності мінімальний. */
    private int commitTwoPhase(List<Connection> conns, List<ShardMapping.Shard> shards) {
        String batch = "shardtool_" + System.currentTimeMillis();
        List<Integer> prepared = new ArrayList<>();
        for (int i = 0; i < conns.size(); i++) {
            try (Statement st = conns.get(i).createStatement()) {
                st.execute("PREPARE TRANSACTION '" + gid(batch, i) + "'");
                prepared.add(i);
                System.out.printf("[%s] PREPARE%n", shards.get(i).database());
            } catch (SQLException e) {
                System.err.printf("[%s] PREPARE НЕ ВДАВСЯ: %s%n", shards.get(i).database(), e.getMessage());
                for (int p : prepared) {
                    try (Statement st = autocommit(conns.get(p)).createStatement()) {
                        st.execute("ROLLBACK PREPARED '" + gid(batch, p) + "'");
                    } catch (SQLException ex) {
                        System.err.println("Не вдалося скасувати " + gid(batch, p) + ": " + ex.getMessage());
                    }
                }
                for (int j = 0; j < conns.size(); j++) {
                    if (!prepared.contains(j)) rollbackQuietly(conns.get(j));
                }
                System.err.println("ROLLBACK на всіх базах. Жодних змін не збережено.");
                return 1;
            }
        }
        int failed = 0;
        for (int i = 0; i < conns.size(); i++) {
            try (Statement st = autocommit(conns.get(i)).createStatement()) {
                st.execute("COMMIT PREPARED '" + gid(batch, i) + "'");
                System.out.printf("[%s] COMMIT PREPARED%n", shards.get(i).database());
            } catch (SQLException e) {
                failed++;
                System.err.printf("[%s] COMMIT PREPARED НЕ ВДАВСЯ: %s%n   Завершіть вручну: COMMIT PREPARED '%s';%n",
                        shards.get(i).database(), e.getMessage(), gid(batch, i));
            }
        }
        if (failed > 0) return 3;
        System.out.println("Успіх: двофазний коміт на всіх " + conns.size() + " базах.");
        return 0;
    }

    private static String gid(String batch, int shard) {
        return batch + "_" + Integer.toHexString(shard);
    }

    private static Connection autocommit(Connection c) throws SQLException {
        c.setAutoCommit(true);
        return c;
    }

    // ----- облік застосованих скриптів (--track) -----

    private List<Script> selectPending(List<Connection> conns, List<ShardMapping.Shard> shards,
                                       List<Script> scripts) throws SQLException {
        for (Connection c : conns) {
            try (Statement st = c.createStatement()) {
                st.execute("CREATE TABLE IF NOT EXISTS shard_migrations ("
                        + "script text PRIMARY KEY, checksum text NOT NULL, applied_at timestamptz NOT NULL DEFAULT now())");
            }
        }
        List<Script> pending = new ArrayList<>();
        for (Script script : scripts) {
            int applied = 0;
            for (int i = 0; i < conns.size(); i++) {
                try (PreparedStatement ps = conns.get(i).prepareStatement(
                        "SELECT checksum FROM shard_migrations WHERE script = ?")) {
                    ps.setString(1, script.name());
                    try (ResultSet rs = ps.executeQuery()) {
                        if (rs.next()) {
                            if (!rs.getString(1).equals(script.checksum())) {
                                throw new SQLException("Скрипт " + script.name() + " змінено після застосування на "
                                        + shards.get(i).database() + ". Створіть новий скрипт замість правки старого.");
                            }
                            applied++;
                        }
                    }
                }
            }
            if (applied == conns.size()) {
                System.out.println("Пропущено (вже застосовано скрізь): " + script.name());
            } else if (applied == 0) {
                pending.add(script);
            } else {
                throw new SQLException("Скрипт " + script.name() + " застосовано лише на " + applied + " з "
                        + conns.size() + " баз. Спершу узгодьте бази вручну.");
            }
        }
        return pending;
    }

    private static void record(Connection c, Script script) throws SQLException {
        try (PreparedStatement ps = c.prepareStatement("INSERT INTO shard_migrations(script, checksum) VALUES (?, ?)")) {
            ps.setString(1, script.name());
            ps.setString(2, script.checksum());
            ps.executeUpdate();
        }
    }

    private static void rollbackAll(List<Connection> conns) {
        for (Connection c : conns) rollbackQuietly(c);
    }

    private static void rollbackQuietly(Connection c) {
        try {
            if (!c.getAutoCommit()) c.rollback();
        } catch (SQLException ignored) {
            // з'єднання вже закрите або у транзакції немає змін
        }
    }

    private static String sha256(String text) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.UTF_8)));
        } catch (java.security.NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
