package ua.sumdu.traveler.shard;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.UUID;

/**
 * Відображення «останній символ UUID -> база даних». Читається з файлу mapping.json.
 * Не залежить від Spring, тому її використовує і застосунок, і консольний інструмент.
 */
public final class ShardMapping {

    public static final int SHARD_COUNT = 16;

    /** Одна з 16 баз: індекс 0..15 відповідає символу 0..f. */
    public record Shard(int index, String database, String url) {
        public String hex() {
            return Integer.toHexString(index);
        }
    }

    private final List<Shard> shards;

    private ShardMapping(Shard[] byIndex) {
        this.shards = List.of(byIndex);
    }

    public static ShardMapping load(Path file) {
        try {
            return parse(new ObjectMapper().readTree(Files.readAllBytes(file)));
        } catch (IOException e) {
            throw new IllegalStateException("Не вдалося прочитати файл відображення " + file + ": " + e.getMessage(), e);
        }
    }

    static ShardMapping parse(JsonNode root) {
        JsonNode array = root.get("shards");
        if (array == null || !array.isArray()) {
            throw new IllegalStateException("mapping: поле 'shards' має бути масивом");
        }
        Shard[] byIndex = new Shard[SHARD_COUNT];
        for (JsonNode node : array) {
            String id = text(node, "id");
            int index = id.length() == 1 ? Character.digit(id.charAt(0), 16) : -1;
            if (index < 0) {
                throw new IllegalStateException("mapping: id шарда має бути одним шістнадцятковим символом, а не '" + id + "'");
            }
            if (byIndex[index] != null) {
                throw new IllegalStateException("mapping: дублікат шарда '" + id + "'");
            }
            String url = text(node, "url");
            if (!url.startsWith("jdbc:postgresql:")) {
                throw new IllegalStateException("mapping: url шарда '" + id + "' має починатися з jdbc:postgresql:");
            }
            byIndex[index] = new Shard(index, text(node, "database"), url);
        }
        for (int i = 0; i < SHARD_COUNT; i++) {
            if (byIndex[i] == null) {
                throw new IllegalStateException("mapping: немає шарда '" + Integer.toHexString(i) + "'; потрібно рівно 16 (0..f)");
            }
        }
        return new ShardMapping(byIndex);
    }

    private static String text(JsonNode node, String field) {
        JsonNode value = node.get(field);
        if (value == null || value.asText().isBlank()) {
            throw new IllegalStateException("mapping: відсутнє поле '" + field + "'");
        }
        return value.asText();
    }

    /** Номер шарда за ідентифікатором: останній шістнадцятковий символ UUID. */
    public static int indexOf(UUID id) {
        String s = id.toString();
        return Character.digit(s.charAt(s.length() - 1), 16);
    }

    public Shard forId(UUID id) {
        return shards.get(indexOf(id));
    }

    public Shard shard(int index) {
        return shards.get(index);
    }

    public List<Shard> all() {
        return shards;
    }
}
