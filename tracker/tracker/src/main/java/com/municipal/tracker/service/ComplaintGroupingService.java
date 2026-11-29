package com.municipal.tracker.service;

import com.municipal.tracker.model.*;
import com.municipal.tracker.repository.*;
import lombok.RequiredArgsConstructor;
import jakarta.persistence.EntityManager;
import org.springframework.stereotype.Service;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;

/** Deterministic proximity rules; these are not proof of a duplicate. */
@Service
@RequiredArgsConstructor
public class ComplaintGroupingService {
    static final double DUPLICATE_DISTANCE_METRES = 30;
    static final double PROJECT_DISTANCE_METRES = 1000;
    private final ComplaintRepository complaints;
    private final ProjectRepository projects;
    private final WardRepository wards;
    private final ComplaintLinkAuditService linkAudit;
    private final EntityManager entityManager;

    public void matchNew(Complaint incoming) {
        Ward ward = incoming.effectiveWard();
        if (ward == null || ward.getId() == null || !valid(incoming.getLatitude(), incoming.getLongitude())) return;
        // Serialize new reports in the same ward so concurrent submissions do not create two roots.
        wards.findLockedById(ward.getId()).orElseThrow();
        LocalDateTime cutoff = LocalDateTime.now().minusDays(30);
        var candidate = complaints.findByReportingUserWardIdOrderByCreatedAtDesc(ward.getId()).stream()
            .filter(c -> c.getDuplicateOfId() == null && !c.isAutomaticMatchBlocked() && c.getStatus() != ComplaintStatus.RESOLVED
                    && c.getFinalIssueType() == incoming.getFinalIssueType() && c.getCreatedAt() != null && !c.getCreatedAt().isBefore(cutoff)
                    && valid(c.getLatitude(), c.getLongitude()))
            .filter(c -> distance(incoming.getLatitude(), incoming.getLongitude(), c.getLatitude(), c.getLongitude()) <= DUPLICATE_DISTANCE_METRES)
            .min(Comparator.comparingDouble((Complaint c) -> distance(incoming.getLatitude(), incoming.getLongitude(), c.getLatitude(), c.getLongitude())).thenComparing(Complaint::getId));
        if (candidate.isPresent()) {
            Complaint root = complaints.findLockedById(candidate.get().getId()).orElseThrow();
            entityManager.refresh(root);
            if (root.getStatus() != ComplaintStatus.RESOLVED) {
                if (root.getMunicipalProject() == null && !"MANUAL_UNLINKED".equals(root.getLinkSource())) {
                    findProject(root).ifPresent(project -> {
                        root.setMunicipalProject(project); root.setLinkSource("AUTO");
                        linkAudit.record(root, "AUTO_LINKED", null, project, null, linkReason(root));
                        for (Complaint member : complaints.findByDuplicateOfIdOrderByIdAsc(root.getId())) {
                            member.setMunicipalProject(project); member.setLinkSource("AUTO");
                        }
                    });
                }
                incoming.setDuplicateOfId(root.getId()); incoming.setStatus(root.getStatus());
                incoming.setMunicipalProject(root.getMunicipalProject()); incoming.setLinkSource(root.getLinkSource());
                return;
            }
        }
        findProject(incoming).ifPresent(project -> { incoming.setMunicipalProject(project); incoming.setLinkSource("AUTO"); });
    }

    private java.util.Optional<MunicipalProject> findProject(Complaint complaint) {
        ProjectType matchingType = matchingProjectType(complaint.getFinalIssueType());
        if (matchingType == null || complaint.effectiveWard() == null || complaint.effectiveWard().getId() == null
                || !valid(complaint.getLatitude(), complaint.getLongitude())) return java.util.Optional.empty();
        return projects.findByWardId(complaint.effectiveWard().getId()).stream()
            .filter(p -> p.getProjectType() == matchingType
                && List.of(ProjectStatus.SANCTIONED, ProjectStatus.IN_PROGRESS, ProjectStatus.DELAYED).contains(p.getStatus())
                && valid(p.getLatitude(), p.getLongitude()))
            .filter(p -> distance(complaint.getLatitude(), complaint.getLongitude(), p.getLatitude(), p.getLongitude()) <= PROJECT_DISTANCE_METRES)
            .min(Comparator.comparingDouble((MunicipalProject p) -> distance(complaint.getLatitude(), complaint.getLongitude(), p.getLatitude(), p.getLongitude())).thenComparing(MunicipalProject::getId));
    }

    public void matchExistingForNewProject(MunicipalProject project) {
        if (project.getWard() == null || project.getWard().getId() == null || !isAutoLinkProjectType(project.getProjectType())
                || !valid(project.getLatitude(), project.getLongitude())) return;
        wards.findLockedById(project.getWard().getId()).orElseThrow();
        for (Complaint c : complaints.findByReportingUserWardIdOrderByCreatedAtDesc(project.getWard().getId())) {
            if (c.getDuplicateOfId() != null || c.getMunicipalProject() != null || "MANUAL_UNLINKED".equals(c.getLinkSource()) || c.getStatus() == ComplaintStatus.RESOLVED
                    || matchingProjectType(c.getFinalIssueType()) != project.getProjectType() || !valid(c.getLatitude(), c.getLongitude())) continue;
            Complaint root = complaints.findLockedById(c.getId()).orElseThrow();
            // Refresh after waiting for the lock so a concurrent manual unlink is respected.
            entityManager.refresh(root);
            if (root.getMunicipalProject() != null || "MANUAL_UNLINKED".equals(root.getLinkSource()) || root.getStatus() == ComplaintStatus.RESOLVED) continue;
            var matched = findProject(root);
            if (matched.isEmpty()) continue;
            root.setMunicipalProject(matched.get()); root.setLinkSource("AUTO");
            linkAudit.record(root, "AUTO_LINKED", null, matched.get(), null, linkReason(root));
            for (Complaint member : complaints.findByDuplicateOfIdOrderByIdAsc(root.getId())) {
                member.setMunicipalProject(matched.get()); member.setLinkSource("AUTO");
            }
        }
    }
    static ProjectType matchingProjectType(ComplaintIssueType issueType) {
        if (issueType == null) return null;
        return switch (issueType) {
            case POTHOLE -> ProjectType.ROAD_REPAIR;
            case DOMESTIC_TRASH -> ProjectType.WASTE_COLLECTION;
            case ILLEGAL_PARKING -> ProjectType.PARKING_ENFORCEMENT;
            case DAMAGED_SIGN -> ProjectType.TRAFFIC_SIGN_REPAIR;
            default -> null;
        };
    }
    private static boolean isAutoLinkProjectType(ProjectType type) {
        return type == ProjectType.ROAD_REPAIR || type == ProjectType.WASTE_COLLECTION
                || type == ProjectType.PARKING_ENFORCEMENT || type == ProjectType.TRAFFIC_SIGN_REPAIR;
    }
    public String linkReason(Complaint complaint) {
        ProjectType type = matchingProjectType(complaint.getFinalIssueType());
        return "Nearest eligible " + (type == null ? "matching work" : type.name())
                + " project within 1 km in the same ward";
    }
    static boolean valid(Double lat, Double lng) { return lat != null && lng != null && Double.isFinite(lat) && Double.isFinite(lng) && Math.abs(lat) <= 90 && Math.abs(lng) <= 180; }
    static double distance(double lat1, double lon1, double lat2, double lon2) {
        double dlat = Math.toRadians(lat2-lat1), dlon = Math.toRadians(lon2-lon1);
        double a = Math.pow(Math.sin(dlat/2),2) + Math.cos(Math.toRadians(lat1))*Math.cos(Math.toRadians(lat2))*Math.pow(Math.sin(dlon/2),2);
        return 6371000 * 2 * Math.atan2(Math.sqrt(a), Math.sqrt(Math.max(0,1-a)));
    }
}
