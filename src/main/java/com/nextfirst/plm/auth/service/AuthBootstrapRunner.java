package com.nextfirst.plm.auth.service;

import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.nextfirst.plm.auth.entity.AuthPermission;
import com.nextfirst.plm.auth.entity.AuthRole;
import com.nextfirst.plm.auth.entity.AuthUser;
import com.nextfirst.plm.auth.entity.FunctionalArea;
import com.nextfirst.plm.auth.entity.AuthAuditEvent;
import com.nextfirst.plm.auth.repository.AuthAuditEventRepository;
import com.nextfirst.plm.auth.repository.AuthPermissionRepository;
import com.nextfirst.plm.auth.repository.AuthRoleRepository;
import com.nextfirst.plm.auth.repository.AuthUserRepository;
import com.nextfirst.plm.auth.repository.FunctionalAreaRepository;

@Component
public class AuthBootstrapRunner implements ApplicationRunner {
    private static final Logger logger = LoggerFactory.getLogger(AuthBootstrapRunner.class);

    private static final Set<String> PERMISSIONS = Set.of(
            "SYSTEM_ADMIN", "USERS_MANAGE", "ROLES_MANAGE", "AUDIT_READ",
            "PROJECT_CREATE", "PROJECT_READ", "PROJECT_UPDATE", "PROJECT_DELETE", "PROJECT_ASSIGN",
            "DESIGN_CREATE", "DESIGN_READ", "DESIGN_UPDATE", "DESIGN_SUBMIT", "DESIGN_REVIEW", "DESIGN_APPROVE",
            "DESIGN_RETURN", "PARTS_CREATE", "PARTS_READ", "PARTS_UPDATE",
            "ASSEMBLY_CREATE", "ASSEMBLY_READ", "ASSEMBLY_UPDATE",
            "RECEIVING_READ", "RECEIVING_MANAGE",
            "STORE_RECEIPT_READ", "STORE_RECEIPT_MANAGE", "STORE_UPDATE",
            "PROJECT_QUALITY_READ", "PROJECT_QUALITY_UPDATE",
            "ASSEMBLY_PROGRESS_UPDATE", "CONTROLS_TASK_READ", "CONTROLS_TASK_MANAGE", "CONTROLS_TASK_UPDATE",
            "ELECTRICAL_READ", "ELECTRICAL_UPDATE",
            "ELECTRICAL_RECEIVING_READ", "ELECTRICAL_RECEIVING_UPDATE",
            "ELECTRICAL_QUALITY_READ", "ELECTRICAL_QUALITY_UPDATE",
            "SOURCING_SUPPLIER_MANAGE", "SOURCING_QUOTE_MANAGE", "SOURCING_COST_MANAGE",
            "SOURCING_PURCHASE_MANAGE",
            "PURCHASE_COMPONENTS_READ", "PURCHASE_COMPONENTS_UPDATE",
            "MANUFACTURING_COMPONENTS_READ", "MANUFACTURING_COMPONENTS_UPDATE",
            "PROJECT_STOCK_READ", "PROJECT_STOCK_UPDATE");

    private static final Map<String, Set<String>> STARTER_ROLES = starterRoles();

    private final AuthUserRepository userRepository;
    private final AuthRoleRepository roleRepository;
    private final AuthPermissionRepository permissionRepository;
    private final FunctionalAreaRepository areaRepository;
    private final AuthAuditEventRepository auditRepository;
    private final PasswordEncoder passwordEncoder;
    private final String bootstrapEmail;
    private final String bootstrapPassword;
    private final String bootstrapFullName;

    public AuthBootstrapRunner(
            AuthUserRepository userRepository,
            AuthRoleRepository roleRepository,
            AuthPermissionRepository permissionRepository,
            FunctionalAreaRepository areaRepository,
            AuthAuditEventRepository auditRepository,
            PasswordEncoder passwordEncoder,
            @Value("${plm.auth.bootstrap.email:}") String bootstrapEmail,
            @Value("${plm.auth.bootstrap.password:}") String bootstrapPassword,
            @Value("${plm.auth.bootstrap.full-name:PLM Administrator}") String bootstrapFullName) {
        this.userRepository = userRepository;
        this.roleRepository = roleRepository;
        this.permissionRepository = permissionRepository;
        this.areaRepository = areaRepository;
        this.auditRepository = auditRepository;
        this.passwordEncoder = passwordEncoder;
        this.bootstrapEmail = bootstrapEmail;
        this.bootstrapPassword = bootstrapPassword;
        this.bootstrapFullName = bootstrapFullName;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        for (String code : PERMISSIONS) {
            permissionRepository.findByCodeIgnoreCase(code)
                    .orElseGet(() -> permissionRepository.save(
                            new AuthPermission(code, code.replace('_', ' '), "PLM authorization permission")));
        }
        migrateLegacyDesignerRole();
        for (Map.Entry<String, Set<String>> roleDefinition : STARTER_ROLES.entrySet()) {
            var existingRole = roleRepository.findByCodeIgnoreCase(roleDefinition.getKey());
            if (existingRole.isEmpty()) {
                AuthRole role = new AuthRole();
                role.setCode(roleDefinition.getKey());
                role.setName(roleName(roleDefinition.getKey()));
                role.setDescription("Initial configurable PLM role");
                role.getPermissions().addAll(roleDefinition.getValue().stream()
                        .map(code -> permissionRepository.findByCodeIgnoreCase(code).orElseThrow())
                        .toList());
                roleRepository.save(role);
            } else {
                AuthRole role = existingRole.get();
                AuthPermission projectRead = permissionRepository.findByCodeIgnoreCase("PROJECT_READ")
                        .orElseThrow();
                boolean changed = role.getPermissions().add(projectRead);
                if ("STORE".equalsIgnoreCase(role.getCode())) {
                    for (String code : Set.of("RECEIVING_READ", "RECEIVING_MANAGE",
                            "STORE_RECEIPT_READ", "ELECTRICAL_RECEIVING_READ",
                            "ELECTRICAL_RECEIVING_UPDATE")) {
                        changed |= role.getPermissions().add(
                                permissionRepository.findByCodeIgnoreCase(code).orElseThrow());
                    }
                }
                if ("RECEIVING".equalsIgnoreCase(role.getCode())) {
                    for (String code : Set.of("RECEIVING_READ", "RECEIVING_MANAGE", "PARTS_READ")) {
                        changed |= role.getPermissions().add(
                                permissionRepository.findByCodeIgnoreCase(code).orElseThrow());
                    }
                }
                if ("PURCHASE".equalsIgnoreCase(role.getCode())) {
                    for (String code : Set.of("PURCHASE_COMPONENTS_READ", "PURCHASE_COMPONENTS_UPDATE")) {
                        changed |= role.getPermissions().add(
                                permissionRepository.findByCodeIgnoreCase(code).orElseThrow());
                    }
                }
                if ("MANUFACTURING".equalsIgnoreCase(role.getCode())) {
                    for (String code : Set.of("MANUFACTURING_COMPONENTS_READ", "MANUFACTURING_COMPONENTS_UPDATE")) {
                        changed |= role.getPermissions().add(
                                permissionRepository.findByCodeIgnoreCase(code).orElseThrow());
                    }
                }
                if ("QUALITY".equalsIgnoreCase(role.getCode())) {
                    for (String code : Set.of("PROJECT_QUALITY_READ", "PROJECT_QUALITY_UPDATE")) {
                        changed |= role.getPermissions().add(
                                permissionRepository.findByCodeIgnoreCase(code).orElseThrow());
                    }
                }
                if (changed) {
                    roleRepository.save(role);
                }
            }
        }
        Map<String, String> areas = Map.ofEntries(
                Map.entry("PROJECT", "Project"),
                Map.entry("DESIGN", "Design"),
                Map.entry("REVIEW", "Review"),
                Map.entry("STORE", "Store"),
                Map.entry("RECEIVING", "Receiving"),
                Map.entry("ASSEMBLY", "Assembly"),
                Map.entry("CONTROLS", "Controls"),
                Map.entry("ELECTRICAL_DESIGN", "Electrical Design"),
                Map.entry("ELECTRICAL_PURCHASE", "Electrical Purchase"),
                Map.entry("ELECTRICAL_RECEIVING", "Electrical Receiving"),
                Map.entry("ELECTRICAL_QUALITY", "Electrical Quality"),
                Map.entry("ELECTRICAL_MANUFACTURING", "Electrical Manufacturing"),
                Map.entry("ELECTRICAL_STOCK", "Electrical Stock"),
                Map.entry("ELECTRICAL_ASSEMBLY", "Electrical Assembly"),
                Map.entry("SOURCING", "Sourcing"),
                Map.entry("PURCHASE", "Purchase"),
                Map.entry("MANUFACTURING", "Manufacturing"),
                Map.entry("STOCK", "Project Stock"),
                Map.entry("QUALITY", "Quality"));
        areas.forEach((code, name) -> areaRepository.findByCodeIgnoreCase(code)
                .orElseGet(() -> areaRepository.save(new FunctionalArea(code, name))));

        if (bootstrapEmail.isBlank() && bootstrapPassword.isBlank()) {
            logger.warn("No bootstrap admin configured; set PLM_BOOTSTRAP_ADMIN_EMAIL and PLM_BOOTSTRAP_ADMIN_PASSWORD to provision the first administrator");
            return;
        }
        if (bootstrapEmail.isBlank() || bootstrapPassword.isBlank()) {
            throw new IllegalStateException("Both PLM_BOOTSTRAP_ADMIN_EMAIL and PLM_BOOTSTRAP_ADMIN_PASSWORD must be set");
        }
        int passwordBytes = bootstrapPassword.getBytes(StandardCharsets.UTF_8).length;
        if (bootstrapPassword.length() < 12 || passwordBytes > 72) {
            throw new IllegalStateException("Bootstrap admin password must be at least 12 characters and no more than 72 UTF-8 bytes");
        }
        if (userRepository.existsByEmailIgnoreCase(bootstrapEmail.trim())) {
            logger.info("Bootstrap admin already exists; no user or role changes were made");
            return;
        }
        AuthUser admin = new AuthUser();
        admin.setEmail(bootstrapEmail.trim().toLowerCase());
        admin.setFullName(bootstrapFullName.trim());
        admin.setPasswordHash(passwordEncoder.encode(bootstrapPassword));
        admin.getRoles().add(roleRepository.findByCodeIgnoreCase("SYSTEM_ADMIN").orElseThrow());
        admin = userRepository.save(admin);
        auditRepository.save(new AuthAuditEvent(
                "system", "BOOTSTRAP_ADMIN_CREATED", "USER", admin.getId().toString(), admin.getEmail()));
        logger.info("Provisioned the initial administrator account from environment configuration");
    }

    private void migrateLegacyDesignerRole() {
        var legacyRole = roleRepository.findByCodeIgnoreCase("DESIGNER");
        if (legacyRole.isPresent() && roleRepository.findByCodeIgnoreCase("MECHANICAL_DESIGNER").isEmpty()) {
            AuthRole role = legacyRole.get();
            role.setCode("MECHANICAL_DESIGNER");
            role.setName(roleName("MECHANICAL_DESIGNER"));
            role.setDescription("Mechanical design role migrated from DESIGNER");
            roleRepository.save(role);
        }
    }

    private static String roleName(String code) {
        return switch (code) {
            case "MECHANICAL_DESIGNER" -> "Mechanical Designer";
            case "ELECTRICAL_DESIGNER" -> "Electrical Designer";
            default -> code.replace('_', ' ');
        };
    }

    private static Map<String, Set<String>> starterRoles() {
        Map<String, Set<String>> roles = new LinkedHashMap<>();
        roles.put("SYSTEM_ADMIN", Set.of(
                "SYSTEM_ADMIN", "USERS_MANAGE", "ROLES_MANAGE", "AUDIT_READ",
                "PROJECT_CREATE", "PROJECT_READ", "PROJECT_UPDATE", "PROJECT_DELETE", "PROJECT_ASSIGN"));
        roles.put("PROJECT_MANAGER", Set.of("PROJECT_READ", "PROJECT_UPDATE", "PROJECT_ASSIGN"));
        roles.put("MECHANICAL_DESIGNER", Set.of(
                "PROJECT_READ", "DESIGN_CREATE", "DESIGN_READ", "DESIGN_UPDATE", "DESIGN_SUBMIT",
                "ASSEMBLY_CREATE", "ASSEMBLY_READ", "ASSEMBLY_UPDATE",
                "PARTS_CREATE", "PARTS_READ", "PARTS_UPDATE"));
        roles.put("ELECTRICAL_DESIGNER", Set.of(
                "PROJECT_READ", "ELECTRICAL_READ", "ELECTRICAL_UPDATE"));
        roles.put("REVIEWER", Set.of(
                "PROJECT_READ", "DESIGN_REVIEW", "DESIGN_APPROVE", "DESIGN_RETURN", "DESIGN_READ"));
        roles.put("STORE", Set.of(
                "PROJECT_READ", "STORE_RECEIPT_READ", "STORE_RECEIPT_MANAGE", "STORE_UPDATE", "PARTS_READ",
                "ELECTRICAL_RECEIVING_READ", "ELECTRICAL_RECEIVING_UPDATE"));
        roles.put("RECEIVING", Set.of(
                "PROJECT_READ", "RECEIVING_READ", "RECEIVING_MANAGE", "PARTS_READ"));
        roles.put("QUALITY", Set.of(
                "PROJECT_READ", "PROJECT_QUALITY_READ", "PROJECT_QUALITY_UPDATE",
                "ELECTRICAL_QUALITY_READ", "ELECTRICAL_QUALITY_UPDATE"));
        roles.put("ASSEMBLY", Set.of(
                "PROJECT_READ", "ASSEMBLY_READ", "ASSEMBLY_PROGRESS_UPDATE", "PARTS_READ"));
        roles.put("CONTROLS", Set.of("PROJECT_READ", "CONTROLS_TASK_MANAGE", "CONTROLS_TASK_UPDATE"));
        roles.put("SOURCING", Set.of(
                "PROJECT_READ", "SOURCING_SUPPLIER_MANAGE", "SOURCING_QUOTE_MANAGE",
                    "SOURCING_COST_MANAGE", "SOURCING_PURCHASE_MANAGE"));
        roles.put("PURCHASE", Set.of(
                    "PROJECT_READ", "PURCHASE_COMPONENTS_READ", "PURCHASE_COMPONENTS_UPDATE"));
        roles.put("MANUFACTURING", Set.of(
                "PROJECT_READ", "MANUFACTURING_COMPONENTS_READ", "MANUFACTURING_COMPONENTS_UPDATE"));
        roles.put("PROJECT_STOCK", Set.of(
                "PROJECT_READ", "PROJECT_STOCK_READ", "PROJECT_STOCK_UPDATE"));
        return roles;
    }
}
