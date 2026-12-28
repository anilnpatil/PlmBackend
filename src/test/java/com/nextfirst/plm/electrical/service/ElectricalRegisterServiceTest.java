package com.nextfirst.plm.electrical.service;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.test.util.ReflectionTestUtils;

import com.nextfirst.plm.auth.service.AuthAuditService;
import com.nextfirst.plm.auth.service.AuthorizationService;
import com.nextfirst.plm.electrical.dto.ElectricalAssemblyRequest;
import com.nextfirst.plm.electrical.dto.ElectricalPartRequest;
import com.nextfirst.plm.electrical.entity.ElectricalAssembly;
import com.nextfirst.plm.electrical.entity.ElectricalModeOfPurchase;
import com.nextfirst.plm.electrical.entity.ElectricalPart;
import com.nextfirst.plm.electrical.entity.ElectricalPartStatus;
import com.nextfirst.plm.electrical.repository.ElectricalAssemblyRepository;
import com.nextfirst.plm.electrical.repository.ElectricalPartRepository;
import com.nextfirst.plm.electrical.repository.ElectricalStockItemRepository;
import com.nextfirst.plm.project.entity.Projects;
import com.nextfirst.plm.project.repository.ProjectRepository;

class ElectricalRegisterServiceTest {
    private final ElectricalAssemblyRepository assemblyRepository = mock(ElectricalAssemblyRepository.class);
    private final ElectricalPartRepository partRepository = mock(ElectricalPartRepository.class);
    private final ProjectRepository projectRepository = mock(ProjectRepository.class);
    private final AuthorizationService authorizationService = mock(AuthorizationService.class);
    private final AuthAuditService auditService = mock(AuthAuditService.class);
    private final ElectricalStockItemRepository stockRepository = mock(ElectricalStockItemRepository.class);
    private final ElectricalRegisterService service = new ElectricalRegisterService(
            assemblyRepository, partRepository, projectRepository, authorizationService, auditService,
            stockRepository);

    private Projects project;
    private Authentication authentication;

    @BeforeEach
    void setUp() {
        project = new Projects();
        ReflectionTestUtils.setField(project, "id", 1L);
        authentication = UsernamePasswordAuthenticationToken.authenticated(
                "electrical@example.com", "token", java.util.List.of());
        when(projectRepository.findById(1L)).thenReturn(Optional.of(project));
    }

    @Test
    void createsElectricalMainAssemblyInItsOwnRepository() {
        when(assemblyRepository.save(any(ElectricalAssembly.class))).thenAnswer(invocation -> {
            ElectricalAssembly assembly = invocation.getArgument(0);
            ReflectionTestUtils.setField(assembly, "id", 12L);
            return assembly;
        });

        service.createAssembly(1L,
                new ElectricalAssemblyRequest(null, "EA-01", "Control cabinet", "Main panel"),
                authentication);

        verify(assemblyRepository).save(any(ElectricalAssembly.class));
        verify(auditService).record(
                "ELECTRICAL_ASSEMBLY_CREATED", "ELECTRICAL_ASSEMBLY", 12L, "EA-01");
    }

    @Test
    void rejectsDuplicateMainAssemblyNumber() {
        when(assemblyRepository.existsByProjectIdAndParentAssemblyIsNullAndAssemblyNumberIgnoreCase(1L, "EA-01"))
                .thenReturn(true);

        assertThrows(IllegalArgumentException.class, () -> service.createAssembly(
                1L, new ElectricalAssemblyRequest(null, "EA-01", "Duplicate", ""), authentication));

        verify(assemblyRepository, never()).save(any(ElectricalAssembly.class));
    }

    @Test
    void rejectsNestedSubassemblies() {
        ElectricalAssembly parent = new ElectricalAssembly();
        ElectricalAssembly grandparent = new ElectricalAssembly();
        parent.setProject(project);
        parent.setParentAssembly(grandparent);
        ReflectionTestUtils.setField(parent, "id", 10L);
        when(assemblyRepository.findByIdAndProjectId(10L, 1L)).thenReturn(Optional.of(parent));

        assertThrows(IllegalArgumentException.class, () -> service.createAssembly(
                1L, new ElectricalAssemblyRequest(10L, "EA-01.1.1", "Too deep", ""), authentication));

        verify(assemblyRepository, never()).save(any(ElectricalAssembly.class));
    }

    @Test
    void createsElectricalPartWithFileAndWorkflowFields() {
        ElectricalAssembly assembly = new ElectricalAssembly();
        assembly.setProject(project);
        ReflectionTestUtils.setField(assembly, "id", 10L);
        when(assemblyRepository.findByIdAndProjectId(10L, 1L)).thenReturn(Optional.of(assembly));
        when(partRepository.save(any(ElectricalPart.class))).thenAnswer(invocation -> {
            ElectricalPart part = invocation.getArgument(0);
            ReflectionTestUtils.setField(part, "id", 21L);
            return part;
        });
        ElectricalPartRequest request = new ElectricalPartRequest(
                10L,
                "EL-21",
                "Pressure sensor",
                new BigDecimal("2.000"),
                "Panel input",
                "Acme",
                "C:\\Projects\\Electrical\\EL-21_Pressure sensor.pdf",
                LocalDate.of(2026, 11, 26),
                null,
                ElectricalModeOfPurchase.MANUFACTURE,
                ElectricalPartStatus.IN_PROGRESS);

        var response = service.createPart(1L, request, authentication);

        ArgumentCaptor<ElectricalPart> captor = ArgumentCaptor.forClass(ElectricalPart.class);
        verify(partRepository).save(captor.capture());
        ElectricalPart saved = captor.getValue();
        assertEquals(request.filePath(), saved.getFilePath());
        assertEquals(request.make(), saved.getMake());
        assertEquals(request.modeOfPurchase(), saved.getModeOfPurchase());
        assertEquals(request.partStatus(), saved.getPartStatus());
        assertEquals(request.startDate(), saved.getStartDate());
        assertEquals(request.filePath(), response.filePath());
        assertEquals(21L, response.id());
    }

    @Test
    void nonAdminCannotUpdateReadyToPurchaseElectricalPart() {
        ElectricalPart part = readyElectricalPart(21L, 10L);
        when(partRepository.findByIdAndAssemblyProjectId(21L, 1L)).thenReturn(Optional.of(part));
        when(authorizationService.isSystemAdmin(authentication)).thenReturn(false);

        assertThrows(AccessDeniedException.class, () -> service.updatePart(
                1L, 21L, electricalPartRequest(10L), authentication));

        verify(partRepository, never()).save(any(ElectricalPart.class));
    }

    @Test
    void nonAdminCannotDeleteReadyToPurchaseElectricalPart() {
        ElectricalPart part = readyElectricalPart(21L, 10L);
        when(partRepository.findByIdAndAssemblyProjectId(21L, 1L)).thenReturn(Optional.of(part));
        when(authorizationService.isSystemAdmin(authentication)).thenReturn(false);

        assertThrows(AccessDeniedException.class, () -> service.deletePart(1L, 21L, authentication));

        verify(partRepository, never()).delete(any(ElectricalPart.class));
    }

    @Test
    void nonAdminCannotDeleteAssemblyContainingReadyToPurchasePart() {
        ElectricalAssembly assembly = new ElectricalAssembly();
        assembly.setProject(project);
        assembly.setAssemblyNumber("EA-01");
        ReflectionTestUtils.setField(assembly, "id", 10L);
        when(assemblyRepository.findByIdAndProjectId(10L, 1L)).thenReturn(Optional.of(assembly));
        when(partRepository.findByAssemblyIdOrderByPartNumber(10L))
                .thenReturn(List.of(readyElectricalPart(21L, 10L)));
        when(authorizationService.isSystemAdmin(authentication)).thenReturn(false);

        assertThrows(AccessDeniedException.class, () -> service.deleteAssembly(1L, 10L, authentication));

        verify(assemblyRepository, never()).delete(any(ElectricalAssembly.class));
    }

    private ElectricalPart readyElectricalPart(Long partId, Long assemblyId) {
        ElectricalAssembly assembly = new ElectricalAssembly();
        assembly.setProject(project);
        ReflectionTestUtils.setField(assembly, "id", assemblyId);
        ElectricalPart part = new ElectricalPart();
        ReflectionTestUtils.setField(part, "id", partId);
        part.setAssembly(assembly);
        part.setPartNumber("EL-" + partId);
        part.setPartName("Electrical part");
        part.setQuantity(BigDecimal.ONE);
        part.setPartStatus(ElectricalPartStatus.READY_TO_PURCHASE);
        return part;
    }

    private ElectricalPartRequest electricalPartRequest(Long assemblyId) {
        return new ElectricalPartRequest(
                assemblyId,
                "EL-21",
                "Pressure sensor",
                BigDecimal.ONE,
                "",
                "",
                "",
                LocalDate.of(2026, 11, 26),
                null,
                ElectricalModeOfPurchase.PURCHASE,
                ElectricalPartStatus.READY_TO_PURCHASE);
    }
}
