package com.municipal.tracker.dto;
import com.municipal.tracker.model.ComplaintLinkEvent;
import java.time.LocalDateTime;
public record ComplaintLinkEventResponse(Long id, String action, Long previousProjectId, String previousProjectName,
        Long newProjectId, String newProjectName, Long actorId, String actorName, String reason, LocalDateTime createdAt) {
    public static ComplaintLinkEventResponse from(ComplaintLinkEvent e) {
        return new ComplaintLinkEventResponse(e.getId(),e.getAction(),e.getPreviousProjectId(),e.getPreviousProjectName(),
                e.getNewProjectId(),e.getNewProjectName(),e.getActorId(),e.getActorName(),e.getReason(),e.getCreatedAt());
    }
}
