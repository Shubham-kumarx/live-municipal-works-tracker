package com.municipal.tracker.service;

import com.municipal.tracker.model.*;
import com.municipal.tracker.repository.*;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.time.Duration;
import java.util.*;

@Service
@RequiredArgsConstructor
public class WardResponseComparisonService {
    private final WardRepository wards;
    private final ComplaintRepository complaints;
    private final ComplaintUpdateRepository updates;

    public record WardMetric(Long wardId, String wardName, long complaintCount, long resolvedCount,
                             long timedResolvedCount, Double medianResolutionDays) { }

    @Transactional(readOnly = true)
    public List<WardMetric> compare(User actor) {
        if (actor == null || (actor.getRole() != Role.MUNICIPAL_ADMIN && actor.getRole() != Role.WARD_OFFICER))
            throw new AccessDeniedException("Administrative access required");
        if (actor.getRole() == Role.WARD_OFFICER && (actor.getWard() == null || actor.getWard().getId() == null))
            throw new AccessDeniedException("Ward officer has no assigned ward");
        List<Complaint> scoped = actor.getRole() == Role.MUNICIPAL_ADMIN
                ? complaints.findAllByOrderByCreatedAtDesc()
                : complaints.findByReportingUserWardIdOrderByCreatedAtDesc(actor.getWard().getId());
        scoped = scoped.stream().filter(c -> c.getDuplicateOfId() == null).toList();
        List<Long> resolvedIds = scoped.stream().filter(c -> c.getStatus() == ComplaintStatus.RESOLVED).map(Complaint::getId).toList();
        Map<Long, java.time.LocalDateTime> resolvedTimes = new HashMap<>();
        if (!resolvedIds.isEmpty()) {
            for (ComplaintUpdate update : updates.findByComplaintIdInAndStatusOrderByCreatedAtAsc(resolvedIds, ComplaintStatus.RESOLVED))
                resolvedTimes.putIfAbsent(update.getComplaint().getId(), update.getCreatedAt());
        }
        List<Ward> scopedWards = actor.getRole() == Role.MUNICIPAL_ADMIN ? wards.findAll() : List.of(actor.getWard());
        List<WardMetric> result = new ArrayList<>();
        for (Ward ward : scopedWards) {
            List<Complaint> inWard = scoped.stream().filter(c -> c.effectiveWard() != null && Objects.equals(c.effectiveWard().getId(), ward.getId())).toList();
            result.add(metric(ward.getId(), ward.getWardName(), inWard, resolvedTimes));
        }
        List<Complaint> unassigned = scoped.stream().filter(c -> c.effectiveWard() == null).toList();
        if (!unassigned.isEmpty() && actor.getRole() == Role.MUNICIPAL_ADMIN) result.add(metric(null, "Unassigned", unassigned, resolvedTimes));
        return result;
    }
    private WardMetric metric(Long id, String name, List<Complaint> items, Map<Long, java.time.LocalDateTime> times) {
        List<Double> days = items.stream().filter(c -> c.getStatus() == ComplaintStatus.RESOLVED && c.getCreatedAt() != null && times.get(c.getId()) != null && !times.get(c.getId()).isBefore(c.getCreatedAt()))
                .map(c -> Duration.between(c.getCreatedAt(), times.get(c.getId())).toMillis() / 86400000.0).sorted().toList();
        int n = days.size();
        Double median = n == 0 ? null : (n % 2 == 1 ? days.get(n / 2) : (days.get(n / 2 - 1) + days.get(n / 2)) / 2.0);
        return new WardMetric(id, name, items.size(), items.stream().filter(c -> c.getStatus() == ComplaintStatus.RESOLVED).count(), n, median);
    }
}
