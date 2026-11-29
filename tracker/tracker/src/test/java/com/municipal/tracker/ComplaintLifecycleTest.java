package com.municipal.tracker;

import com.municipal.tracker.model.*;
import com.municipal.tracker.repository.*;
import com.municipal.tracker.service.*;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.server.ResponseStatusException;
import java.util.Optional;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

class ComplaintLifecycleTest {
    private final ComplaintRepository complaints = mock(ComplaintRepository.class);
    private final ComplaintUpdateRepository updates = mock(ComplaintUpdateRepository.class);
    private final ComplaintService service = new ComplaintService(complaints, mock(ComplaintImageService.class),
            mock(ProjectRepository.class), new ProjectAccessService(), updates, mock(WardRepository.class), mock(ComplaintGroupingService.class), mock(com.municipal.tracker.service.ComplaintLinkAuditService.class));

    private Complaint complaint(ComplaintStatus status) {
        Ward ward = new Ward(); ward.setId(1L);
        User citizen = new User(); citizen.setId(10L); citizen.setWard(ward); citizen.setRole(Role.CITIZEN);
        Complaint complaint = new Complaint(); complaint.setId(5L); complaint.setReportingUser(citizen); complaint.setStatus(status);
        return complaint;
    }
    private User manager() { User user = new User(); user.setId(20L); user.setRole(Role.MUNICIPAL_ADMIN); return user; }

    @Test void cannotSkipReviewOrAssignWithoutWork() {
        Complaint complaint = complaint(ComplaintStatus.SUBMITTED);
        when(complaints.findLockedById(5L)).thenReturn(Optional.of(complaint));
        when(complaints.findById(5L)).thenReturn(Optional.of(complaint));
        assertThatThrownBy(() -> service.updateStatus(5L, ComplaintStatus.WORK_ASSIGNED, "test", null, manager()))
                .isInstanceOf(ResponseStatusException.class);
        complaint.setStatus(ComplaintStatus.UNDER_REVIEW);
        assertThatThrownBy(() -> service.updateStatus(5L, ComplaintStatus.WORK_ASSIGNED, "test", null, manager()))
                .isInstanceOf(ResponseStatusException.class).hasMessageContaining("Link a work project");
        verifyNoInteractions(updates);
    }
    @Test void resolutionNeedsPhotoAndCitizenCannotUpdate() {
        Complaint complaint = complaint(ComplaintStatus.WORK_ASSIGNED);
        when(complaints.findLockedById(5L)).thenReturn(Optional.of(complaint));
        when(complaints.findById(5L)).thenReturn(Optional.of(complaint));
        assertThatThrownBy(() -> service.updateStatus(5L, ComplaintStatus.RESOLVED, "done", null, manager()))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("resolution photo");
        assertThatThrownBy(() -> service.updateStatus(5L, ComplaintStatus.RESOLVED, "done", null, complaint.getReportingUser()))
                .isInstanceOf(AccessDeniedException.class);
        verifyNoInteractions(updates);
    }
    @Test void officerCannotReadOtherIssueWard() {
        Complaint complaint = complaint(ComplaintStatus.SUBMITTED);
        Ward issueWard = new Ward(); issueWard.setId(2L); complaint.setWard(issueWard);
        when(complaints.findById(5L)).thenReturn(Optional.of(complaint));
        User officer = new User(); officer.setRole(Role.WARD_OFFICER); officer.setWard(complaint.getReportingUser().getWard());
        assertThatThrownBy(() -> service.history(5L, officer)).isInstanceOf(AccessDeniedException.class);
    }
}
