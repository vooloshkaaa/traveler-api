package ua.sumdu.traveler.shard;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ShardMappingTest {

    private static String mappingJson(int skip, boolean duplicate, String urlPrefix) {
        StringBuilder sb = new StringBuilder("{\"version\":1,\"shards\":[");
        boolean first = true;
        for (int i = 0; i < 16; i++) {
            if (i == skip) continue;
            String id = Integer.toHexString(duplicate && i == 5 ? 4 : i);
            if (!first) sb.append(',');
            first = false;
            sb.append("{\"id\":\"").append(id).append("\",\"database\":\"db_").append(id)
              .append("\",\"url\":\"").append(urlPrefix).append("host:5432/db_").append(id).append("\"}");
        }
        return sb.append("]}").toString();
    }

    private static ShardMapping parse(String json) throws Exception {
        return ShardMapping.parse(new ObjectMapper().readTree(json));
    }

    @Test
    void shardIsTheLastHexCharacterOfTheId() {
        assertEquals(0, ShardMapping.indexOf(UUID.fromString("123e4567-e89b-12d3-a456-426614174000")));
        assertEquals(15, ShardMapping.indexOf(UUID.fromString("123e4567-e89b-12d3-a456-42661417400f")));
        assertEquals(10, ShardMapping.indexOf(UUID.fromString("123e4567-e89b-12d3-a456-42661417400a")));
    }

    @Test
    void validMappingResolvesDatabaseByLastCharacter() throws Exception {
        ShardMapping mapping = parse(mappingJson(-1, false, "jdbc:postgresql://"));
        UUID id = UUID.fromString("123e4567-e89b-12d3-a456-42661417400c");
        assertEquals("db_c", mapping.forId(id).database());
        assertEquals(16, mapping.all().size());
    }

    @Test
    void missingShardIsRejected() {
        assertThrows(IllegalStateException.class, () -> parse(mappingJson(7, false, "jdbc:postgresql://")));
    }

    @Test
    void duplicateShardIsRejected() {
        assertThrows(IllegalStateException.class, () -> parse(mappingJson(-1, true, "jdbc:postgresql://")));
    }

    @Test
    void nonPostgresUrlIsRejected() {
        assertThrows(IllegalStateException.class, () -> parse(mappingJson(-1, false, "jdbc:mysql://")));
    }

    @Test
    void locationIdKeepsTheShardOfItsPlan() {
        for (int i = 0; i < 2000; i++) {
            UUID plan = ShardIds.newPlanId();
            UUID location = ShardIds.newLocationId(plan);
            assertEquals(ShardMapping.indexOf(plan), ShardMapping.indexOf(location));
            assertNotEquals(plan, location);
            assertEquals(4, location.version());           // залишається коректним UUID v4
        }
    }

    @Test
    void plansAreSpreadEvenlyOverSixteenShards() {
        int total = 160_000;
        int[] counts = new int[16];
        for (int i = 0; i < total; i++) counts[ShardMapping.indexOf(ShardIds.newPlanId())]++;
        int expected = total / 16;
        for (int c : counts) {
            assertTrue(Math.abs(c - expected) < expected * 0.05, "нерівномірний розподіл: " + c + " проти " + expected);
        }
    }
}
