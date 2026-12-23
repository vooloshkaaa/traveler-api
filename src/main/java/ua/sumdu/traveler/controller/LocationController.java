package ua.sumdu.traveler.controller;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import ua.sumdu.traveler.dto.LocationRequest;
import ua.sumdu.traveler.dto.LocationResponse;
import ua.sumdu.traveler.service.LocationService;
import ua.sumdu.traveler.shard.ShardRouter;

import java.util.UUID;

/** Шард локації видно з її id: останній символ збігається з останнім символом id плану. */
@RestController
@RequestMapping("/api/locations")
@RequiredArgsConstructor
class LocationController {

    private final LocationService locations;
    private final ShardRouter router;

    @PutMapping("/{id}")
    LocationResponse update(@PathVariable UUID id, @Valid @RequestBody LocationRequest r) {
        return router.on(id, () -> LocationResponse.from(locations.update(id, r)));
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void delete(@PathVariable UUID id) {
        router.on(id, () -> locations.delete(id));
    }
}
