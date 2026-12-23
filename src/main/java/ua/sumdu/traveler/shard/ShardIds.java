package ua.sumdu.traveler.shard;

import java.util.UUID;

/**
 * Ідентифікатори створюються у застосунку (а не в БД): шард має бути відомий ДО вставки.
 */
public final class ShardIds {

    private ShardIds() {
    }

    /** Випадковий UUID v4: останній символ рівномірно розподілений, отже плани рівномірно лягають на 16 баз. */
    public static UUID newPlanId() {
        return UUID.randomUUID();
    }

    /**
     * Ідентифікатор локації успадковує останній символ ідентифікатора плану.
     * Тому за id локації (PUT/DELETE /api/locations/{id}) одразу видно, на якому шарді вона лежить,
     * без додаткового запиту «до якого плану належить локація».
     */
    public static UUID newLocationId(UUID planId) {
        String random = UUID.randomUUID().toString();
        String plan = planId.toString();
        return UUID.fromString(random.substring(0, random.length() - 1) + plan.charAt(plan.length() - 1));
    }
}
