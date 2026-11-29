package com.municipal.tracker.service;

import com.municipal.tracker.dto.ComplaintCreateRequest;
import com.municipal.tracker.dto.ComplaintResponse;
import com.municipal.tracker.dto.ComplaintUpdateResponse;
import com.municipal.tracker.dto.ComplaintLinkEventResponse;
import com.municipal.tracker.repository.ComplaintUpdateRepository;
import com.municipal.tracker.dto.LinkedComplaintResponse;
import com.municipal.tracker.dto.ComplaintLinkedProjectResponse;
import com.municipal.tracker.dto.ProjectLinkOptionResponse;
import com.municipal.tracker.model.*;
import com.municipal.tracker.repository.ComplaintRepository;
import com.municipal.tracker.repository.ProjectRepository;
import com.municipal.tracker.repository.WardRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import java.util.List;
import java.util.Optional;

import static org.springframework.http.HttpStatus.CONFLICT;
import static org.springframework.http.HttpStatus.NOT_FOUND;

@Service
@RequiredArgsConstructor
public class ComplaintService {
    private final ComplaintRepository complaintRepository;
    private final ComplaintImageService complaintImageService;
    private final ProjectRepository projectRepository;
    private final ProjectAccessService projectAccessService;
    private final ComplaintUpdateRepository complaintUpdateRepository;
    private final WardRepository wardRepository;
    private final ComplaintGroupingService groupingService;
    private final ComplaintLinkAuditService linkAudit;

    @Transactional
    public ComplaintResponse create(ComplaintCreateRequest request, MultipartFile image, User actor) {
        return create(request, image, actor, null);
    }

    @Transactional
    public ComplaintResponse create(ComplaintCreateRequest request, MultipartFile image, User actor, Long wardId) {
        if (actor == null || actor.getRole() != Role.CITIZEN) {
            throw new AccessDeniedException("Only citizens can submit complaints");
        }
        Ward issueWard = wardId == null ? actor.getWard() : wardRepository.findById(wardId)
                .filter(ward -> Boolean.TRUE.equals(ward.getActive()))
                .orElseThrow(() -> new ResponseStatusException(NOT_FOUND, "Active ward not found"));
        validateIssueTypes(request);
        validatePredictionState(request);
        ComplaintImageService.StoredComplaintImage stored = complaintImageService.store(image);
        try {
            Complaint complaint = new Complaint();
            complaint.setReportingUser(actor);
            complaint.setWard(issueWard);
            complaint.setImageUrl(stored.url());
            complaint.setDescription(request.description().trim());
            complaint.setLocationAddress(request.locationAddress().trim());
            complaint.setLatitude(request.latitude());
            complaint.setLongitude(request.longitude());
            complaint.setAiPredictedIssueType(request.aiPredictedIssueType());
            complaint.setAiConfidence(request.aiConfidence());
            complaint.setAiConfidenceLevel(request.aiConfidenceLevel() == null
                    ? null : request.aiConfidenceLevel().name());
            complaint.setAiSuggestedSeverity(request.aiSuggestedSeverity());
            complaint.setFinalIssueType(request.finalIssueType());
            complaint.setFinalSeverity(request.finalSeverity());
            complaint.setPredictionState(request.predictionState());
            complaint.setStatus(ComplaintStatus.SUBMITTED);
            groupingService.matchNew(complaint);
            complaintRepository.saveAndFlush(complaint);
            if (complaint.getDuplicateOfId() == null && "AUTO".equals(complaint.getLinkSource()))
                linkAudit.record(complaint, "AUTO_LINKED", null, complaint.getMunicipalProject(), null, "Nearest eligible road-repair project within 1 km in the same ward");
            return toResponse(complaint);
        } catch (RuntimeException exception) {
            complaintImageService.delete(stored);
            throw exception;
        }
    }

    @Transactional
    public ComplaintResponse linkToProject(Long complaintId, Long projectId, User actor) {
        Complaint complaint = complaintRepository.findById(complaintId)
                .orElseThrow(() -> new ResponseStatusException(NOT_FOUND,
                        "Complaint not found: " + complaintId));
        MunicipalProject project = projectRepository.findById(projectId)
                .orElseThrow(() -> new ResponseStatusException(NOT_FOUND,
                        "Project not found: " + projectId));
        complaint = lockedRoot(complaint);
        requireAssociationAccess(actor, complaint, project);
        if (complaint.getMunicipalProject() != null) {
            throw new ResponseStatusException(CONFLICT,
                    "Complaint is already linked to project " + complaint.getMunicipalProject().getId());
        }

        complaint.setMunicipalProject(project); complaint.setLinkSource("MANUAL");
        linkAudit.record(complaint, "MANUAL_LINKED", null, project, actor, null);
        for (Complaint member : complaintRepository.findByDuplicateOfIdOrderByIdAsc(complaint.getId())) {
            member.setMunicipalProject(project); member.setLinkSource("MANUAL");
        }
        return toResponse(complaintRepository.save(complaint));
    }

    @Transactional
    public ComplaintResponse unlinkFromProject(Long complaintId, User actor) {
        Complaint complaint = complaintRepository.findById(complaintId)
                .orElseThrow(() -> new ResponseStatusException(NOT_FOUND,
                        "Complaint not found: " + complaintId));
        complaint = lockedRoot(complaint);
        MunicipalProject project = complaint.getMunicipalProject();
        if (complaint.getStatus() == ComplaintStatus.WORK_ASSIGNED || complaint.getStatus() == ComplaintStatus.RESOLVED) {
            throw new ResponseStatusException(CONFLICT, "Assigned or resolved complaints must remain linked to their work");
        }
        if (project == null) {
            throw new ResponseStatusException(CONFLICT, "Complaint is not linked to a project");
        }
        requireAssociationAccess(actor, complaint, project);

        complaint.setMunicipalProject(null); complaint.setLinkSource("MANUAL_UNLINKED");
        linkAudit.record(complaint, "MANUAL_UNLINKED", project, null, actor, null);
        for (Complaint member : complaintRepository.findByDuplicateOfIdOrderByIdAsc(complaint.getId())) {
            member.setMunicipalProject(null); member.setLinkSource("MANUAL_UNLINKED");
        }
        return toResponse(complaintRepository.save(complaint));
    }

    @Transactional(readOnly = true)
    public List<ComplaintLinkEventResponse> linkHistory(Long complaintId, User actor) {
        Complaint complaint = complaintRepository.findById(complaintId)
                .orElseThrow(() -> new ResponseStatusException(NOT_FOUND, "Complaint not found"));
        requireComplaintManagementAccess(actor, complaint);
        Long rootId = complaint.getDuplicateOfId() == null ? complaint.getId() : complaint.getDuplicateOfId();
        return linkAudit.history(rootId);
    }

    @Transactional
    public ComplaintResponse correctProject(Long complaintId, Long projectId, String reason, User actor) {
        Complaint complaint = complaintRepository.findById(complaintId)
                .orElseThrow(() -> new ResponseStatusException(NOT_FOUND, "Complaint not found"));
        Complaint root = lockedRoot(complaint);
        MunicipalProject next = projectRepository.findById(projectId)
                .orElseThrow(() -> new ResponseStatusException(NOT_FOUND, "Project not found"));
        requireAssociationAccess(actor, root, next);
        if (reason == null || reason.isBlank() || reason.trim().length() > 1000) throw new IllegalArgumentException("A correction reason is required (maximum 1000 characters)");
        MunicipalProject previous = root.getMunicipalProject();
        if (previous == null) throw new ResponseStatusException(CONFLICT, "Use Link to add a project first");
        if (previous.getId().equals(next.getId())) throw new ResponseStatusException(CONFLICT, "Choose a different project");
        root.setMunicipalProject(next); root.setLinkSource("MANUAL");
        for (Complaint member : complaintRepository.findByDuplicateOfIdOrderByIdAsc(root.getId())) {
            member.setMunicipalProject(next); member.setLinkSource("MANUAL");
        }
        linkAudit.record(root, "MANUAL_REASSIGNED", previous, next, actor, reason.trim());
        return toResponse(root);
    }

    @Transactional(readOnly = true)
    public List<LinkedComplaintResponse> getLinkedComplaints(Long projectId, User actor) {
        MunicipalProject project = projectRepository.findById(projectId)
                .orElseThrow(() -> new ResponseStatusException(NOT_FOUND,
                        "Project not found: " + projectId));
        projectAccessService.requireProjectWardAccess(actor, project);
        return complaintRepository.findByMunicipalProjectIdOrderByCreatedAtDesc(projectId).stream()
                .filter(complaint -> complaint.getDuplicateOfId() == null)
                .map(LinkedComplaintResponse::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public Optional<ComplaintLinkedProjectResponse> getLinkedProject(Long complaintId, User actor) {
        Complaint complaint = complaintRepository.findById(complaintId)
                .orElseThrow(() -> new ResponseStatusException(NOT_FOUND,
                        "Complaint not found: " + complaintId));
        requireComplaintManagementAccess(actor, complaint);
        return Optional.ofNullable(complaint.getMunicipalProject())
                .map(ComplaintLinkedProjectResponse::from);
    }

    private void requireComplaintManagementAccess(User actor, Complaint complaint) {
        if (actor == null || (actor.getRole() != Role.MUNICIPAL_ADMIN
                && actor.getRole() != Role.WARD_OFFICER)) {
            throw new AccessDeniedException("Only authorized administrative users can access complaints");
        }
        if (actor.getRole() == Role.WARD_OFFICER) {
            Ward actorWard = actor.getWard();
            Ward reporterWard = complaint.effectiveWard();
            if (actorWard == null || reporterWard == null
                    || !actorWard.getId().equals(reporterWard.getId())) {
                throw new AccessDeniedException("You cannot access complaints from another ward");
            }
        }
    }

    @Transactional(readOnly = true)
    public List<ComplaintResponse> listForCitizen(User actor) {
        if (actor == null || actor.getRole() != Role.CITIZEN) {
            throw new AccessDeniedException("Only citizens can access their submitted complaints");
        }
        return complaintRepository.findByReportingUserIdOrderByCreatedAtDesc(actor.getId()).stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<ComplaintResponse> listForManager(User actor) {
        requireManager(actor);
        List<Complaint> complaints = actor.getRole() == Role.MUNICIPAL_ADMIN
                ? complaintRepository.findAllByOrderByCreatedAtDesc()
                : complaintRepository.findByReportingUserWardIdOrderByCreatedAtDesc(actor.getWard().getId());
        return complaints.stream().map(this::toResponse).toList();
    }

    @Transactional(readOnly = true)
    public List<ProjectLinkOptionResponse> listLinkableProjects(User actor) {
        requireManager(actor);
        List<MunicipalProject> projects = actor.getRole() == Role.MUNICIPAL_ADMIN
                ? projectRepository.findAll()
                : projectRepository.findByWardId(actor.getWard().getId());
        return projects.stream().map(ProjectLinkOptionResponse::from).toList();
    }

    private void requireManager(User actor) {
        if (actor == null || (actor.getRole() != Role.MUNICIPAL_ADMIN
                && actor.getRole() != Role.WARD_OFFICER)) {
            throw new AccessDeniedException("Only authorized administrative users can access complaints");
        }
        if (actor.getRole() == Role.WARD_OFFICER && actor.getWard() == null) {
            throw new AccessDeniedException("Ward officer has no assigned ward");
        }
    }

    private void requireAssociationAccess(User actor, Complaint complaint, MunicipalProject project) {
        if (actor == null || (actor.getRole() != Role.MUNICIPAL_ADMIN
                && actor.getRole() != Role.WARD_OFFICER)) {
            throw new AccessDeniedException("Only authorized administrative users can manage complaint links");
        }
        projectAccessService.requireOfficerWardAccess(actor, project);
        Ward issueWard = complaint.effectiveWard();
        if (issueWard == null || project.getWard() == null || !issueWard.getId().equals(project.getWard().getId())) {
            throw new AccessDeniedException("Complaint and project must belong to the same ward");
        }
    }

    @Transactional(readOnly = true)
    public List<ComplaintUpdateResponse> history(Long complaintId, User actor) {
        Complaint complaint = complaintRepository.findById(complaintId)
                .orElseThrow(() -> new ResponseStatusException(NOT_FOUND, "Complaint not found"));
        requireHistoryAccess(actor, complaint);
        Long rootId = complaint.getDuplicateOfId() == null ? complaint.getId() : complaint.getDuplicateOfId();
        return complaintUpdateRepository.findByComplaintIdOrderByCreatedAtAscIdAsc(rootId)
                .stream().map(update -> ComplaintUpdateResponse.from(update, complaintId)).toList();
    }

    void requireHistoryAccess(User actor, Complaint complaint) {
        if (actor != null && actor.getRole() == Role.CITIZEN && complaint.getReportingUser().getId().equals(actor.getId())) return;
        requireComplaintManagementAccess(actor, complaint);
    }

    @Transactional
    public ComplaintUpdateResponse updateStatus(Long complaintId, ComplaintStatus next, String note, MultipartFile image, User actor) {
        Complaint complaint = complaintRepository.findById(complaintId)
                .orElseThrow(() -> new ResponseStatusException(NOT_FOUND, "Complaint not found"));
        complaint = lockedRoot(complaint);
        requireComplaintManagementAccess(actor, complaint);
        if (next == null || note == null || note.isBlank() || note.trim().length() > 2000)
            throw new IllegalArgumentException("A status and note of up to 2000 characters are required");
        ComplaintStatus current = complaint.getStatus();
        boolean allowed = current == next || (current == ComplaintStatus.SUBMITTED && next == ComplaintStatus.UNDER_REVIEW)
                || (current == ComplaintStatus.UNDER_REVIEW && next == ComplaintStatus.WORK_ASSIGNED)
                || (current == ComplaintStatus.WORK_ASSIGNED && next == ComplaintStatus.RESOLVED);
        if (!allowed || current == ComplaintStatus.RESOLVED && next != current)
            throw new ResponseStatusException(CONFLICT, "Invalid complaint status transition");
        if (next == ComplaintStatus.WORK_ASSIGNED && complaint.getMunicipalProject() == null)
            throw new ResponseStatusException(CONFLICT, "Link a work project before assigning work");
        if (next == ComplaintStatus.RESOLVED && (image == null || image.isEmpty()))
            throw new IllegalArgumentException("A resolution photo is required");
        ComplaintImageService.StoredComplaintImage stored = image == null || image.isEmpty() ? null : complaintImageService.store(image);
        try {
            complaint.setStatus(next);
            for (Complaint member : complaintRepository.findByDuplicateOfIdOrderByIdAsc(complaint.getId())) member.setStatus(next);
            ComplaintUpdate update = new ComplaintUpdate();
            update.setComplaint(complaint); update.setActor(actor); update.setStatus(next); update.setNote(note.trim());
            update.setImageUrl(stored == null ? null : stored.url());
            ComplaintUpdate saved = complaintUpdateRepository.saveAndFlush(update);
            return ComplaintUpdateResponse.from(saved);
        } catch (RuntimeException ex) {
            if (stored != null) complaintImageService.delete(stored);
            throw ex;
        }
    }

    @Transactional
    public ComplaintResponse separateReport(Long complaintId, User actor) {
        Complaint member = complaintRepository.findById(complaintId)
                .orElseThrow(() -> new ResponseStatusException(NOT_FOUND, "Complaint not found"));
        requireComplaintManagementAccess(actor, member);
        Ward ward = member.effectiveWard();
        if (ward != null && ward.getId() != null) wardRepository.findLockedById(ward.getId()).orElseThrow();
        if (member.getDuplicateOfId() == null)
            throw new ResponseStatusException(CONFLICT, "This report is already the group's primary issue");
        Complaint root = lockedRoot(member);
        for (ComplaintUpdate original : complaintUpdateRepository.findByComplaintIdOrderByCreatedAtAscIdAsc(root.getId())) {
            ComplaintUpdate copy = new ComplaintUpdate();
            copy.setComplaint(member); copy.setActor(original.getActor()); copy.setStatus(original.getStatus());
            copy.setNote(original.getNote()); copy.setImageUrl(original.getImageUrl()); copy.setCreatedAt(original.getCreatedAt());
            complaintUpdateRepository.save(copy);
        }
        member.setDuplicateOfId(null);
        member.setAutomaticMatchBlocked(true);
        complaintRepository.saveAndFlush(member);
        linkAudit.record(member, "SEPARATED_FROM_GROUP", root.getMunicipalProject(), member.getMunicipalProject(), actor,
                "Separated from issue #" + root.getId() + "; earlier link history remains with that issue.");
        return toResponse(member);
    }

    private Complaint lockedRoot(Complaint complaint) {
        Long rootId = complaint.getDuplicateOfId() == null ? complaint.getId() : complaint.getDuplicateOfId();
        return complaintRepository.findLockedById(rootId)
                .orElseThrow(() -> new ResponseStatusException(NOT_FOUND, "Complaint group not found"));
    }

    private ComplaintResponse toResponse(Complaint complaint) {
        Long rootId = complaint.getDuplicateOfId() == null ? complaint.getId() : complaint.getDuplicateOfId();
        return ComplaintResponse.from(complaint, rootId == null ? 1 : 1 + complaintRepository.countByDuplicateOfId(rootId),
                rootId == null ? 1 : complaintRepository.countDistinctReportersInGroup(rootId));
    }

    private void validatePredictionState(ComplaintCreateRequest request) {
        boolean hasAnyAi = request.aiPredictedIssueType() != null || request.aiConfidence() != null
                || request.aiConfidenceLevel() != null || request.aiSuggestedSeverity() != null;
        boolean hasCompleteAi = request.aiPredictedIssueType() != null && request.aiConfidence() != null
                && request.aiConfidenceLevel() != null && request.aiSuggestedSeverity() != null;

        if (request.predictionState() == ComplaintPredictionState.MANUAL && hasAnyAi) {
            throw new IllegalArgumentException("Manual complaints must not include AI prediction fields");
        }
        if (request.predictionState() != ComplaintPredictionState.MANUAL && !hasCompleteAi) {
            throw new IllegalArgumentException("AI-assisted complaints require complete prediction fields");
        }
        if (request.predictionState() == ComplaintPredictionState.CONFIRMED
                && (request.finalIssueType() != request.aiPredictedIssueType()
                    || request.finalSeverity() != request.aiSuggestedSeverity())) {
            throw new IllegalArgumentException("Confirmed classification must match the AI suggestion");
        }
    }

    private void validateIssueTypes(ComplaintCreateRequest request) {
        if (request.finalIssueType() == null
                || !request.finalIssueType().isSupportedClassification()) {
            throw new IllegalArgumentException(
                    "Final issue type must be DOMESTIC_TRASH, ILLEGAL_PARKING, DAMAGED_SIGN, or POTHOLE");
        }
        if (request.aiPredictedIssueType() != null
                && !request.aiPredictedIssueType().isSupportedClassification()) {
            throw new IllegalArgumentException(
                    "AI predicted issue type must be DOMESTIC_TRASH, ILLEGAL_PARKING, DAMAGED_SIGN, or POTHOLE");
        }
    }
}
