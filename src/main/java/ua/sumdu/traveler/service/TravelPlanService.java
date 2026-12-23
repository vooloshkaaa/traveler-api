package ua.sumdu.traveler.service;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ua.sumdu.traveler.dto.PlanRequest;
import ua.sumdu.traveler.dto.PlanResponse;
import ua.sumdu.traveler.entity.TravelPlan;
import ua.sumdu.traveler.exception.NotFoundException;
import ua.sumdu.traveler.exception.VersionConflictException;
import ua.sumdu.traveler.repository.TravelPlanRepository;
import ua.sumdu.traveler.shard.ShardRouter;

import java.util.Comparator;
import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class TravelPlanService {
    private final TravelPlanRepository plans;
    private final ShardRouter router;

    @Transactional
    public TravelPlan create(UUID id, PlanRequest r) {
        validateDates(r);
        TravelPlan p = new TravelPlan();
        p.setId(id);
        apply(p, r);
        return plans.saveAndFlush(p);          // @Generated підтягне version/created_at
    }

    // БЕЗ @Transactional: транзакції відкриваються окремо на кожному шарді
    public List<PlanResponse> listAll() {
        return router.onAllShards(shard -> plans.findAllWithCount().stream()
                        .map(row -> PlanResponse.summary((TravelPlan) row[0], (Long) row[1]))
                        .toList())
                .stream()
                .flatMap(List::stream)
                .sorted(Comparator.comparing(PlanResponse::updatedAt, Comparator.nullsLast(Comparator.reverseOrder())))
                .toList();
    }

    @Transactional(readOnly = true)
    public TravelPlan get(UUID id) {
        return plans.findWithLocationsById(id)
                .orElseThrow(() -> new NotFoundException("Plan " + id));
    }

    @Transactional
    public TravelPlan update(UUID id, PlanRequest r) {
        validateDates(r);
        if (r.version() == null) throw new IllegalArgumentException("version is required");
        int rows = plans.updateWithVersion(id, r.version(), r.title(), r.description(),
                r.startDate(), r.endDate(), r.budget(),
                r.currency() == null ? "USD" : r.currency(),
                Boolean.TRUE.equals(r.isPublic()));
        if (rows == 0) {                       // 0 rows affected означає або 404, або 409
            Integer cur = plans.findVersion(id)
                    .orElseThrow(() -> new NotFoundException("Travel plan not found"));
            throw new VersionConflictException("Conflict: Travel plan was modified by another user", cur);
        }
        return plans.findById(id).orElseThrow();   // кеш очищено, тож читаємо свіжу версію
    }

    @Transactional
    public void delete(UUID id) {
        if (plans.deleteByIdReturningCount(id) == 0) throw new NotFoundException("Plan " + id);
    }

    private void validateDates(PlanRequest r) {
        if (r.startDate() != null && r.endDate() != null && r.endDate().isBefore(r.startDate()))
            throw new IllegalArgumentException("End date must be after start date");
    }

    private void apply(TravelPlan p, PlanRequest r) {
        p.setTitle(r.title());
        p.setDescription(r.description());
        p.setStartDate(r.startDate());
        p.setEndDate(r.endDate());
        p.setBudget(r.budget());
        if (r.currency() != null) {
            p.setCurrency(r.currency());
        }
        p.setPublicPlan(Boolean.TRUE.equals(r.isPublic()));
    }
}