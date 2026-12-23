# Зміни в існуючих файлах застосунку (лаба 6)

## 1. Сутності: id задає застосунок (TravelPlan.java і Location.java)

```java
import jakarta.persistence.PostLoad;
import jakarta.persistence.PostPersist;
import jakarta.persistence.Transient;
import org.springframework.data.domain.Persistable;

public class TravelPlan implements Persistable<UUID> {      // те саме для Location

    @Id                                   // ВИДАЛІТЬ @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    // Без цього Spring Data вважає сутність із заданим id вже існуючою і замість INSERT
    // робить зайвий SELECT + merge
    @Transient
    private boolean newEntity = true;

    @Override
    public boolean isNew() {
        return newEntity;
    }

    @PostPersist
    @PostLoad
    void markNotNew() {
        this.newEntity = false;
    }
    // ...решта полів без змін
}
```

## 2. TravelPlanService

```java
private final ShardRouter router;        // нове поле (Lombok @RequiredArgsConstructor додасть у конструктор)

@Transactional
public TravelPlan create(UUID id, PlanRequest r) {       // було create(PlanRequest r)
    validateDates(r);
    TravelPlan p = new TravelPlan();
    p.setId(id);                                          // нове: ідентифікатор задає застосунок
    apply(p, r);
    return plans.saveAndFlush(p);
}

// НЕ @Transactional: транзакції відкриваються окремо на кожному шарді
public List<PlanResponse> listAll() {
    return router.onAllShards(shard -> plans.findAllWithCount().stream()
                    .map(row -> PlanResponse.summary((TravelPlan) row[0], (Long) row[1]))
                    .toList())
            .stream()
            .flatMap(List::stream)
            .sorted(Comparator.comparing(PlanResponse::updatedAt, Comparator.nullsLast(Comparator.reverseOrder())))
            .toList();
}
```
Імпорти: `ua.sumdu.traveler.shard.ShardRouter`, `ua.sumdu.traveler.dto.PlanResponse`, `java.util.Comparator`, `java.util.List`.
Решта методів (get, update, delete) не змінюються.

## 3. LocationService.add

```java
@Transactional
public Location add(UUID planId, UUID locationId, LocationRequest r) {   // додано locationId
    validate(r, true);
    plans.lockById(planId).orElseThrow(() -> new NotFoundException("Travel plan not found"));
    Location l = new Location();
    l.setId(locationId);                                                  // нове
    l.setTravelPlan(plans.getReferenceById(planId));
    applyFields(l, r);
    l.setVisitOrder(locations.maxOrder(planId) + 1);
    return locations.saveAndFlush(l);
}
```
update і delete не змінюються.

## 4. Контролери
Замініть PlanController, LocationController та HealthController файлами з app-changes/controller/.
Якщо у вас вони в інших файлах/пакетах, перенесіть логіку: кожен виклик сервісу обгорнуто в router.on(id, ...).

## 5. application.yml
Див. app-changes/application-shard.yml.snippet: видаліть spring.datasource.*, додайте блок shard.*.

## 6. .gitignore
Додайте рядок:  .env
