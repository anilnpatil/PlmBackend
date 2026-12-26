package com.nextfirst.plm.design.entity;

import java.time.Instant;

import org.hibernate.annotations.OnDelete;
import org.hibernate.annotations.OnDeleteAction;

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
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

@Entity
@Table(name = "design_part_edit_requests")
public class DesignPartEditRequest {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "design_part_id", nullable = false)
    @OnDelete(action = OnDeleteAction.CASCADE)
    private DesignParts designPart;

    @Enumerated(EnumType.STRING)
    @Column(name = "mode_of_purchase", nullable = false, length = 20)
    private ModeOfPurchase modeOfPurchase;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private DesignPartEditRequestStatus status;

    @Column(name = "requested_by", nullable = false, length = 254)
    private String requestedBy;

    @Column(name = "request_reason", nullable = false, length = 1000)
    private String reason;

    @Column(name = "requested_at", nullable = false, updatable = false)
    private Instant requestedAt;

    @Column(name = "requested_part_version", nullable = false)
    private Long requestedPartVersion;

    @Column(name = "reviewed_by", length = 254)
    private String reviewedBy;

    @Column(name = "reviewed_at")
    private Instant reviewedAt;

    @Column(name = "review_comment", length = 1000)
    private String reviewComment;

    @Column(name = "approved_part_version")
    private Long approvedPartVersion;

    @Version
    @Column(nullable = false)
    private Long version = 0L;

    @PrePersist
    void onCreate() {
        requestedAt = Instant.now();
        if (status == null) {
            status = DesignPartEditRequestStatus.PENDING;
        }
    }

    public Long getId() { return id; }
    public DesignParts getDesignPart() { return designPart; }
    public void setDesignPart(DesignParts designPart) { this.designPart = designPart; }
    public ModeOfPurchase getModeOfPurchase() { return modeOfPurchase; }
    public void setModeOfPurchase(ModeOfPurchase modeOfPurchase) { this.modeOfPurchase = modeOfPurchase; }
    public DesignPartEditRequestStatus getStatus() { return status; }
    public void setStatus(DesignPartEditRequestStatus status) { this.status = status; }
    public String getRequestedBy() { return requestedBy; }
    public void setRequestedBy(String requestedBy) { this.requestedBy = requestedBy; }
    public String getReason() { return reason; }
    public void setReason(String reason) { this.reason = reason; }
    public Instant getRequestedAt() { return requestedAt; }
    public Long getRequestedPartVersion() { return requestedPartVersion; }
    public void setRequestedPartVersion(Long requestedPartVersion) { this.requestedPartVersion = requestedPartVersion; }
    public String getReviewedBy() { return reviewedBy; }
    public void setReviewedBy(String reviewedBy) { this.reviewedBy = reviewedBy; }
    public Instant getReviewedAt() { return reviewedAt; }
    public void setReviewedAt(Instant reviewedAt) { this.reviewedAt = reviewedAt; }
    public String getReviewComment() { return reviewComment; }
    public void setReviewComment(String reviewComment) { this.reviewComment = reviewComment; }
    public Long getApprovedPartVersion() { return approvedPartVersion; }
    public void setApprovedPartVersion(Long approvedPartVersion) { this.approvedPartVersion = approvedPartVersion; }
}
