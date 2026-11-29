package com.municipal.tracker.dto;

import com.municipal.tracker.model.*;

import java.time.LocalDateTime;

public record ComplaintResponse(
        Long id,
        Long reportingUserId,
        String reportingUserName,
        String imageUrl,
        String description,
        String locationAddress,
        Double latitude,
        Double longitude,
        ComplaintIssueType aiPredictedIssueType,
        Double aiConfidence,
        String aiConfidenceLevel,
        ComplaintSeverity aiSuggestedSeverity,
        ComplaintIssueType finalIssueType,
        ComplaintSeverity finalSeverity,
        ComplaintPredictionState predictionState,
        ComplaintStatus status,
        Long municipalProjectId,
        LocalDateTime createdAt,
        LocalDateTime updatedAt,
        Long wardId,
        String wardName,
        Long groupId,
        long reportCount,
        long citizenCount,
        String linkSource
) {
    public static ComplaintResponse from(Complaint complaint) { return from(complaint, 1, 1); }
    public static ComplaintResponse from(Complaint complaint, long reportCount, long citizenCount) {
        User reporter = complaint.getReportingUser();
        MunicipalProject project = complaint.getMunicipalProject();
        return new ComplaintResponse(
                complaint.getId(), reporter.getId(), reporter.getFullName(), imageUrl(complaint),
                complaint.getDescription(), complaint.getLocationAddress(), complaint.getLatitude(),
                complaint.getLongitude(), complaint.getAiPredictedIssueType(), complaint.getAiConfidence(),
                complaint.getAiConfidenceLevel(), complaint.getAiSuggestedSeverity(),
                complaint.getFinalIssueType(), complaint.getFinalSeverity(), complaint.getPredictionState(),
                complaint.getStatus(), project == null ? null : project.getId(), complaint.getCreatedAt(),
                complaint.getUpdatedAt(), complaint.effectiveWard() == null ? null : complaint.effectiveWard().getId(),
                complaint.effectiveWard() == null ? null : complaint.effectiveWard().getWardName(),
                complaint.getDuplicateOfId() == null ? complaint.getId() : complaint.getDuplicateOfId(), reportCount, citizenCount, complaint.getLinkSource());
    }

    private static String imageUrl(Complaint complaint) {
        return complaint.getImageUrl() == null ? null
                : "/api/complaints/" + complaint.getId() + "/image";
    }
}
