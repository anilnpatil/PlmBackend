package com.nextfirst.plm.electrical.entity;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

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
@Table(name = "electrical_parts")
public class ElectricalPart {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "assembly_id", nullable = false)
    @OnDelete(action = OnDeleteAction.CASCADE)
    private ElectricalAssembly assembly;

    @Column(name = "part_number", nullable = false, length = 50)
    private String partNumber;

    @Column(name = "part_name", nullable = false, length = 120)
    private String partName;

    @Column(nullable = false, precision = 12, scale = 3)
    private BigDecimal quantity;

    @Column(length = 2000)
    private String description;

    @Column(length = 100)
    private String make;

    @Enumerated(EnumType.STRING)
    @Column(name = "mode_of_purchase", length = 20)
    private ElectricalModeOfPurchase modeOfPurchase = ElectricalModeOfPurchase.PURCHASE;

    @Enumerated(EnumType.STRING)
    @Column(name = "part_status", length = 30)
    private ElectricalPartStatus partStatus = ElectricalPartStatus.NOT_STARTED;

    @Column(name = "created_by", nullable = false, length = 254)
    private String createdBy;

    @Column(name = "file_path", length = 2048)
    private String filePath;

    @Column(name = "start_date")
    private LocalDate startDate;

    @Column(name = "completed_date")
    private LocalDate completedDate;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Version
    @Column(nullable = false)
    private Long version = 0L;

    @PrePersist
    void onCreate() {
        createdAt = Instant.now();
    }

    public Long getId() { return id; }
    public ElectricalAssembly getAssembly() { return assembly; }
    public void setAssembly(ElectricalAssembly assembly) { this.assembly = assembly; }
    public String getPartNumber() { return partNumber; }
    public void setPartNumber(String partNumber) { this.partNumber = partNumber; }
    public String getPartName() { return partName; }
    public void setPartName(String partName) { this.partName = partName; }
    public BigDecimal getQuantity() { return quantity; }
    public void setQuantity(BigDecimal quantity) { this.quantity = quantity; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public String getMake() { return make; }
    public void setMake(String make) { this.make = make; }
    public ElectricalModeOfPurchase getModeOfPurchase() { return modeOfPurchase; }
    public void setModeOfPurchase(ElectricalModeOfPurchase modeOfPurchase) { this.modeOfPurchase = modeOfPurchase; }
    public ElectricalPartStatus getPartStatus() { return partStatus; }
    public void setPartStatus(ElectricalPartStatus partStatus) { this.partStatus = partStatus; }
    public String getCreatedBy() { return createdBy; }
    public void setCreatedBy(String createdBy) { this.createdBy = createdBy; }
    public String getFilePath() { return filePath; }
    public void setFilePath(String filePath) { this.filePath = filePath; }
    public LocalDate getStartDate() { return startDate; }
    public void setStartDate(LocalDate startDate) { this.startDate = startDate; }
    public LocalDate getCompletedDate() { return completedDate; }
    public void setCompletedDate(LocalDate completedDate) { this.completedDate = completedDate; }
    public Instant getCreatedAt() { return createdAt; }
    public Long getVersion() { return version; }
}
