package com.municipal.tracker.dto;

import com.municipal.tracker.model.MunicipalProject;
import com.municipal.tracker.model.ProjectStatus;
import com.municipal.tracker.model.ProjectType;

public record ProjectLinkOptionResponse(
        Long id,
        String projectName,
        ProjectStatus status,
        Long wardId,
        String locationAddress, ProjectType projectType, Double latitude, Double longitude) {
    public static ProjectLinkOptionResponse from(MunicipalProject project) {
        return new ProjectLinkOptionResponse(project.getId(), project.getProjectName(), project.getStatus(),
                project.getWard() == null ? null : project.getWard().getId(), project.getLocationAddress(),
                project.getProjectType(), project.getLatitude(), project.getLongitude());
    }
}
