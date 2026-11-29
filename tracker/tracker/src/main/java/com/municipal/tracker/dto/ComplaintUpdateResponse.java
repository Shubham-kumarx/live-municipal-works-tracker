package com.municipal.tracker.dto;

import com.municipal.tracker.model.ComplaintStatus;
import com.municipal.tracker.model.ComplaintUpdate;
import java.time.LocalDateTime;

public record ComplaintUpdateResponse(Long id, ComplaintStatus status, String note, String author,
                                      LocalDateTime createdAt, String imageUrl) {
    public static ComplaintUpdateResponse from(ComplaintUpdate update) { return from(update, update.getComplaint().getId()); }
    public static ComplaintUpdateResponse from(ComplaintUpdate update, Long visibleComplaintId) {
        return new ComplaintUpdateResponse(update.getId(), update.getStatus(), update.getNote(),
                update.getActor().getFullName(), update.getCreatedAt(), update.getImageUrl() == null ? null
                : "/api/complaints/" + visibleComplaintId + "/updates/" + update.getId() + "/image");
    }
}
