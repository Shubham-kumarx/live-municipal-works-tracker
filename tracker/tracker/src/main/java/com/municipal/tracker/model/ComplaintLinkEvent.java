package com.municipal.tracker.model;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import java.time.LocalDateTime;

@Entity @Table(name = "complaint_link_events") @Getter @Setter
public class ComplaintLinkEvent {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY) private Long id;
    @ManyToOne(fetch = FetchType.LAZY, optional = false) @JoinColumn(name = "complaint_id", nullable = false) private Complaint complaint;
    @Column(nullable = false) private String action;
    private Long previousProjectId;
    private String previousProjectName;
    private Long newProjectId;
    private String newProjectName;
    private Long actorId;
    private String actorName;
    @Column(columnDefinition = "TEXT") private String reason;
    @Column(nullable = false, updatable = false) private LocalDateTime createdAt;
    @PrePersist void onCreate() { if (createdAt == null) createdAt = LocalDateTime.now(); }
}
