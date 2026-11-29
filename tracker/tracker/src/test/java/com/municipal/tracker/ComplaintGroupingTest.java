package com.municipal.tracker;

import com.municipal.tracker.model.*;
import com.municipal.tracker.repository.*;
import com.municipal.tracker.service.ComplaintGroupingService;
import org.junit.jupiter.api.Test;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class ComplaintGroupingTest {
    private final ComplaintRepository complaints = mock(ComplaintRepository.class);
    private final ProjectRepository projects = mock(ProjectRepository.class);
    private final WardRepository wards = mock(WardRepository.class);
    private final ComplaintGroupingService service = new ComplaintGroupingService(complaints, projects, wards, mock(com.municipal.tracker.service.ComplaintLinkAuditService.class), mock(jakarta.persistence.EntityManager.class));
    private final Ward ward = new Ward();
    private Complaint issue(long id, double lat, double lon) {
        ward.setId(1L); Complaint c = new Complaint(); c.setId(id); c.setWard(ward); c.setLatitude(lat); c.setLongitude(lon);
        c.setFinalIssueType(ComplaintIssueType.POTHOLE); c.setStatus(ComplaintStatus.SUBMITTED); c.setCreatedAt(LocalDateTime.now()); return c;
    }
    @Test void nearbyReportJoinsRootAndInheritsAutomaticallyLinkedProject() {
        Complaint root = issue(1,28.63,77.27), incoming = issue(2,28.6301,77.2701);
        MunicipalProject project = new MunicipalProject(); project.setId(10L); project.setWard(ward); project.setLatitude(28.63); project.setLongitude(77.27); project.setProjectType(ProjectType.ROAD_REPAIR); project.setStatus(ProjectStatus.IN_PROGRESS);
        when(wards.findLockedById(1L)).thenReturn(Optional.of(ward));
        when(complaints.findByReportingUserWardIdOrderByCreatedAtDesc(1L)).thenReturn(List.of(root));
        when(complaints.findLockedById(1L)).thenReturn(Optional.of(root)); when(projects.findByWardId(1L)).thenReturn(List.of(project));
        service.matchNew(incoming);
        assertThat(incoming.getDuplicateOfId()).isEqualTo(1L); assertThat(incoming.getMunicipalProject()).isSameAs(project);
        assertThat(root.getMunicipalProject()).isSameAs(project); assertThat(incoming.getLinkSource()).isEqualTo("AUTO");
    }
    @Test void unrelatedOrResolvedReportsAreNotGrouped() {
        Complaint resolved = issue(1,28.63,77.27); resolved.setStatus(ComplaintStatus.RESOLVED);
        Complaint distant = issue(2,28.64,77.27); Complaint incoming = issue(3,28.63,77.27);
        when(wards.findLockedById(1L)).thenReturn(Optional.of(ward));
        when(complaints.findByReportingUserWardIdOrderByCreatedAtDesc(1L)).thenReturn(List.of(resolved,distant));
        when(projects.findByWardId(1L)).thenReturn(List.of()); service.matchNew(incoming);
        assertThat(incoming.getDuplicateOfId()).isNull(); assertThat(incoming.getMunicipalProject()).isNull();
    }
    @Test void explicitlySeparatedReportIsNotAutomaticallyGroupedAgain() {
        Complaint separated = issue(1,28.63,77.27); separated.setAutomaticMatchBlocked(true);
        Complaint incoming = issue(2,28.63,77.27);
        when(wards.findLockedById(1L)).thenReturn(Optional.of(ward));
        when(complaints.findByReportingUserWardIdOrderByCreatedAtDesc(1L)).thenReturn(List.of(separated));
        when(projects.findByWardId(1L)).thenReturn(List.of());
        service.matchNew(incoming);
        assertThat(incoming.getDuplicateOfId()).isNull();
    }
    @Test void allFourIssueTypesMatchOnlyTheirSpecificActiveProjectTypes() {
        var mapping = java.util.Map.of(ComplaintIssueType.POTHOLE, ProjectType.ROAD_REPAIR,
                ComplaintIssueType.DOMESTIC_TRASH, ProjectType.WASTE_COLLECTION,
                ComplaintIssueType.ILLEGAL_PARKING, ProjectType.PARKING_ENFORCEMENT,
                ComplaintIssueType.DAMAGED_SIGN, ProjectType.TRAFFIC_SIGN_REPAIR);
        ward.setId(1L); when(wards.findLockedById(1L)).thenReturn(Optional.of(ward));
        when(complaints.findByReportingUserWardIdOrderByCreatedAtDesc(1L)).thenReturn(List.of());
        for (var entry : mapping.entrySet()) {
            Complaint incoming = issue(100, 28.63, 77.27); incoming.setFinalIssueType(entry.getKey());
            MunicipalProject wrong = new MunicipalProject(); wrong.setId(1L); wrong.setWard(ward); wrong.setLatitude(28.63); wrong.setLongitude(77.27); wrong.setStatus(ProjectStatus.IN_PROGRESS); wrong.setProjectType(ProjectType.OTHER);
            MunicipalProject eligible = new MunicipalProject(); eligible.setId(2L); eligible.setWard(ward); eligible.setLatitude(28.6301); eligible.setLongitude(77.27); eligible.setStatus(ProjectStatus.IN_PROGRESS); eligible.setProjectType(entry.getValue());
            MunicipalProject closed = new MunicipalProject(); closed.setId(3L); closed.setWard(ward); closed.setLatitude(28.63); closed.setLongitude(77.27); closed.setStatus(ProjectStatus.COMPLETED); closed.setProjectType(entry.getValue());
            when(projects.findByWardId(1L)).thenReturn(List.of(wrong, eligible, closed));
            service.matchNew(incoming);
            assertThat(incoming.getMunicipalProject()).as(entry.getKey().name()).isSameAs(eligible);
            assertThat(incoming.getLinkSource()).isEqualTo("AUTO");
            assertThat(service.linkReason(incoming)).contains(entry.getValue().name());
        }
    }
    @Test void matchingNewWorkLinksExistingIssueButHonoursManualUnlink() {
        Complaint issue = issue(1,28.63,77.27); issue.setFinalIssueType(ComplaintIssueType.DAMAGED_SIGN);
        MunicipalProject project = new MunicipalProject(); project.setId(5L); project.setWard(ward); project.setLatitude(28.63); project.setLongitude(77.27); project.setStatus(ProjectStatus.SANCTIONED); project.setProjectType(ProjectType.TRAFFIC_SIGN_REPAIR);
        when(wards.findLockedById(1L)).thenReturn(Optional.of(ward));
        when(complaints.findByReportingUserWardIdOrderByCreatedAtDesc(1L)).thenReturn(List.of(issue));
        when(complaints.findLockedById(1L)).thenReturn(Optional.of(issue)); when(projects.findByWardId(1L)).thenReturn(List.of(project));
        service.matchExistingForNewProject(project); assertThat(issue.getMunicipalProject()).isSameAs(project);
        issue.setMunicipalProject(null); issue.setLinkSource("MANUAL_UNLINKED");
        service.matchExistingForNewProject(project); assertThat(issue.getMunicipalProject()).isNull();
    }
    @Test void manualUnlinkDuringProjectCreationIsNotOverwrittenAfterLock() {
        Complaint stale = issue(1,28.63,77.27); stale.setFinalIssueType(ComplaintIssueType.DOMESTIC_TRASH);
        Complaint locked = issue(1,28.63,77.27); locked.setFinalIssueType(ComplaintIssueType.DOMESTIC_TRASH); locked.setLinkSource("MANUAL_UNLINKED");
        MunicipalProject project = new MunicipalProject(); project.setId(5L); project.setWard(ward); project.setLatitude(28.63); project.setLongitude(77.27); project.setStatus(ProjectStatus.SANCTIONED); project.setProjectType(ProjectType.WASTE_COLLECTION);
        when(wards.findLockedById(1L)).thenReturn(Optional.of(ward));
        when(complaints.findByReportingUserWardIdOrderByCreatedAtDesc(1L)).thenReturn(List.of(stale));
        when(complaints.findLockedById(1L)).thenReturn(Optional.of(locked));
        service.matchExistingForNewProject(project);
        assertThat(locked.getMunicipalProject()).isNull(); verifyNoInteractions(projects);
    }
    @Test void absentCoordinatesAreNotAutomaticallyMatched() {
        Complaint incoming = issue(1,28.63,77.27); incoming.setLatitude(null); service.matchNew(incoming);
        verifyNoInteractions(wards, projects, complaints);
    }
}
