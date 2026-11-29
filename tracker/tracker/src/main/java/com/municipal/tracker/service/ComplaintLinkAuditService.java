package com.municipal.tracker.service;

import com.municipal.tracker.dto.ComplaintLinkEventResponse;
import com.municipal.tracker.model.*;
import com.municipal.tracker.repository.ComplaintLinkEventRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import java.util.List;

@Service @RequiredArgsConstructor
public class ComplaintLinkAuditService {
    private final ComplaintLinkEventRepository events;
    public void record(Complaint complaint, String action, MunicipalProject previous, MunicipalProject next, User actor, String reason) {
        ComplaintLinkEvent event = new ComplaintLinkEvent(); event.setComplaint(complaint); event.setAction(action);
        if (previous != null) { event.setPreviousProjectId(previous.getId()); event.setPreviousProjectName(previous.getProjectName()); }
        if (next != null) { event.setNewProjectId(next.getId()); event.setNewProjectName(next.getProjectName()); }
        event.setActorId(actor == null ? null : actor.getId()); event.setActorName(actor == null ? null : actor.getFullName()); event.setReason(reason);
        events.save(event);
    }
    public List<ComplaintLinkEventResponse> history(Long rootId) {
        return events.findByComplaintIdOrderByCreatedAtAscIdAsc(rootId).stream().map(ComplaintLinkEventResponse::from).toList();
    }
}
