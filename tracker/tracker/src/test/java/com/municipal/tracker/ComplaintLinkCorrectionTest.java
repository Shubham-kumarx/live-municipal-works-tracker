package com.municipal.tracker;

import com.municipal.tracker.model.*;
import com.municipal.tracker.repository.*;
import com.municipal.tracker.service.*;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;
import java.util.List;
import java.util.Optional;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class ComplaintLinkCorrectionTest {
    private final ComplaintRepository complaints = mock(ComplaintRepository.class);
    private final ProjectRepository projects = mock(ProjectRepository.class);
    private final ComplaintLinkAuditService audit = mock(ComplaintLinkAuditService.class);
    private final ComplaintService service = new ComplaintService(complaints, mock(ComplaintImageService.class), projects,
            new ProjectAccessService(), mock(ComplaintUpdateRepository.class), mock(WardRepository.class),
            mock(ComplaintGroupingService.class), audit);

    @Test void correctionChangesWholeGroupAndRecordsPreviousWorkAndReason() {
        Ward ward = new Ward(); ward.setId(1L);
        User citizen = new User(); citizen.setId(1L); citizen.setWard(ward); citizen.setRole(Role.CITIZEN);
        User admin = new User(); admin.setId(2L); admin.setRole(Role.MUNICIPAL_ADMIN);
        MunicipalProject old = new MunicipalProject(); old.setId(3L); old.setWard(ward);
        MunicipalProject next = new MunicipalProject(); next.setId(4L); next.setWard(ward);
        Complaint root = new Complaint(); root.setId(10L); root.setReportingUser(citizen); root.setWard(ward); root.setMunicipalProject(old);
        Complaint member = new Complaint(); member.setId(11L); member.setDuplicateOfId(10L); member.setWard(ward); member.setMunicipalProject(old);
        when(complaints.findById(10L)).thenReturn(Optional.of(root)); when(complaints.findLockedById(10L)).thenReturn(Optional.of(root));
        when(projects.findById(4L)).thenReturn(Optional.of(next)); when(complaints.findByDuplicateOfIdOrderByIdAsc(10L)).thenReturn(List.of(member));
        service.correctProject(10L,4L,"wrong location",admin);
        assertThat(root.getMunicipalProject()).isSameAs(next); assertThat(member.getMunicipalProject()).isSameAs(next);
        verify(audit).record(root,"MANUAL_REASSIGNED",old,next,admin,"wrong location");
        assertThatThrownBy(() -> service.correctProject(10L,4L,"",admin)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.correctProject(10L,4L,"no",citizen)).isInstanceOf(AccessDeniedException.class);
    }
}
