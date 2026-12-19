package com.nextfirst.plm.auth.service;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.util.ReflectionTestUtils;

import com.nextfirst.plm.auth.entity.AuthPermission;
import com.nextfirst.plm.auth.entity.AuthRole;
import com.nextfirst.plm.auth.entity.AuthUser;
import com.nextfirst.plm.auth.entity.AreaAccessLevel;
import com.nextfirst.plm.auth.entity.FunctionalArea;
import com.nextfirst.plm.auth.entity.ProjectAreaAccess;
import com.nextfirst.plm.auth.entity.ProjectAssignment;
import com.nextfirst.plm.auth.repository.AuthUserRepository;
import com.nextfirst.plm.auth.repository.ProjectAssignmentRepository;

class AuthorizationServiceTest {
    @Mock
    private AuthUserRepository userRepository;

    @Mock
    private ProjectAssignmentRepository assignmentRepository;

    private AuthorizationService authorizationService;
    private AuthUser user;
    private Authentication authentication;

    @BeforeEach
    void setUp() {
        MockitoAnnotations.openMocks(this);
        authorizationService = new AuthorizationService(userRepository, assignmentRepository);
        user = new AuthUser();
        user.setEmail("designer@example.com");
        ReflectionTestUtils.setField(user, "id", 14L);
        authentication = UsernamePasswordAuthenticationToken.authenticated(
                user.getEmail(), "token", List.of(new SimpleGrantedAuthority("PLM_USER")));
        when(userRepository.findByEmailIgnoreCase(user.getEmail())).thenReturn(Optional.of(user));
    }

    @Test
    void requiresProjectMembershipRolePermissionAndAssignedFunctionalArea() {
        AuthRole designer = roleWithPermission("DESIGNER", "DESIGN_UPDATE");
        ProjectAssignment assignment = new ProjectAssignment();
        assignment.setUser(user);
        assignment.getRoles().add(designer);
        assignment.getFunctionalAreas().add(new FunctionalArea("DESIGN", "Design"));
        when(assignmentRepository.findByProjectIdAndUserId(51L, 14L)).thenReturn(Optional.of(assignment));
        when(assignmentRepository.findByProjectIdAndUserId(52L, 14L)).thenReturn(Optional.empty());

        assertTrue(authorizationService.hasProjectPermission(authentication, 51L, "DESIGN_UPDATE", "DESIGN"));
        assertFalse(authorizationService.hasProjectPermission(authentication, 51L, "DESIGN_UPDATE", "STORE"));
        assertFalse(authorizationService.hasProjectPermission(authentication, 51L, "DESIGN_DELETE", "DESIGN"));
        assertFalse(authorizationService.hasProjectPermission(authentication, 52L, "DESIGN_UPDATE", "DESIGN"));
    }

    @Test
    void systemAdminPermissionBypassesProjectMembership() {
        user.getRoles().add(roleWithPermission("SYSTEM_ADMINISTRATOR", "SYSTEM_ADMIN"));

        assertTrue(authorizationService.hasProjectPermission(
                authentication, 987L, "PROJECT_DELETE", "SOURCING"));
    }

    @Test
    void detectsProjectPermissionsForScopedSearch() {
        when(assignmentRepository.countByUserIdAndPermissionCode(14L, "PROJECT_READ")).thenReturn(1L);

        assertTrue(authorizationService.hasAnyProjectPermission(authentication, "PROJECT_READ"));
    }

    @Test
    void enforcesReadOnlyAndReadWriteAccessIndependentlyByArea() {
        ProjectAssignment assignment = new ProjectAssignment();
        assignment.setUser(user);
        addAreaGrant(assignment, "PURCHASE", AreaAccessLevel.READ_ONLY);
        addAreaGrant(assignment, "DESIGN", AreaAccessLevel.READ_WRITE);
        when(assignmentRepository.findByProjectIdAndUserId(61L, 14L)).thenReturn(Optional.of(assignment));

        assertTrue(authorizationService.hasProjectPermission(
                authentication, 61L, "PURCHASE_COMPONENTS_READ", "PURCHASE"));
        assertFalse(authorizationService.hasProjectPermission(
                authentication, 61L, "PURCHASE_COMPONENTS_UPDATE", "PURCHASE"));
        assertFalse(authorizationService.hasProjectPermission(
                authentication, 61L, "MANUFACTURING_COMPONENTS_READ", "MANUFACTURING"));
        assertTrue(authorizationService.hasProjectPermission(
                authentication, 61L, "PARTS_UPDATE", "DESIGN"));
        assertTrue(authorizationService.hasProjectPermission(
                authentication, 61L, "PROJECT_READ", null));
    }

    @Test
    void teamDesignAreaAccessGrantsTheExpectedDesignPermissions() {
        ProjectAssignment readOnlyAssignment = new ProjectAssignment();
        readOnlyAssignment.setUser(user);
        addAreaGrant(readOnlyAssignment, "DESIGN", AreaAccessLevel.READ_ONLY);
        when(assignmentRepository.findByProjectIdAndUserId(63L, 14L))
                .thenReturn(Optional.of(readOnlyAssignment));

        assertTrue(authorizationService.hasProjectPermission(authentication, 63L, "DESIGN_READ", "DESIGN"));
        assertTrue(authorizationService.hasProjectPermission(authentication, 63L, "PARTS_READ", "DESIGN"));
        assertFalse(authorizationService.hasProjectPermission(authentication, 63L, "PARTS_CREATE", "DESIGN"));
        assertFalse(authorizationService.hasProjectPermission(authentication, 63L, "PARTS_UPDATE", "DESIGN"));

        ProjectAssignment readWriteAssignment = new ProjectAssignment();
        readWriteAssignment.setUser(user);
        addAreaGrant(readWriteAssignment, "DESIGN", AreaAccessLevel.READ_WRITE);
        when(assignmentRepository.findByProjectIdAndUserId(64L, 14L))
                .thenReturn(Optional.of(readWriteAssignment));

        assertTrue(authorizationService.hasProjectPermission(authentication, 64L, "DESIGN_READ", "DESIGN"));
        assertTrue(authorizationService.hasProjectPermission(authentication, 64L, "PARTS_READ", "DESIGN"));
        assertTrue(authorizationService.hasProjectPermission(authentication, 64L, "PARTS_CREATE", "DESIGN"));
        assertTrue(authorizationService.hasProjectPermission(authentication, 64L, "PARTS_UPDATE", "DESIGN"));
        assertTrue(authorizationService.hasProjectPermission(authentication, 64L, "ASSEMBLY_CREATE", "DESIGN"));
    }

    @Test
    void electricalPurchaseAccessUsesCommonPurchasePermissions() {
        ProjectAssignment designOnly = new ProjectAssignment();
        designOnly.setUser(user);
        addAreaGrant(designOnly, "ELECTRICAL_DESIGN", AreaAccessLevel.READ_WRITE);
        when(assignmentRepository.findByProjectIdAndUserId(65L, 14L)).thenReturn(Optional.of(designOnly));

        assertTrue(authorizationService.hasProjectPermission(
                authentication, 65L, "ELECTRICAL_READ", "ELECTRICAL_DESIGN"));
        assertTrue(authorizationService.hasProjectPermission(
                authentication, 65L, "ELECTRICAL_UPDATE", "ELECTRICAL_DESIGN"));
        assertFalse(authorizationService.hasProjectPermission(
                authentication, 65L, "PURCHASE_COMPONENTS_READ", "PURCHASE"));
        assertFalse(authorizationService.hasProjectPermission(
                authentication, 65L, "PURCHASE_COMPONENTS_UPDATE", "PURCHASE"));

        ProjectAssignment purchaseReadOnly = new ProjectAssignment();
        purchaseReadOnly.setUser(user);
        addAreaGrant(purchaseReadOnly, "PURCHASE", AreaAccessLevel.READ_ONLY);
        when(assignmentRepository.findByProjectIdAndUserId(66L, 14L))
                .thenReturn(Optional.of(purchaseReadOnly));

        assertTrue(authorizationService.hasProjectPermission(
                authentication, 66L, "PURCHASE_COMPONENTS_READ", "PURCHASE"));
        assertFalse(authorizationService.hasProjectPermission(
                authentication, 66L, "PURCHASE_COMPONENTS_UPDATE", "PURCHASE"));
        assertFalse(authorizationService.hasProjectPermission(
                authentication, 66L, "ELECTRICAL_READ", "ELECTRICAL_DESIGN"));
    }

    @Test
    void electricalReceivingAndQualityPermissionsAreIsolatedByArea() {
        AuthRole store = roleWithPermission("STORE", "ELECTRICAL_RECEIVING_READ");
        store.getPermissions().add(new AuthPermission("ELECTRICAL_RECEIVING_UPDATE", "Receiving update", ""));
        ProjectAssignment receivingAssignment = new ProjectAssignment();
        receivingAssignment.setUser(user);
        receivingAssignment.getRoles().add(store);
        addAreaGrant(receivingAssignment, "ELECTRICAL_RECEIVING", AreaAccessLevel.READ_WRITE);
        when(assignmentRepository.findByProjectIdAndUserId(67L, 14L)).thenReturn(Optional.of(receivingAssignment));

        assertTrue(authorizationService.hasProjectPermission(
                authentication, 67L, "ELECTRICAL_RECEIVING_READ", "ELECTRICAL_RECEIVING"));
        assertTrue(authorizationService.hasProjectPermission(
                authentication, 67L, "ELECTRICAL_RECEIVING_UPDATE", "ELECTRICAL_RECEIVING"));
        assertFalse(authorizationService.hasProjectPermission(
                authentication, 67L, "ELECTRICAL_QUALITY_UPDATE", "ELECTRICAL_QUALITY"));

        AuthRole quality = roleWithPermission("QUALITY", "ELECTRICAL_QUALITY_READ");
        quality.getPermissions().add(new AuthPermission("ELECTRICAL_QUALITY_UPDATE", "Quality update", ""));
        ProjectAssignment qualityAssignment = new ProjectAssignment();
        qualityAssignment.setUser(user);
        qualityAssignment.getRoles().add(quality);
        addAreaGrant(qualityAssignment, "ELECTRICAL_QUALITY", AreaAccessLevel.READ_WRITE);
        when(assignmentRepository.findByProjectIdAndUserId(68L, 14L)).thenReturn(Optional.of(qualityAssignment));

        assertTrue(authorizationService.hasProjectPermission(
                authentication, 68L, "ELECTRICAL_QUALITY_READ", "ELECTRICAL_QUALITY"));
        assertTrue(authorizationService.hasProjectPermission(
                authentication, 68L, "ELECTRICAL_QUALITY_UPDATE", "ELECTRICAL_QUALITY"));
        assertFalse(authorizationService.hasProjectPermission(
                authentication, 68L, "ELECTRICAL_RECEIVING_UPDATE", "ELECTRICAL_RECEIVING"));
    }

    @Test
    void areaAssignmentMakesProjectVisibleToScopedProjectSearch() {
        when(assignmentRepository.countByUserIdWithAreaAccess(14L)).thenReturn(1L);

        assertTrue(authorizationService.hasAnyProjectPermission(authentication, "PROJECT_READ"));
    }

    @Test
    void areaAccessGrantsContributePermissionsToCrossProjectChecks() {
        ProjectAssignment readOnlyPurchase = new ProjectAssignment();
        addAreaGrant(readOnlyPurchase, "PURCHASE", AreaAccessLevel.READ_ONLY);
        when(assignmentRepository.findAreaAccessGrantsByUserId(14L))
                .thenReturn(List.copyOf(readOnlyPurchase.getAreaAccessGrants()));

        assertTrue(authorizationService.hasAnyProjectPermission(authentication, "PURCHASE_COMPONENTS_READ"));
        assertFalse(authorizationService.hasAnyProjectPermission(authentication, "PURCHASE_COMPONENTS_UPDATE"));

        ProjectAssignment readWritePurchase = new ProjectAssignment();
        addAreaGrant(readWritePurchase, "PURCHASE", AreaAccessLevel.READ_WRITE);
        when(assignmentRepository.findAreaAccessGrantsByUserId(14L))
                .thenReturn(List.copyOf(readWritePurchase.getAreaAccessGrants()));

        assertTrue(authorizationService.hasAnyProjectPermission(authentication, "PURCHASE_COMPONENTS_UPDATE"));
    }

    @Test
    void legacyProjectReaderGetsReadOnlyAccessOnlyInAssignedAreas() {
        ProjectAssignment assignment = new ProjectAssignment();
        assignment.setUser(user);
        assignment.getRoles().add(roleWithPermission("PROJECT_MANAGER", "PROJECT_READ"));
        assignment.getFunctionalAreas().add(new FunctionalArea("PURCHASE", "Purchase"));
        when(assignmentRepository.findByProjectIdAndUserId(62L, 14L)).thenReturn(Optional.of(assignment));

        assertTrue(authorizationService.hasProjectPermission(
                authentication, 62L, "PURCHASE_COMPONENTS_READ", "PURCHASE"));
        assertFalse(authorizationService.hasProjectPermission(
                authentication, 62L, "PURCHASE_COMPONENTS_UPDATE", "PURCHASE"));
        assertFalse(authorizationService.hasProjectPermission(
                authentication, 62L, "MANUFACTURING_COMPONENTS_READ", "MANUFACTURING"));
    }

    private void addAreaGrant(ProjectAssignment assignment, String code, AreaAccessLevel level) {
        ProjectAreaAccess grant = new ProjectAreaAccess();
        grant.setAssignment(assignment);
        grant.setArea(new FunctionalArea(code, code));
        grant.setAccessLevel(level);
        assignment.getAreaAccessGrants().add(grant);
    }

    private AuthRole roleWithPermission(String code, String permissionCode) {
        AuthRole role = new AuthRole();
        role.setCode(code);
        role.getPermissions().add(new AuthPermission(permissionCode, permissionCode, ""));
        return role;
    }
}
