package com.municipal.tracker;

import com.municipal.tracker.config.PriorityProperties;
import com.municipal.tracker.model.*;
import com.municipal.tracker.repository.*;
import com.municipal.tracker.service.*;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;

class DecisionSupportTest {
    @Test void simulationUsesOverridesWithoutSavingOrChangingTheProject() {
        ProjectRepository projects = mock(ProjectRepository.class); ComplaintRepository complaints = mock(ComplaintRepository.class);
        ProjectAccessService access = mock(ProjectAccessService.class); PriorityProperties props = new PriorityProperties();
        var service = new PriorityCalculationService(projects, complaints, new PriorityFactorCalculator(props), props, access);
        MunicipalProject project = new MunicipalProject(); project.setId(1L); project.setProgressPercentage(20);
        project.setStatus(ProjectStatus.IN_PROGRESS); project.setStartDate(LocalDate.now().minusDays(20)); project.setExpectedEndDate(LocalDate.now().plusDays(20));
        when(projects.findById(1L)).thenReturn(Optional.of(project)); when(complaints.findByMunicipalProjectId(1L)).thenReturn(List.of());
        User actor = new User(); actor.setRole(Role.MUNICIPAL_ADMIN);
        var actual = service.calculate(1L); var scenario = service.simulateForActor(1L, actor, 5, 80);
        assertThat(scenario.factors().get(1).rawValue()).isEqualTo("5");
        assertThat(actual.factors().get(1).rawValue()).isEqualTo("0");
        assertThat(project.getProgressPercentage()).isEqualTo(20); verify(projects, never()).save(any());
        verify(access).requireProjectWardAccess(actor, project);
        assertThatThrownBy(() -> service.simulateForActor(1L, actor, 1, 101)).isInstanceOf(IllegalArgumentException.class);
    }
    @Test void wardMedianUsesFirstResolutionAndEnforcesScope() {
        WardRepository wards = mock(WardRepository.class); ComplaintRepository complaints = mock(ComplaintRepository.class);
        ComplaintUpdateRepository updates = mock(ComplaintUpdateRepository.class);
        var service = new WardResponseComparisonService(wards, complaints, updates);
        Ward ward = new Ward(); ward.setId(1L); ward.setWardName("Demo");
        User citizen = new User(); citizen.setWard(ward);
        LocalDateTime start = LocalDateTime.of(2026, 1, 1, 0, 0);
        Complaint a = new Complaint(); a.setId(1L); a.setReportingUser(citizen); a.setCreatedAt(start); a.setStatus(ComplaintStatus.RESOLVED);
        Complaint b = new Complaint(); b.setId(2L); b.setReportingUser(citizen); b.setCreatedAt(start); b.setStatus(ComplaintStatus.RESOLVED);
        ComplaintUpdate first = new ComplaintUpdate(); first.setComplaint(a); first.setCreatedAt(start.plusDays(1));
        ComplaintUpdate again = new ComplaintUpdate(); again.setComplaint(a); again.setCreatedAt(start.plusDays(5));
        ComplaintUpdate second = new ComplaintUpdate(); second.setComplaint(b); second.setCreatedAt(start.plusDays(3));
        when(complaints.findByReportingUserWardIdOrderByCreatedAtDesc(1L)).thenReturn(List.of(a,b));
        when(updates.findByComplaintIdInAndStatusOrderByCreatedAtAsc(anyList(), eq(ComplaintStatus.RESOLVED))).thenReturn(List.of(first,second,again));
        User officer = new User(); officer.setRole(Role.WARD_OFFICER); officer.setWard(ward);
        var row = service.compare(officer).get(0);
        assertThat(row.complaintCount()).isEqualTo(2); assertThat(row.timedResolvedCount()).isEqualTo(2);
        assertThat(row.medianResolutionDays()).isEqualTo(2.0);
        User citizenActor = new User(); citizenActor.setRole(Role.CITIZEN);
        assertThatThrownBy(() -> service.compare(citizenActor)).isInstanceOf(AccessDeniedException.class);
        verify(wards, never()).findAll();
    }
}
