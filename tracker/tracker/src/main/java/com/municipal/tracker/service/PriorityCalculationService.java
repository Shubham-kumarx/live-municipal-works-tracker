package com.municipal.tracker.service;

import com.municipal.tracker.config.PriorityProperties;
import com.municipal.tracker.model.Complaint;
import com.municipal.tracker.model.MunicipalProject;
import com.municipal.tracker.model.ProjectPriorityLevel;
import com.municipal.tracker.model.User;
import com.municipal.tracker.repository.ComplaintRepository;
import com.municipal.tracker.repository.ProjectRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

@Service
@RequiredArgsConstructor
public class PriorityCalculationService {
    private final ProjectRepository projectRepository;
    private final ComplaintRepository complaintRepository;
    private final PriorityFactorCalculator factorCalculator;
    private final PriorityProperties properties;
    private final ProjectAccessService projectAccessService;

    @Transactional(readOnly = true)
    public Calculation calculateForActor(Long projectId, User actor) {
        Calculation calculation = calculate(projectId);
        projectAccessService.requireProjectWardAccess(actor, calculation.project());
        return calculation;
    }

    @Transactional(readOnly = true)
    public Calculation calculate(Long projectId) {
        return calculate(projectId, LocalDate.now(), LocalDateTime.now());
    }

    @Transactional(readOnly = true)
    public Calculation calculate(Long projectId, LocalDate calculationDate, LocalDateTime calculatedAt) {
        MunicipalProject project = projectRepository.findById(projectId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                        "Project not found: " + projectId));
        List<Complaint> complaints = complaintRepository.findByMunicipalProjectId(projectId);

        return calculate(project, complaints, calculationDate, calculatedAt);
    }

    public Calculation calculate(MunicipalProject project, List<Complaint> complaints,
                                 LocalDate calculationDate, LocalDateTime calculatedAt) {

        return calculateScenario(project, complaints, calculationDate, calculatedAt, null, null);
    }

    @Transactional(readOnly = true)
    public Calculation simulateForActor(Long projectId, User actor, int complaintCount, int progressPercentage) {
        if (complaintCount < 0 || complaintCount > 10000 || progressPercentage < 0 || progressPercentage > 100)
            throw new IllegalArgumentException("Complaint count must be 0–10000 and progress must be 0–100");
        MunicipalProject project = projectRepository.findById(projectId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Project not found: " + projectId));
        projectAccessService.requireProjectWardAccess(actor, project);
        List<Complaint> complaints = complaintRepository.findByMunicipalProjectId(projectId);
        return calculateScenario(project, complaints, LocalDate.now(), LocalDateTime.now(), complaintCount, progressPercentage);
    }

    private Calculation calculateScenario(MunicipalProject project, List<Complaint> complaints,
            LocalDate calculationDate, LocalDateTime calculatedAt, Integer complaintCount, Integer progress) {
        PriorityFactorCalculator.FactorResult severity = factorCalculator.severity(
                complaints.stream().map(Complaint::getFinalSeverity).toList());
        PriorityFactorCalculator.FactorResult volume = factorCalculator.complaintVolume(complaintCount == null ? complaints.stream().filter(c -> c.getDuplicateOfId() == null).count() : complaintCount);
        PriorityFactorCalculator.FactorResult impact = factorCalculator.impact(project.getImpactLevel());
        PriorityFactorCalculator.FactorResult deadline = factorCalculator.deadlineRisk(
                project.getStatus(), project.getExpectedEndDate(), calculationDate);
        PriorityFactorCalculator.FactorResult expected = factorCalculator.expectedProgress(
                project.getStatus(), project.getStartDate(), project.getExpectedEndDate(), calculationDate);
        PriorityFactorCalculator.FactorResult progressGap = factorCalculator.progressGap(
                expected, progress == null ? project.getProgressPercentage() : progress);

        List<FactorContribution> factors = List.of(
                contribution("SEVERITY", severity, properties.getSeverityWeight()),
                contribution("COMPLAINT_VOLUME", volume, properties.getComplaintVolumeWeight()),
                contribution("IMPACT", impact, properties.getImpactWeight()),
                contribution("DEADLINE_RISK", deadline, properties.getDeadlineRiskWeight()),
                contribution("PROGRESS_GAP", progressGap, properties.getProgressGapWeight())
        );
        double total = round(factors.stream().mapToDouble(FactorContribution::weightedContribution).sum());
        List<String> reasons = factors.stream()
                .map(factor -> factor.name() + ": " + factor.explanation())
                .toList();

        return new Calculation(project, total, classifyScore(total), factors, reasons, calculatedAt);
    }

    private FactorContribution contribution(String name, PriorityFactorCalculator.FactorResult result,
                                            double weight) {
        double contribution = result.available() && result.normalizedScore() != null
                ? result.normalizedScore() * weight : 0.0;
        return new FactorContribution(name, result.available(), result.rawValue(), result.normalizedScore(),
                weight, round(contribution), result.explanation());
    }

    public ProjectPriorityLevel classifyScore(double score) {
        if (score >= properties.getCriticalPriorityThreshold()) return ProjectPriorityLevel.CRITICAL;
        if (score >= properties.getHighPriorityThreshold()) return ProjectPriorityLevel.HIGH;
        if (score >= properties.getMediumPriorityThreshold()) return ProjectPriorityLevel.MEDIUM;
        return ProjectPriorityLevel.LOW;
    }

    private static double round(double value) {
        return Math.round(Math.max(0.0, Math.min(100.0, value)) * 100.0) / 100.0;
    }

    public record FactorContribution(
            String name,
            boolean available,
            String rawValue,
            Double normalizedScore,
            double weight,
            double weightedContribution,
            String explanation) {
    }

    public record Calculation(
            MunicipalProject project,
            double totalScore,
            ProjectPriorityLevel priorityLevel,
            List<FactorContribution> factors,
            List<String> reasons,
            LocalDateTime calculatedAt) {
    }
}
