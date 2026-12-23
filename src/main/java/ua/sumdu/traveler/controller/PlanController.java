package ua.sumdu.traveler.controller;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import ua.sumdu.traveler.dto.LocationRequest;
import ua.sumdu.traveler.dto.LocationResponse;
import ua.sumdu.traveler.dto.PlanRequest;
import ua.sumdu.traveler.dto.PlanResponse;
import ua.sumdu.traveler.entity.Location;
import ua.sumdu.traveler.entity.TravelPlan;
import ua.sumdu.traveler.service.LocationService;
import ua.sumdu.traveler.service.TravelPlanService;
import ua.sumdu.traveler.shard.ShardIds;
import ua.sumdu.traveler.shard.ShardRouter;

import java.net.URI;
import java.util.List;
import java.util.UUID;

/**
 * Кожен виклик сервісу обгорнуто в router.on(id, ...): шард обирається за id ДО початку транзакції.
 */
@RestController
@RequestMapping("/api/travel-plans")
@RequiredArgsConstructor
class PlanController {

    private final TravelPlanService plans;
    private final LocationService locations;
    private final ShardRouter router;

    @GetMapping
    List<PlanResponse> list() {
        return plans.listAll();                        // scatter-gather по всіх 16 шардах
    }

    @PostMapping
    ResponseEntity<PlanResponse> create(@Valid @RequestBody PlanRequest r) {
        UUID id = ShardIds.newPlanId();                // id створюємо ми, а не БД: шард має бути відомий заздалегідь
        TravelPlan saved = router.on(id, () -> plans.create(id, r));
        return ResponseEntity.created(URI.create("/api/travel-plans/" + id)).body(PlanResponse.from(saved));
    }

    @GetMapping("/{id}")
    PlanResponse get(@PathVariable UUID id) {
        return router.on(id, () -> PlanResponse.withLocations(plans.get(id)));
    }

    @PutMapping("/{id}")
    PlanResponse update(@PathVariable UUID id, @Valid @RequestBody PlanRequest r) {
        return router.on(id, () -> PlanResponse.from(plans.update(id, r)));
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void delete(@PathVariable UUID id) {
        router.on(id, () -> plans.delete(id));
    }

    @PostMapping("/{id}/locations")
    ResponseEntity<LocationResponse> addLocation(@PathVariable UUID id, @Valid @RequestBody LocationRequest r) {
        UUID locationId = ShardIds.newLocationId(id);  // локація успадковує шард плану
        Location saved = router.on(id, () -> locations.add(id, locationId, r));
        return ResponseEntity.status(201).body(LocationResponse.from(saved));
    }
}
