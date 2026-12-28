package com.nextfirst.plm.sourcing.service;

import java.io.IOException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.parameters.P;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.nextfirst.plm.auth.service.AuthAuditService;
import com.nextfirst.plm.auth.service.AuthorizationService;
import com.nextfirst.plm.design.entity.DesignParts;
import com.nextfirst.plm.design.entity.ModeOfPurchase;
import com.nextfirst.plm.design.entity.PartStatus;
import com.nextfirst.plm.design.exception.DesignResourceNotFoundException;
import com.nextfirst.plm.design.repository.DesignPartsRepository;
import com.nextfirst.plm.electrical.entity.ElectricalModeOfPurchase;
import com.nextfirst.plm.electrical.entity.ElectricalPart;
import com.nextfirst.plm.electrical.entity.ElectricalPartStatus;
import com.nextfirst.plm.electrical.entity.ElectricalProcurementWorkflow;
import com.nextfirst.plm.electrical.repository.ElectricalPartRepository;
import com.nextfirst.plm.electrical.repository.ElectricalProcurementWorkflowRepository;
import com.nextfirst.plm.project.entity.Projects;
import com.nextfirst.plm.project.exception.ProjectNotFoundException;
import com.nextfirst.plm.project.repository.ProjectRepository;
import com.nextfirst.plm.sourcing.dto.PurchaseOrderCreateRequest;
import com.nextfirst.plm.sourcing.dto.PurchaseOrderDocumentResponse;
import com.nextfirst.plm.sourcing.entity.ManufacturingComponentWorkflow;
import com.nextfirst.plm.sourcing.entity.PurchaseComponentWorkflow;
import com.nextfirst.plm.sourcing.entity.PurchaseOrderDiscipline;
import com.nextfirst.plm.sourcing.entity.PurchaseOrderDocument;
import com.nextfirst.plm.sourcing.entity.PurchaseOrderDocumentLine;
import com.nextfirst.plm.sourcing.entity.PurchaseOrderDocumentStatus;
import com.nextfirst.plm.sourcing.entity.PurchaseOrderFlow;
import com.nextfirst.plm.sourcing.entity.PurchaseOrderStatus;
import com.nextfirst.plm.sourcing.entity.QuotationStatus;
import com.nextfirst.plm.sourcing.entity.AvailabilityStatus;
import com.nextfirst.plm.sourcing.repository.ProjectStockItemRepository;
import com.nextfirst.plm.sourcing.repository.ManufacturingComponentWorkflowRepository;
import com.nextfirst.plm.sourcing.repository.PurchaseComponentWorkflowRepository;
import com.nextfirst.plm.sourcing.repository.PurchaseOrderDocumentLineRepository;
import com.nextfirst.plm.sourcing.repository.PurchaseOrderDocumentRepository;
import com.nextfirst.plm.supplier.entity.Supplier;
import com.nextfirst.plm.electrical.repository.ElectricalStockItemRepository;

@Service
public class PurchaseOrderService {
    private final ProjectRepository projectRepository;
    private final DesignPartsRepository designPartsRepository;
    private final PurchaseComponentWorkflowRepository purchaseWorkflowRepository;
    private final ManufacturingComponentWorkflowRepository manufacturingWorkflowRepository;
    private final ElectricalPartRepository electricalPartRepository;
    private final ElectricalProcurementWorkflowRepository electricalWorkflowRepository;
    private final PurchaseOrderDocumentRepository documentRepository;
    private final PurchaseOrderDocumentLineRepository lineRepository;
    private final ProjectStockItemRepository projectStockItemRepository;
    private final ElectricalStockItemRepository electricalStockItemRepository;
    private final PurchaseOrderPdfGenerator pdfGenerator;
    private final AuthAuditService auditService;
    private final AuthorizationService authorizationService;
    private final Path storageRoot;

    public PurchaseOrderService(
            ProjectRepository projectRepository,
            DesignPartsRepository designPartsRepository,
            PurchaseComponentWorkflowRepository purchaseWorkflowRepository,
            ManufacturingComponentWorkflowRepository manufacturingWorkflowRepository,
            ElectricalPartRepository electricalPartRepository,
            ElectricalProcurementWorkflowRepository electricalWorkflowRepository,
            PurchaseOrderDocumentRepository documentRepository,
            PurchaseOrderDocumentLineRepository lineRepository,
            ProjectStockItemRepository projectStockItemRepository,
            ElectricalStockItemRepository electricalStockItemRepository,
            PurchaseOrderPdfGenerator pdfGenerator,
            AuthAuditService auditService,
            AuthorizationService authorizationService,
            @Value("${plm.documents.storage-root:${user.home}/.nextfirst/documents}") String storageRoot) {
        this.projectRepository = projectRepository;
        this.designPartsRepository = designPartsRepository;
        this.purchaseWorkflowRepository = purchaseWorkflowRepository;
        this.manufacturingWorkflowRepository = manufacturingWorkflowRepository;
        this.electricalPartRepository = electricalPartRepository;
        this.electricalWorkflowRepository = electricalWorkflowRepository;
        this.documentRepository = documentRepository;
        this.lineRepository = lineRepository;
        this.projectStockItemRepository = projectStockItemRepository;
        this.electricalStockItemRepository = electricalStockItemRepository;
        this.pdfGenerator = pdfGenerator;
        this.auditService = auditService;
        this.authorizationService = authorizationService;
        this.storageRoot = Path.of(storageRoot).toAbsolutePath().normalize();
    }

    @Transactional
    public List<PurchaseOrderDocumentResponse> createDrafts(
            @P("projectId") Long projectId,
            PurchaseOrderDiscipline discipline,
            PurchaseOrderFlow workflowType,
            PurchaseOrderCreateRequest request,
            Authentication authentication) {
        requirePermission(projectId, discipline, workflowType, true, authentication);
        Projects project = projectRepository.findById(projectId)
                .orElseThrow(() -> new ProjectNotFoundException(projectId));
        if (request.componentIds().size() != Set.copyOf(request.componentIds()).size()) {
            throw new IllegalArgumentException("Select each component only once.");
        }

        List<PurchaseOrderDocumentLine> selectedLines = request.componentIds().stream()
                .map(componentId -> loadEligibleLine(project, discipline, workflowType, componentId))
                .toList();
        Map<Long, List<PurchaseOrderDocumentLine>> bySupplier = selectedLines.stream()
                .collect(Collectors.groupingBy(
                        line -> selectedSupplierId(discipline, workflowType, line.getComponentId()),
                        LinkedHashMap::new,
                        Collectors.toList()));

        List<PurchaseOrderDocumentResponse> created = new ArrayList<>();
        for (Map.Entry<Long, List<PurchaseOrderDocumentLine>> supplierGroup : bySupplier.entrySet()) {
            Supplier supplier = supplierFor(
                    discipline, workflowType, supplierGroup.getKey(), supplierGroup.getValue().get(0));
            PurchaseOrderDocument document = createDocument(
                    project, discipline, workflowType, supplier, supplierGroup.getValue(),
                    request, authentication.getName());
            created.add(PurchaseOrderDocumentResponse.from(document));
        }
        return created;
    }

    @Transactional(readOnly = true)
    public List<PurchaseOrderDocumentResponse> list(
            @P("projectId") Long projectId,
            PurchaseOrderDiscipline discipline,
            PurchaseOrderFlow workflowType,
            Authentication authentication) {
        requirePermission(projectId, discipline, workflowType, false, authentication);
        requireProject(projectId);
        return documentRepository.findByProjectIdAndDisciplineAndWorkflowTypeOrderByCreatedAtDesc(
                        projectId, discipline, workflowType).stream()
                .map(PurchaseOrderDocumentResponse::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public byte[] pdf(
            @P("projectId") Long projectId,
            Long documentId,
            PurchaseOrderDiscipline discipline,
            PurchaseOrderFlow workflowType,
            Authentication authentication) {
        requirePermission(projectId, discipline, workflowType, false, authentication);
        PurchaseOrderDocument document = findDocument(projectId, documentId, discipline, workflowType);
        Path file = resolveStoredFile(document.getStoragePath());
        try {
            return Files.readAllBytes(file);
        } catch (IOException exception) {
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR,
                    "Unable to read the saved purchase order document.", exception);
        }
    }

    @Transactional
    public PurchaseOrderDocumentResponse release(
            @P("projectId") Long projectId,
            Long documentId,
            PurchaseOrderDiscipline discipline,
            PurchaseOrderFlow workflowType,
            Authentication authentication) {
        requirePermission(projectId, discipline, workflowType, true, authentication);
        PurchaseOrderDocument document = findDocument(projectId, documentId, discipline, workflowType);
        if (document.getStatus() != PurchaseOrderDocumentStatus.DRAFT) {
            throw new IllegalArgumentException("This purchase order has already been released.");
        }
        LocalDate releaseDate = LocalDate.now();
        for (PurchaseOrderDocumentLine line : lineRepository.findByPurchaseOrderIdOrderById(documentId)) {
            requireNoPendingStoreCheck(discipline, workflowType, line.getComponentId());
            if (discipline == PurchaseOrderDiscipline.MECHANICAL) {
                if (workflowType == PurchaseOrderFlow.PURCHASE) {
                    PurchaseComponentWorkflow workflow = purchaseWorkflowRepository
                            .findByDesignPartId(line.getComponentId())
                            .orElseThrow(() -> new IllegalArgumentException(
                                    "A selected component no longer has a purchase workflow."));
                    validateReleaseWorkflow(workflow.getSupplier(), workflow.getQuotationStatus(),
                            workflow.getQuotationNumber(), workflow.getQuotationPrice(),
                            workflow.getNegotiationPrice(),
                            document.getSupplier(), line.getPartNumber());
                    workflow.setPurchaseOrderStatus(PurchaseOrderStatus.RELEASED);
                    workflow.setPurchaseOrderReleasedDate(releaseDate);
                    purchaseWorkflowRepository.save(workflow);
                } else {
                    ManufacturingComponentWorkflow workflow = manufacturingWorkflowRepository
                            .findByDesignPartId(line.getComponentId())
                            .orElseThrow(() -> new IllegalArgumentException(
                                    "A selected component no longer has a manufacturing workflow."));
                    validateReleaseWorkflow(workflow.getSupplier(), workflow.getQuotationStatus(),
                            workflow.getQuotationNumber(), workflow.getQuotationPrice(),
                            workflow.getNegotiationPrice(),
                            document.getSupplier(), line.getPartNumber());
                    workflow.setPurchaseOrderStatus(PurchaseOrderStatus.RELEASED);
                    workflow.setPurchaseOrderReleasedDate(releaseDate);
                    manufacturingWorkflowRepository.save(workflow);
                }
            } else {
                ElectricalProcurementWorkflow workflow = electricalWorkflowRepository
                        .findByElectricalPartIdAndWorkflowType(line.getComponentId(), electricalWorkflowType(workflowType))
                        .orElseThrow(() -> new IllegalArgumentException(
                                "A selected electrical component no longer has a " +
                                        workflowType.name().toLowerCase(Locale.ROOT) + " workflow."));
                validateReleaseWorkflow(workflow.getSupplier(), workflow.getQuotationStatus(),
                        workflow.getQuotationNumber(), workflow.getQuotationPrice(), workflow.getNegotiationPrice(),
                        document.getSupplier(), line.getPartNumber());
                workflow.setPurchaseOrderStatus(PurchaseOrderStatus.RELEASED);
                workflow.setPurchaseOrderReleasedDate(releaseDate);
                electricalWorkflowRepository.save(workflow);
            }
        }
        document.setStatus(PurchaseOrderDocumentStatus.RELEASED);
        document.setReleasedAt(Instant.now());
        document = documentRepository.save(document);
        auditService.record("PURCHASE_ORDER_RELEASED", "PURCHASE_ORDER_DOCUMENT",
                document.getId(), document.getPoNumber() + " (" + workflowType + ") by " + authentication.getName());
        return PurchaseOrderDocumentResponse.from(document);
    }

    @Transactional
    public PurchaseOrderDocumentResponse refresh(
            @P("projectId") Long projectId,
            Long documentId,
            PurchaseOrderDiscipline discipline,
            PurchaseOrderFlow workflowType,
            Authentication authentication) {
        requirePermission(projectId, discipline, workflowType, true, authentication);
        PurchaseOrderDocument document = findDocument(projectId, documentId, discipline, workflowType);
        BigDecimal total = BigDecimal.ZERO;
        for (PurchaseOrderDocumentLine line : lineRepository.findByPurchaseOrderIdOrderById(documentId)) {
            BigDecimal quantity;
            BigDecimal unitPrice;
            if (discipline == PurchaseOrderDiscipline.MECHANICAL) {
                DesignParts part = designPartsRepository.findById(line.getComponentId())
                        .orElseThrow(() -> new IllegalArgumentException("A PO component no longer exists."));
                quantity = part.getQuantity();
                if (workflowType == PurchaseOrderFlow.PURCHASE) {
                    PurchaseComponentWorkflow workflow = purchaseWorkflowRepository
                            .findByDesignPartId(line.getComponentId())
                            .orElseThrow(() -> new IllegalArgumentException("A selected component no longer has a purchase workflow."));
                    unitPrice = workflow.getNegotiationPrice();
                } else {
                    ManufacturingComponentWorkflow workflow = manufacturingWorkflowRepository
                            .findByDesignPartId(line.getComponentId())
                            .orElseThrow(() -> new IllegalArgumentException("A selected component no longer has a manufacturing workflow."));
                    unitPrice = workflow.getNegotiationPrice();
                }
            } else {
                ElectricalPart part = electricalPartRepository.findById(line.getComponentId())
                        .orElseThrow(() -> new IllegalArgumentException("A PO component no longer exists."));
                ElectricalProcurementWorkflow workflow = electricalWorkflowRepository
                        .findByElectricalPartIdAndWorkflowType(line.getComponentId(), electricalWorkflowType(workflowType))
                        .orElseThrow(() -> new IllegalArgumentException("A selected component no longer has a workflow."));
                quantity = part.getQuantity();
                unitPrice = workflow.getNegotiationPrice();
            }
            if (quantity == null || unitPrice == null) {
                throw new IllegalArgumentException("Quantity and negotiated unit price are required to update the PO.");
            }
            line.setQuantity(quantity);
            line.setUnitPrice(unitPrice);
            line.setAmount(quantity.multiply(unitPrice).setScale(2, RoundingMode.HALF_UP));
            total = total.add(line.getAmount());
        }
        document.setTotalAmount(total.setScale(2, RoundingMode.HALF_UP));
        document = documentRepository.saveAndFlush(document);

        byte[] pdf = pdfGenerator.generate(document);
        persistPdf(resolveStoredFile(document.getStoragePath()), pdf);
        auditService.record("PURCHASE_ORDER_UPDATED", "PURCHASE_ORDER_DOCUMENT",
                document.getId(), document.getPoNumber() + " (" + workflowType + ") by " + authentication.getName());
        return PurchaseOrderDocumentResponse.from(document);
    }

    @Transactional
    public PurchaseOrderDocumentResponse updateParts(
            Long projectId,
            Long documentId,
            PurchaseOrderDiscipline discipline,
            PurchaseOrderFlow workflowType,
            List<Long> componentIds,
            Authentication authentication) {
        requirePermission(projectId, discipline, workflowType, true, authentication);
        PurchaseOrderDocument document = findDocument(projectId, documentId, discipline, workflowType);
        if (document.getStatus() != PurchaseOrderDocumentStatus.DRAFT) {
            throw new IllegalArgumentException("Released purchase orders cannot be changed.");
        }
        if (componentIds.isEmpty()) {
            throw new IllegalArgumentException("A purchase order must contain at least one part.");
        }
        if (componentIds.size() != Set.copyOf(componentIds).size()) {
            throw new IllegalArgumentException("Select each component only once.");
        }

        Projects project = projectRepository.findById(projectId)
                .orElseThrow(() -> new ProjectNotFoundException(projectId));
        Set<Long> requestedIds = Set.copyOf(componentIds);

        for (PurchaseOrderDocumentLine oldLine : List.copyOf(document.getLines())) {
            if (!requestedIds.contains(oldLine.getComponentId())) {
                clearPurchaseOrderStatus(discipline, workflowType, oldLine.getComponentId());
            }
        }

        document.getLines().clear();
        List<PurchaseOrderDocumentLine> newLines = new ArrayList<>();
        for (Long componentId : componentIds) {
            PurchaseOrderDocumentLine line = loadUpdateLine(
                    project, document.getSupplier(), discipline, workflowType, componentId);
            document.addLine(line);
            newLines.add(line);
        }
        BigDecimal total = newLines.stream()
                .map(PurchaseOrderDocumentLine::getAmount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        document.setTotalAmount(total.setScale(2, RoundingMode.HALF_UP));
        document = documentRepository.saveAndFlush(document);

        byte[] pdf = pdfGenerator.generate(document);
        persistPdf(resolveStoredFile(document.getStoragePath()), pdf);
        auditService.record("PURCHASE_ORDER_PARTS_UPDATED", "PURCHASE_ORDER_DOCUMENT",
                document.getId(), document.getPoNumber() + " (" + workflowType + ")");
        return PurchaseOrderDocumentResponse.from(document);
    }

    private PurchaseOrderDocument createDocument(
            Projects project,
            PurchaseOrderDiscipline discipline,
            PurchaseOrderFlow workflowType,
            Supplier supplier,
            List<PurchaseOrderDocumentLine> lines,
            PurchaseOrderCreateRequest request,
            String createdBy) {
        PurchaseOrderDocument document = new PurchaseOrderDocument();
        document.setProject(project);
        document.setSupplier(supplier);
        validatePurchaseOrderSupplier(supplier);
        document.setSupplierGstin(trimToNull(supplier.getGstin()));
        document.setDiscipline(discipline);
        document.setWorkflowType(workflowType);
        document.setStatus(PurchaseOrderDocumentStatus.DRAFT);
        document.setOrderDate(request.orderDate());
        document.setQuotationReference(trimToNull(request.quotationReferences().get(supplier.getId())));
        document.setPaymentTerms(trimToNull(request.paymentTerms()));
        document.setDispatchThrough(trimToNull(request.dispatchThrough()));
        document.setDeliveryTerms(trimToNull(request.deliveryTerms()));
        document.setDueDate(request.dueDate());
        document.setUnitOfMeasure(request.unitOfMeasure().trim());
        document.setTermsAndConditions(trimToNull(request.termsAndConditions()));
        document.setInvoiceTo(PurchaseOrderCompanyDetails.INVOICE_TO);
        document.setDispatchTo(PurchaseOrderCompanyDetails.DISPATCH_TO);
        document.setCreatedBy(createdBy);

        long sequence = documentRepository.nextOrderNumberSequence();
        String poNumber = "%d%04d".formatted(request.orderDate().getYear(), sequence);
        document.setPoNumber(poNumber);
        BigDecimal total = BigDecimal.ZERO;
        for (PurchaseOrderDocumentLine line : lines) {
            line.setHsnSac(trimToNull(request.hsnSacByComponent().get(line.getComponentId())));
            document.addLine(line);
            total = total.add(line.getAmount());
        }
        document.setTotalAmount(total.setScale(2, RoundingMode.HALF_UP));
        String fileName = "PO-" + poNumber + ".pdf";
        document.setFileName(fileName);
        Path outputPath = storageDirectory(project, discipline).resolve(fileName);
        document.setStoragePath(outputPath.toString());
        document = documentRepository.saveAndFlush(document);

        byte[] pdf = pdfGenerator.generate(document);
        persistPdf(outputPath, pdf);
        auditService.record("PURCHASE_ORDER_DRAFT_CREATED", "PURCHASE_ORDER_DOCUMENT",
                document.getId(), document.getPoNumber() + " (" + workflowType + ")");
        return document;
    }

    private void validatePurchaseOrderSupplier(Supplier supplier) {
        List<String> missing = new ArrayList<>();
        if (trimToNull(supplier.getAddress()) == null) {
            missing.add("address");
        }
        if (trimToNull(supplier.getPhone()) == null) {
            missing.add("phone");
        }
        if (trimToNull(supplier.getEmail()) == null) {
            missing.add("email");
        }
        if (trimToNull(supplier.getGstin()) == null) {
            missing.add("GSTIN/UIN");
        }
        if (!missing.isEmpty()) {
            throw new IllegalArgumentException("Supplier " + supplier.getName()
                    + " is missing " + String.join(", ", missing)
                    + ". Update the supplier record before creating a purchase order.");
        }
    }

    private void clearPurchaseOrderStatus(
            PurchaseOrderDiscipline discipline,
            PurchaseOrderFlow workflowType,
            Long componentId) {
        if (discipline == PurchaseOrderDiscipline.MECHANICAL) {
            if (workflowType == PurchaseOrderFlow.PURCHASE) {
                purchaseWorkflowRepository.findByDesignPartId(componentId).ifPresent(workflow -> {
                    workflow.setPurchaseOrderStatus(PurchaseOrderStatus.NOT_RELEASED);
                    workflow.setPurchaseOrderReleasedDate(null);
                    purchaseWorkflowRepository.save(workflow);
                });
            } else {
                manufacturingWorkflowRepository.findByDesignPartId(componentId).ifPresent(workflow -> {
                    workflow.setPurchaseOrderStatus(PurchaseOrderStatus.NOT_RELEASED);
                    workflow.setPurchaseOrderReleasedDate(null);
                    manufacturingWorkflowRepository.save(workflow);
                });
            }
        } else {
            electricalWorkflowRepository
                    .findByElectricalPartIdAndWorkflowType(
                            componentId, electricalWorkflowType(workflowType))
                    .ifPresent(workflow -> {
                        workflow.setPurchaseOrderStatus(PurchaseOrderStatus.NOT_RELEASED);
                        workflow.setPurchaseOrderReleasedDate(null);
                        electricalWorkflowRepository.save(workflow);
                    });
        }
    }

    private PurchaseOrderDocumentLine loadUpdateLine(
            Projects project,
            Supplier documentSupplier,
            PurchaseOrderDiscipline discipline,
            PurchaseOrderFlow workflowType,
            Long componentId) {
        if (discipline == PurchaseOrderDiscipline.MECHANICAL) {
            DesignParts part = designPartsRepository.findForUpdate(componentId, project.getId())
                    .orElseThrow(() -> new DesignResourceNotFoundException("Part", componentId));
            requireNoPendingStoreCheck(discipline, workflowType, componentId);
            ModeOfPurchase expectedMode = workflowType == PurchaseOrderFlow.PURCHASE
                    ? ModeOfPurchase.PURCHASE : ModeOfPurchase.MANUFACTURE;
            if (part.getModeOfPurchase() != expectedMode
                    || part.getPartStatus() != PartStatus.READY_TO_PURCHASE) {
                throw new IllegalArgumentException("Only mechanical parts ready for the selected workflow can be ordered.");
            }
            Supplier supplier;
            BigDecimal unitPrice;
            if (workflowType == PurchaseOrderFlow.PURCHASE) {
                PurchaseComponentWorkflow workflow = purchaseWorkflowRepository.findByDesignPartId(componentId)
                        .orElseThrow(() -> new IllegalArgumentException("Complete supplier and quotation details before updating the PO."));
                supplier = workflow.getSupplier();
                validateDraftWorkflow(supplier, workflow.getQuotationStatus(), workflow.getQuotationPrice(),
                        workflow.getQuotationNumber(), workflow.getNegotiationPrice(),
                        workflow.getPurchaseOrderStatus(), part.getPartNumber());
                unitPrice = workflow.getNegotiationPrice();
            } else {
                ManufacturingComponentWorkflow workflow = manufacturingWorkflowRepository.findByDesignPartId(componentId)
                        .orElseThrow(() -> new IllegalArgumentException("Complete supplier and quotation details before updating the PO."));
                supplier = workflow.getSupplier();
                validateDraftWorkflow(supplier, workflow.getQuotationStatus(), workflow.getQuotationPrice(),
                        workflow.getQuotationNumber(), workflow.getNegotiationPrice(),
                        workflow.getPurchaseOrderStatus(), part.getPartNumber());
                unitPrice = workflow.getNegotiationPrice();
            }
            requireSameSupplier(documentSupplier, supplier, part.getPartNumber());
            return line(discipline, componentId, part.getPartNumber(), part.getPartName(),
                    project.getProjectNumber(),
                    part.getQuantity(),
                    unitPrice);
        }

        ElectricalPart part = electricalPartRepository.findForUpdate(componentId, project.getId())
                .orElseThrow(() -> new DesignResourceNotFoundException("Electrical part", componentId));
        requireNoPendingStoreCheck(discipline, workflowType, componentId);
        ElectricalModeOfPurchase expectedMode = electricalWorkflowType(workflowType);
        if (part.getModeOfPurchase() != expectedMode
                || part.getPartStatus() != ElectricalPartStatus.READY_TO_PURCHASE) {
            throw new IllegalArgumentException("Only electrical parts ready for the selected workflow can be ordered.");
        }
        ElectricalProcurementWorkflow workflow = electricalWorkflowRepository
                .findByElectricalPartIdAndWorkflowType(componentId, expectedMode)
                .orElseThrow(() -> new IllegalArgumentException("Complete supplier and quotation details before updating the PO."));
        validateDraftWorkflow(workflow.getSupplier(), workflow.getQuotationStatus(), workflow.getQuotationPrice(),
                workflow.getQuotationNumber(), workflow.getNegotiationPrice(),
                workflow.getPurchaseOrderStatus(), part.getPartNumber());
        requireSameSupplier(documentSupplier, workflow.getSupplier(), part.getPartNumber());
        return line(discipline, componentId, part.getPartNumber(), part.getPartName(),
                project.getProjectNumber(),
                part.getQuantity(),
                workflow.getNegotiationPrice());
    }

    private void requireSameSupplier(Supplier expected, Supplier actual, String partNumber) {
        if (expected == null || actual == null || !expected.getId().equals(actual.getId())) {
            throw new IllegalArgumentException(
                    partNumber + " has a different supplier and cannot be added to this purchase order.");
        }
    }

    private PurchaseOrderDocumentLine loadEligibleLine(
            Projects project, PurchaseOrderDiscipline discipline, PurchaseOrderFlow workflowType, Long componentId) {
        if (lineRepository.existsByComponentTypeAndComponentId(discipline.name(), componentId)) {
            throw new IllegalArgumentException("A selected component is already part of a saved purchase order.");
        }
        if (discipline == PurchaseOrderDiscipline.MECHANICAL) {
            DesignParts part = designPartsRepository.findForUpdate(componentId, project.getId())
                    .orElseThrow(() -> new DesignResourceNotFoundException("Part", componentId));
            requireNoPendingStoreCheck(discipline, workflowType, componentId);
            ModeOfPurchase expectedMode = workflowType == PurchaseOrderFlow.PURCHASE
                    ? ModeOfPurchase.PURCHASE : ModeOfPurchase.MANUFACTURE;
            boolean correctMode = part.getModeOfPurchase() == expectedMode
                    || workflowType == PurchaseOrderFlow.PURCHASE && part.getModeOfPurchase() == null;
            if (!correctMode || part.getPartStatus() != PartStatus.READY_TO_PURCHASE) {
                throw new IllegalArgumentException("Only mechanical parts ready for the selected workflow can be ordered.");
            }
            BigDecimal unitPrice;
            if (workflowType == PurchaseOrderFlow.PURCHASE) {
                PurchaseComponentWorkflow workflow = purchaseWorkflowRepository.findByDesignPartId(componentId)
                        .orElseThrow(() -> new IllegalArgumentException(
                                "Complete supplier and quotation details before creating a purchase order."));
                validateDraftWorkflow(workflow.getSupplier(), workflow.getQuotationStatus(),
                        workflow.getQuotationPrice(), workflow.getQuotationNumber(), workflow.getNegotiationPrice(),
                        workflow.getPurchaseOrderStatus(), part.getPartNumber());
                unitPrice = workflow.getNegotiationPrice();
            } else {
                ManufacturingComponentWorkflow workflow = manufacturingWorkflowRepository
                        .findByDesignPartId(componentId)
                        .orElseThrow(() -> new IllegalArgumentException(
                                "Complete supplier and quotation details before creating a manufacturing order."));
                validateDraftWorkflow(workflow.getSupplier(), workflow.getQuotationStatus(),
                        workflow.getQuotationPrice(), workflow.getQuotationNumber(), workflow.getNegotiationPrice(),
                        workflow.getPurchaseOrderStatus(), part.getPartNumber());
                unitPrice = workflow.getNegotiationPrice();
            }
            return line(discipline, componentId, part.getPartNumber(), part.getPartName(),
                    project.getProjectNumber(),
                    part.getQuantity(),
                    unitPrice);
        }

        ElectricalPart part = electricalPartRepository.findForUpdate(componentId, project.getId())
                .orElseThrow(() -> new DesignResourceNotFoundException("Electrical part", componentId));
        requireNoPendingStoreCheck(discipline, workflowType, componentId);
        ElectricalModeOfPurchase expectedMode = electricalWorkflowType(workflowType);
        boolean correctMode = part.getModeOfPurchase() == expectedMode
                || workflowType == PurchaseOrderFlow.PURCHASE && part.getModeOfPurchase() == null;
        if (!correctMode
                || part.getPartStatus() != ElectricalPartStatus.READY_TO_PURCHASE) {
            throw new IllegalArgumentException("Only electrical parts ready for the selected workflow can be ordered.");
        }
        ElectricalProcurementWorkflow workflow = electricalWorkflowRepository
                .findByElectricalPartIdAndWorkflowType(componentId, expectedMode)
                .orElseThrow(() -> new IllegalArgumentException(
                        "Complete supplier and quotation details before creating a " +
                        workflowType.name().toLowerCase(Locale.ROOT) + " order."));
        validateDraftWorkflow(workflow.getSupplier(), workflow.getQuotationStatus(),
                workflow.getQuotationPrice(),
                workflow.getQuotationNumber(), workflow.getNegotiationPrice(),
                workflow.getPurchaseOrderStatus(), part.getPartNumber());
        return line(discipline, componentId, part.getPartNumber(), part.getPartName(),
                project.getProjectNumber(),
                part.getQuantity(),
                workflow.getNegotiationPrice());
    }

    private void requireNoPendingStoreCheck(
            PurchaseOrderDiscipline discipline, PurchaseOrderFlow workflowType, Long componentId) {
        if (workflowType != PurchaseOrderFlow.PURCHASE) {
            return;
        }
        boolean pending = discipline == PurchaseOrderDiscipline.MECHANICAL
                ? projectStockItemRepository.findByDesignPartId(componentId)
                        .map(item -> item.getAvailabilityStatus() == AvailabilityStatus.PENDING_CONFIRMATION)
                        .orElse(false)
                : electricalStockItemRepository.findByElectricalPartId(componentId)
                        .map(item -> item.getAvailabilityStatus() == AvailabilityStatus.PENDING_CONFIRMATION)
                        .orElse(false);
        if (pending) {
            throw new IllegalArgumentException(
                    "Complete or cancel the pending store check before adding the part to a purchase order.");
        }
    }

    private PurchaseOrderDocumentLine line(
            PurchaseOrderDiscipline discipline,
            Long componentId,
            String partNumber,
            String partName,
            String projectName,
            BigDecimal quantity,
            BigDecimal unitPrice) {
        PurchaseOrderDocumentLine line = new PurchaseOrderDocumentLine();
        line.setComponentType(discipline.name());
        line.setComponentId(componentId);
        line.setPartNumber(partNumber);
        line.setPartName(partName);
        line.setProjectName(projectName);
        line.setQuantity(quantity);
        line.setUnitPrice(unitPrice);
        line.setAmount(quantity.multiply(unitPrice).setScale(2, RoundingMode.HALF_UP));
        return line;
    }

    private void validateDraftWorkflow(
            Supplier supplier,
            QuotationStatus quotationStatus,
            BigDecimal quotationPrice,
            String quotationNumber,
            BigDecimal negotiatedPrice,
            PurchaseOrderStatus purchaseOrderStatus,
            String partNumber) {
        if (supplier == null || !supplier.isActive()) {
            throw new IllegalArgumentException(partNumber + " needs an active supplier before a PO can be created.");
        }
        if (quotationStatus != QuotationStatus.RECEIVED
                || quotationNumber == null || quotationNumber.isBlank()
                || !isValidPrice(quotationPrice)
                || negotiatedPrice == null || negotiatedPrice.signum() < 0) {
            throw new IllegalArgumentException(
                    partNumber + " needs a received quotation, quotation number, quotation price, and negotiated price.");
        }
        if (purchaseOrderStatus == PurchaseOrderStatus.RELEASED) {
            throw new IllegalArgumentException(partNumber + " is already on a released purchase order.");
        }
    }

    private void validateReleaseWorkflow(
            Supplier actualSupplier,
            QuotationStatus quotationStatus,
            String quotationNumber,
            BigDecimal quotationPrice,
            BigDecimal negotiatedPrice,
            Supplier expectedSupplier,
            String partNumber) {
        if (actualSupplier == null || expectedSupplier == null || !actualSupplier.isActive()
                || !actualSupplier.getId().equals(expectedSupplier.getId())) {
            throw new IllegalArgumentException(
                    partNumber + " supplier changed after the draft was saved. Create a new draft.");
        }
        if (quotationStatus != QuotationStatus.RECEIVED
                || quotationNumber == null || quotationNumber.isBlank()
                || !isValidPrice(quotationPrice)
                || negotiatedPrice == null || negotiatedPrice.signum() < 0) {
            throw new IllegalArgumentException(partNumber + " no longer has complete quotation details.");
        }
    }

    private Long selectedSupplierId(
            PurchaseOrderDiscipline discipline, PurchaseOrderFlow workflowType, Long componentId) {
        Supplier supplier;
        if (discipline == PurchaseOrderDiscipline.MECHANICAL) {
            supplier = workflowType == PurchaseOrderFlow.PURCHASE
                    ? purchaseWorkflowRepository.findByDesignPartId(componentId)
                            .map(PurchaseComponentWorkflow::getSupplier).orElse(null)
                    : manufacturingWorkflowRepository.findByDesignPartId(componentId)
                            .map(ManufacturingComponentWorkflow::getSupplier).orElse(null);
        } else {
            supplier = electricalWorkflowRepository.findByElectricalPartIdAndWorkflowType(
                    componentId, electricalWorkflowType(workflowType))
                    .map(ElectricalProcurementWorkflow::getSupplier).orElse(null);
        }
        if (supplier == null) {
            throw new IllegalArgumentException("Every selected component must have a supplier.");
        }
        return supplier.getId();
    }

    private Supplier supplierFor(
            PurchaseOrderDiscipline discipline, PurchaseOrderFlow workflowType,
            Long supplierId, PurchaseOrderDocumentLine firstLine) {
        Supplier supplier;
        if (discipline == PurchaseOrderDiscipline.MECHANICAL) {
            supplier = workflowType == PurchaseOrderFlow.PURCHASE
                    ? purchaseWorkflowRepository.findByDesignPartId(firstLine.getComponentId())
                            .map(PurchaseComponentWorkflow::getSupplier).orElse(null)
                    : manufacturingWorkflowRepository.findByDesignPartId(firstLine.getComponentId())
                            .map(ManufacturingComponentWorkflow::getSupplier).orElse(null);
        } else {
            supplier = electricalWorkflowRepository.findByElectricalPartIdAndWorkflowType(
                    firstLine.getComponentId(), electricalWorkflowType(workflowType))
                    .map(ElectricalProcurementWorkflow::getSupplier).orElse(null);
        }
        if (supplier == null || !supplier.getId().equals(supplierId)) {
            throw new IllegalArgumentException("The selected supplier changed. Reload the page and try again.");
        }
        return supplier;
    }

    private void requireProject(Long projectId) {
        projectRepository.findById(projectId).orElseThrow(() -> new ProjectNotFoundException(projectId));
    }

    private void requirePermission(
            Long projectId, PurchaseOrderDiscipline discipline, PurchaseOrderFlow workflowType,
            boolean write, Authentication authentication) {
        String permission;
        String area;
        if (discipline == PurchaseOrderDiscipline.MECHANICAL) {
            if (workflowType == PurchaseOrderFlow.PURCHASE) {
                permission = write ? "PURCHASE_COMPONENTS_UPDATE" : "PURCHASE_COMPONENTS_READ";
                area = "PURCHASE";
            } else {
                permission = write ? "MANUFACTURING_COMPONENTS_UPDATE" : "MANUFACTURING_COMPONENTS_READ";
                area = "MANUFACTURING";
            }
        } else {
            permission = workflowType == PurchaseOrderFlow.PURCHASE
                    ? (write ? "PURCHASE_COMPONENTS_UPDATE" : "PURCHASE_COMPONENTS_READ")
                    : (write ? "MANUFACTURING_COMPONENTS_UPDATE" : "MANUFACTURING_COMPONENTS_READ");
            area = workflowType == PurchaseOrderFlow.PURCHASE ? "PURCHASE" : "MANUFACTURING";
        }
        if (!authorizationService.hasProjectPermission(
                authentication, projectId, permission, area)) {
            throw new AccessDeniedException("You do not have permission to access this " +
                    workflowType.name().toLowerCase(Locale.ROOT) + " order.");
        }
    }

    private PurchaseOrderDocument findDocument(
            Long projectId, Long documentId, PurchaseOrderDiscipline discipline, PurchaseOrderFlow workflowType) {
        return documentRepository.findByIdAndProjectId(documentId, projectId)
                .filter(document -> document.getDiscipline() == discipline
                        && document.getWorkflowType() == workflowType)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND,
                        "Purchase order document not found."));
    }

    private ElectricalModeOfPurchase electricalWorkflowType(PurchaseOrderFlow workflowType) {
        return workflowType == PurchaseOrderFlow.PURCHASE
                ? ElectricalModeOfPurchase.PURCHASE : ElectricalModeOfPurchase.MANUFACTURE;
    }

    private Path storageDirectory(Projects project, PurchaseOrderDiscipline discipline) {
        String projectFolder = project.getId() + "-" + project.getProjectNumber()
                .replaceAll("[^A-Za-z0-9._-]", "_");
        Path directory = storageRoot.resolve(projectFolder).resolve(discipline.name()).normalize();
        if (!directory.startsWith(storageRoot)) {
            throw new IllegalStateException("The configured document path is invalid.");
        }
        return directory;
    }

    private void persistPdf(Path outputPath, byte[] pdf) {
        Path temporaryPath = null;
        try {
            Files.createDirectories(outputPath.getParent());
            temporaryPath = Files.createTempFile(outputPath.getParent(), "po-", ".tmp");
            Files.write(temporaryPath, pdf);
            try {
                Files.move(temporaryPath, outputPath, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException exception) {
                Files.move(temporaryPath, outputPath, StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (IOException exception) {
            if (temporaryPath != null) {
                try {
                    Files.deleteIfExists(temporaryPath);
                } catch (IOException cleanupException) {
                    exception.addSuppressed(cleanupException);
                }
            }
            throw new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR,
                    "Unable to save the purchase order PDF to the document library.", exception);
        }
    }

    private Path resolveStoredFile(String storedPath) {
        try {
            Path root = storageRoot.toRealPath();
            Path file = Path.of(storedPath).toRealPath();
            if (!file.startsWith(root) || !Files.isRegularFile(file)) {
                throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Saved purchase order file not found.");
            }
            return file;
        } catch (IOException exception) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Saved purchase order file not found.", exception);
        }
    }

    private String trimToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private boolean isValidPrice(BigDecimal price) {
        return price != null && price.signum() >= 0;
    }
}
