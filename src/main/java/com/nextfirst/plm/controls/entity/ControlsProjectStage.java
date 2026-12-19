package com.nextfirst.plm.controls.entity;

import java.time.LocalDate;

import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

import com.nextfirst.plm.project.entity.Projects;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

@Entity
@Table(name = "controls_project_stages",
        uniqueConstraints = @UniqueConstraint(name = "uk_controls_project_stage",
                columnNames = {"project_id", "stage"}))
public class ControlsProjectStage {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "project_id", nullable = false)
    @OnDelete(action = OnDeleteAction.CASCADE)
    private Projects project;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 40)
    private ControlsStage stage;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private ControlsStageStatus status = ControlsStageStatus.NOT_STARTED;

    @Column(name = "start_date")
    private LocalDate startDate;

    @Column(name = "complete_date")
    private LocalDate completeDate;

    public Long getId() { return id; }
    public Projects getProject() { return project; }
    public void setProject(Projects project) { this.project = project; }
    public ControlsStage getStage() { return stage; }
    public void setStage(ControlsStage stage) { this.stage = stage; }
    public ControlsStageStatus getStatus() { return status; }
    public void setStatus(ControlsStageStatus status) { this.status = status; }
    public LocalDate getStartDate() { return startDate; }
    public void setStartDate(LocalDate startDate) { this.startDate = startDate; }
    public LocalDate getCompleteDate() { return completeDate; }
    public void setCompleteDate(LocalDate completeDate) { this.completeDate = completeDate; }
}
