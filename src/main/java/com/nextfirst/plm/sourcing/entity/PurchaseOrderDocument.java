package com.nextfirst.plm.sourcing.entity;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import com.nextfirst.plm.project.entity.Projects;
import com.nextfirst.plm.supplier.entity.Supplier;

import jakarta.persistence.CascadeType;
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
import jakarta.persistence.OneToMany;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

@Entity
@Table(name = "purchase_order_documents")
public class PurchaseOrderDocument {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "po_number", nullable = false, unique = true, length = 30)
    private String poNumber;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "project_id", nullable = false)
    private Projects project;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "supplier_id")
    private Supplier supplier;

    @Column(name = "supplier_gstin", length = 30)
    private String supplierGstin;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private PurchaseOrderDiscipline discipline;

    @Enumerated(EnumType.STRING)
    @Column(name = "workflow_type", nullable = false, length = 20)
    private PurchaseOrderFlow workflowType = PurchaseOrderFlow.PURCHASE;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private PurchaseOrderDocumentStatus status = PurchaseOrderDocumentStatus.DRAFT;

    @Column(name = "order_date", nullable = false)
    private LocalDate orderDate;

    @Column(name = "quotation_reference", length = 500)
    private String quotationReference;

    @Column(name = "payment_terms", length = 500)
    private String paymentTerms;

    @Column(name = "dispatch_through", length = 200)
    private String dispatchThrough;

    @Column(name = "delivery_terms", length = 500)
    private String deliveryTerms;

    @Column(name = "due_date")
    private LocalDate dueDate;

    @Column(name = "unit_of_measure", nullable = false, length = 20)
    private String unitOfMeasure = "NOS";

    @Column(name = "terms_and_conditions", columnDefinition = "text")
    private String termsAndConditions;

    @Column(name = "invoice_to", nullable = false, columnDefinition = "text")
    private String invoiceTo;

    @Column(name = "dispatch_to", nullable = false, columnDefinition = "text")
    private String dispatchTo;

    @Column(name = "total_amount", nullable = false, precision = 14, scale = 2)
    private BigDecimal totalAmount;

    @Column(name = "file_name", nullable = false)
    private String fileName;

    @Column(name = "storage_path", nullable = false, length = 2048)
    private String storagePath;

    @Column(name = "created_by", nullable = false, length = 254)
    private String createdBy;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "released_at")
    private Instant releasedAt;

    @OneToMany(mappedBy = "purchaseOrder", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<PurchaseOrderDocumentLine> lines = new ArrayList<>();

    @PrePersist
    void onCreate() {
        if (createdAt == null) {
            createdAt = Instant.now();
        }
    }

    public void addLine(PurchaseOrderDocumentLine line) {
        lines.add(line);
        line.setPurchaseOrder(this);
    }

    public Long getId() { return id; }
    public String getPoNumber() { return poNumber; }
    public void setPoNumber(String poNumber) { this.poNumber = poNumber; }
    public Projects getProject() { return project; }
    public void setProject(Projects project) { this.project = project; }
    public Supplier getSupplier() { return supplier; }
    public void setSupplier(Supplier supplier) { this.supplier = supplier; }
    public String getSupplierGstin() { return supplierGstin; }
    public void setSupplierGstin(String supplierGstin) { this.supplierGstin = supplierGstin; }
    public PurchaseOrderDiscipline getDiscipline() { return discipline; }
    public void setDiscipline(PurchaseOrderDiscipline discipline) { this.discipline = discipline; }
    public PurchaseOrderFlow getWorkflowType() { return workflowType; }
    public void setWorkflowType(PurchaseOrderFlow workflowType) { this.workflowType = workflowType; }
    public PurchaseOrderDocumentStatus getStatus() { return status; }
    public void setStatus(PurchaseOrderDocumentStatus status) { this.status = status; }
    public LocalDate getOrderDate() { return orderDate; }
    public void setOrderDate(LocalDate orderDate) { this.orderDate = orderDate; }
    public String getQuotationReference() { return quotationReference; }
    public void setQuotationReference(String quotationReference) { this.quotationReference = quotationReference; }
    public String getPaymentTerms() { return paymentTerms; }
    public void setPaymentTerms(String paymentTerms) { this.paymentTerms = paymentTerms; }
    public String getDispatchThrough() { return dispatchThrough; }
    public void setDispatchThrough(String dispatchThrough) { this.dispatchThrough = dispatchThrough; }
    public String getDeliveryTerms() { return deliveryTerms; }
    public void setDeliveryTerms(String deliveryTerms) { this.deliveryTerms = deliveryTerms; }
    public LocalDate getDueDate() { return dueDate; }
    public void setDueDate(LocalDate dueDate) { this.dueDate = dueDate; }
    public String getUnitOfMeasure() { return unitOfMeasure; }
    public void setUnitOfMeasure(String unitOfMeasure) { this.unitOfMeasure = unitOfMeasure; }
    public String getTermsAndConditions() { return termsAndConditions; }
    public void setTermsAndConditions(String termsAndConditions) { this.termsAndConditions = termsAndConditions; }
    public String getInvoiceTo() { return invoiceTo; }
    public void setInvoiceTo(String invoiceTo) { this.invoiceTo = invoiceTo; }
    public String getDispatchTo() { return dispatchTo; }
    public void setDispatchTo(String dispatchTo) { this.dispatchTo = dispatchTo; }
    public BigDecimal getTotalAmount() { return totalAmount; }
    public void setTotalAmount(BigDecimal totalAmount) { this.totalAmount = totalAmount; }
    public String getFileName() { return fileName; }
    public void setFileName(String fileName) { this.fileName = fileName; }
    public String getStoragePath() { return storagePath; }
    public void setStoragePath(String storagePath) { this.storagePath = storagePath; }
    public String getCreatedBy() { return createdBy; }
    public void setCreatedBy(String createdBy) { this.createdBy = createdBy; }
    public Instant getCreatedAt() { return createdAt; }
    public Instant getReleasedAt() { return releasedAt; }
    public void setReleasedAt(Instant releasedAt) { this.releasedAt = releasedAt; }
    public List<PurchaseOrderDocumentLine> getLines() { return lines; }
}
