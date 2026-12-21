package com.nextfirst.plm.auth.service;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

import org.junit.jupiter.api.Test;
import org.springframework.boot.ApplicationArguments;
import org.springframework.security.crypto.password.PasswordEncoder;

import com.nextfirst.plm.auth.entity.AuthPermission;
import com.nextfirst.plm.auth.entity.AuthRole;
import com.nextfirst.plm.auth.entity.FunctionalArea;
import com.nextfirst.plm.auth.repository.AuthAuditEventRepository;
import com.nextfirst.plm.auth.repository.AuthPermissionRepository;
import com.nextfirst.plm.auth.repository.AuthRoleRepository;
import com.nextfirst.plm.auth.repository.AuthUserRepository;
import com.nextfirst.plm.auth.repository.FunctionalAreaRepository;

class AuthBootstrapRunnerTest {
    @Test
    void migratesLegacyDesignerAndSeedsSeparateMechanicalAndElectricalRoles() {
        AuthUserRepository userRepository = mock(AuthUserRepository.class);
        AuthRoleRepository roleRepository = mock(AuthRoleRepository.class);
        AuthPermissionRepository permissionRepository = mock(AuthPermissionRepository.class);
        FunctionalAreaRepository areaRepository = mock(FunctionalAreaRepository.class);
        AuthAuditEventRepository auditRepository = mock(AuthAuditEventRepository.class);
        PasswordEncoder passwordEncoder = mock(PasswordEncoder.class);

        Map<String, AuthRole> roles = new HashMap<>();
        AuthRole legacyDesigner = new AuthRole();
        legacyDesigner.setCode("DESIGNER");
        legacyDesigner.getPermissions().add(new AuthPermission("DESIGN_UPDATE", "Design update", ""));
        roles.put("DESIGNER", legacyDesigner);
        AuthRole storeRole = new AuthRole();
        storeRole.setCode("STORE");
        storeRole.getPermissions().add(new AuthPermission("PROJECT_READ", "Project read", ""));
        roles.put("STORE", storeRole);
        when(roleRepository.findByCodeIgnoreCase(anyString()))
                .thenAnswer(invocation -> Optional.ofNullable(
                        roles.get(invocation.<String>getArgument(0).toUpperCase())));
        when(roleRepository.save(any(AuthRole.class))).thenAnswer(invocation -> {
            AuthRole role = invocation.getArgument(0);
            roles.entrySet().removeIf(entry -> entry.getValue() == role);
            roles.put(role.getCode(), role);
            return role;
        });

        Map<String, AuthPermission> permissions = new HashMap<>();
        when(permissionRepository.findByCodeIgnoreCase(anyString()))
                .thenAnswer(invocation -> Optional.ofNullable(
                        permissions.get(invocation.<String>getArgument(0).toUpperCase())));
        when(permissionRepository.save(any(AuthPermission.class))).thenAnswer(invocation -> {
            AuthPermission permission = invocation.getArgument(0);
            permissions.put(permission.getCode(), permission);
            return permission;
        });

        Map<String, FunctionalArea> areas = new HashMap<>();
        when(areaRepository.findByCodeIgnoreCase(anyString()))
                .thenAnswer(invocation -> Optional.ofNullable(
                        areas.get(invocation.<String>getArgument(0).toUpperCase())));
        when(areaRepository.save(any(FunctionalArea.class))).thenAnswer(invocation -> {
            FunctionalArea area = invocation.getArgument(0);
            areas.put(area.getCode(), area);
            return area;
        });

        AuthBootstrapRunner runner = new AuthBootstrapRunner(
                userRepository, roleRepository, permissionRepository, areaRepository, auditRepository,
                passwordEncoder, "", "", "PLM Administrator");
        runner.run(mock(ApplicationArguments.class));

        assertFalse(roles.containsKey("DESIGNER"));
        assertTrue(roles.containsKey("MECHANICAL_DESIGNER"));
        assertTrue(roles.containsKey("ELECTRICAL_DESIGNER"));
        assertTrue(roles.containsKey("QUALITY"));
        assertTrue(permissionCodes(roles.get("RECEIVING_STORE")).containsAll(Set.of(
                "ELECTRICAL_RECEIVING_READ", "ELECTRICAL_RECEIVING_UPDATE")));
        assertEquals("Mechanical Designer", roles.get("MECHANICAL_DESIGNER").getName());
        assertEquals("Electrical Designer", roles.get("ELECTRICAL_DESIGNER").getName());

        Set<String> mechanicalPermissions = permissionCodes(roles.get("MECHANICAL_DESIGNER"));
        Set<String> electricalPermissions = permissionCodes(roles.get("ELECTRICAL_DESIGNER"));
        assertTrue(mechanicalPermissions.contains("DESIGN_UPDATE"));
        assertFalse(mechanicalPermissions.contains("ELECTRICAL_UPDATE"));
        assertTrue(electricalPermissions.containsAll(Set.of("ELECTRICAL_READ", "ELECTRICAL_UPDATE")));
        assertFalse(electricalPermissions.contains("DESIGN_UPDATE"));
        assertTrue(permissionCodes(roles.get("RECEIVING_STORE")).containsAll(Set.of(
                "ELECTRICAL_RECEIVING_READ", "ELECTRICAL_RECEIVING_UPDATE")));
        assertTrue(permissionCodes(roles.get("QUALITY")).containsAll(Set.of(
                "ELECTRICAL_QUALITY_READ", "ELECTRICAL_QUALITY_UPDATE")));
        assertEquals(Set.of(
                "ELECTRICAL_DESIGN",
                "ELECTRICAL_PURCHASE",
                "ELECTRICAL_RECEIVING",
                "ELECTRICAL_QUALITY",
                "ELECTRICAL_MANUFACTURING",
                "ELECTRICAL_STOCK",
                "ELECTRICAL_ASSEMBLY"),
                areas.keySet().stream()
                        .filter(code -> code.startsWith("ELECTRICAL_"))
                        .collect(Collectors.toSet()));
    }

    private Set<String> permissionCodes(AuthRole role) {
        return role.getPermissions().stream()
                .map(AuthPermission::getCode)
                .collect(Collectors.toSet());
    }
}
