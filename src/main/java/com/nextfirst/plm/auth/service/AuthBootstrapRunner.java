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
        migrateLegacyManufacturingRole();
        migrateReceivingStoreAndAssemblyRoles();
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
                if ("RECEIVING_STORE".equalsIgnoreCase(role.getCode())) {
                    for (String code : Set.of(
                            "RECEIVING_READ", "RECEIVING_MANAGE", "PARTS_READ",
                            "STORE_RECEIPT_READ", "STORE_RECEIPT_MANAGE", "STORE_UPDATE",
                            "ELECTRICAL_RECEIVING_READ", "ELECTRICAL_RECEIVING_UPDATE")) {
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
                if ("SOURCING".equalsIgnoreCase(role.getCode())) {
                    for (String code : Set.of("PURCHASE_COMPONENTS_READ", "PURCHASE_COMPONENTS_UPDATE",
                            "MANUFACTURING_COMPONENTS_READ", "MANUFACTURING_COMPONENTS_UPDATE",
                            "SOURCING_SUPPLIER_MANAGE", "SOURCING_QUOTE_MANAGE",
                            "SOURCING_COST_MANAGE", "SOURCING_PURCHASE_MANAGE")) {
                        changed |= role.getPermissions().add(
                                permissionRepository.findByCodeIgnoreCase(code).orElseThrow());
                    }
                }
                if ("SUPPLIERS".equalsIgnoreCase(role.getCode())) {
                    changed |= role.getPermissions().add(
                            permissionRepository.findByCodeIgnoreCase("SOURCING_SUPPLIER_MANAGE").orElseThrow());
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
        migrateLegacyManufacturingArea();
        migrateLegacyAssemblyArea();
        Map<String, String> areas = Map.ofEntries(
                Map.entry("PROJECT", "Project"),
                Map.entry("DESIGN", "Mechanical Design"),
                Map.entry("REVIEW", "Review"),
                Map.entry("STORE", "Store"),
                Map.entry("RECEIVING", "Receiving"),
                Map.entry("MECHANICAL_ASSEMBLY", "Mechanical Assembly"),
                Map.entry("RECEIVING_STORE", "Receiving / Store"),
                Map.entry("CONTROLS", "Controls"),
                Map.entry("ELECTRICAL_DESIGN", "Electrical Design"),
                Map.entry("ELECTRICAL_PURCHASE", "Electrical Purchase"),
                Map.entry("ELECTRICAL_RECEIVING", "Electrical Receiving"),
                Map.entry("ELECTRICAL_QUALITY", "Electrical Quality"),
                Map.entry("ELECTRICAL_MANUFACTURING", "Electrical Sourcing"),
                Map.entry("ELECTRICAL_ASSEMBLY", "Electrical Assembly"),
                Map.entry("FAT", "FAT"),
                Map.entry("SAT", "SAT"),
                Map.entry("SOURCING", "Sourcing"),
                Map.entry("PURCHASE", "Purchase"),
                Map.entry("STOCK", "Project Stock"),
                Map.entry("QUALITY", "Mechanical Quality"));
        areas.forEach((code, name) -> {
            var existingArea = areaRepository.findByCodeIgnoreCase(code);
            if (existingArea.isEmpty()) {
                areaRepository.save(new FunctionalArea(code, name));
            } else if (!name.equals(existingArea.get().getName())) {
                existingArea.get().setName(name);
                areaRepository.save(existingArea.get());
            }
        });

        if (bootstrapEmail.isBlank() && bootstrapPassword.isBlank()) {
            logger.warn("No bootstrap admin configured; set PLM_BOOTSTRAP_ADMIN_EMAIL and PLM_BOOTSTRAP_ADMIN_PASSWORD to provision the first administrator");
            return;
        }
        if (bootstrapEmail.isBlank() || bootstrapPassword.isBlank()) {
            throw new IllegalStateException("Both PLM_BOOTSTRAP_ADMIN_EMAIL and PLM_BOOTSTRAP_ADMIN_PASSWORD must be set");
        }
        int passwordBytes = bootstrapPassword.getBytes(StandardCharsets.UTF_8).length;
        if (bootstrapPassword.length() < 8 || passwordBytes > 72) {
            throw new IllegalStateException("Bootstrap admin password must be at least 8 characters and no more than 72 UTF-8 bytes");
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

    private void migrateLegacyManufacturingRole() {
        var legacyRole = roleRepository.findByCodeIgnoreCase("MANUFACTURING");
        if (legacyRole.isEmpty()) {
            return;
        }
        var sourcingRole = roleRepository.findByCodeIgnoreCase("SOURCING");
        if (sourcingRole.isPresent()) {
            AuthRole sourcing = sourcingRole.get();
            for (AuthPermission permission : legacyRole.get().getPermissions()) {
                sourcing.getPermissions().add(permission);
            }
            sourcing.setName("Sourcing");
            sourcing.setDescription("Common sourcing role for Mechanical and Electrical workflows");
            roleRepository.save(sourcing);
            return;
        }
        AuthRole role = legacyRole.get();
        role.setCode("SOURCING");
        role.setName("Sourcing");
        role.setDescription("Common sourcing role for Mechanical and Electrical workflows");
        roleRepository.save(role);
    }

    private void migrateLegacyManufacturingArea() {
        var legacyArea = areaRepository.findByCodeIgnoreCase("MANUFACTURING");
        if (legacyArea.isEmpty()) {
            return;
        }
        if (areaRepository.findByCodeIgnoreCase("SOURCING").isPresent()) {
            return;
        }
        FunctionalArea area = legacyArea.get();
        area.setCode("SOURCING");
        area.setName("Sourcing");
        areaRepository.save(area);
    }

    private void migrateLegacyAssemblyArea() {
        var legacyArea = areaRepository.findByCodeIgnoreCase("ASSEMBLY");
        if (legacyArea.isEmpty()) {
            return;
        }
        if (areaRepository.findByCodeIgnoreCase("MECHANICAL_ASSEMBLY").isPresent()) {
            return;
        }
        FunctionalArea area = legacyArea.get();
        area.setCode("MECHANICAL_ASSEMBLY");
        area.setName("Mechanical Assembly");
        areaRepository.save(area);
    }

    private void migrateReceivingStoreAndAssemblyRoles() {
        var receivingStore = roleRepository.findByCodeIgnoreCase("RECEIVING_STORE");
        if (receivingStore.isEmpty()) {
            var receiving = roleRepository.findByCodeIgnoreCase("RECEIVING");
            var store = roleRepository.findByCodeIgnoreCase("STORE");
            if (receiving.isPresent() || store.isPresent()) {
                AuthRole role = receiving.orElseGet(store::get);
                role.setCode("RECEIVING_STORE");
                role.setName("Receiving / Store");
                role.setDescription("Combined receiving and store role");
                if (store.isPresent()) {
                    role.getPermissions().addAll(store.get().getPermissions());
                }
                roleRepository.save(role);
            }
        }

        var mechanicalAssembly = roleRepository.findByCodeIgnoreCase("MECHANICAL_ASSEMBLY");
        if (mechanicalAssembly.isEmpty()) {
            var legacyAssembly = roleRepository.findByCodeIgnoreCase("ASSEMBLY");
            if (legacyAssembly.isPresent()) {
                AuthRole role = legacyAssembly.get();
                role.setCode("MECHANICAL_ASSEMBLY");
                role.setName("Mechanical Assembly");
                role.setDescription("Mechanical assembly role");
                roleRepository.save(role);
            }
        }

        if (roleRepository.findByCodeIgnoreCase("ELECTRICAL_ASSEMBLY").isEmpty()) {
            AuthRole role = new AuthRole();
            role.setCode("ELECTRICAL_ASSEMBLY");
            role.setName("Electrical Assembly");
            role.setDescription("Electrical assembly role");
            role.getPermissions().addAll(Set.of(
                    "PROJECT_READ", "ELECTRICAL_READ", "ELECTRICAL_UPDATE").stream()
                    .map(code -> permissionRepository.findByCodeIgnoreCase(code).orElseThrow())
                    .toList());
            roleRepository.save(role);
        }
    }

    private static String roleName(String code) {
        return switch (code) {
            case "MECHANICAL_DESIGNER" -> "Mechanical Designer";
            case "ELECTRICAL_DESIGNER" -> "Electrical Designer";
            case "SOURCING" -> "Sourcing";
            case "SUPPLIERS" -> "Suppliers";
            case "PURCHASE" -> "Purchase";
            case "RECEIVING_STORE" -> "Receiving / Store";
            case "MECHANICAL_ASSEMBLY" -> "Mechanical Assembly";
            case "ELECTRICAL_ASSEMBLY" -> "Electrical Assembly";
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
        roles.put("PURCHASE", Set.of(
                "PROJECT_READ", "PURCHASE_COMPONENTS_READ", "PURCHASE_COMPONENTS_UPDATE"));
        roles.put("SOURCING", Set.of(
                "PROJECT_READ", "SOURCING_SUPPLIER_MANAGE", "SOURCING_QUOTE_MANAGE",
                "SOURCING_COST_MANAGE", "SOURCING_PURCHASE_MANAGE",
                "PURCHASE_COMPONENTS_READ", "PURCHASE_COMPONENTS_UPDATE",
                "MANUFACTURING_COMPONENTS_READ", "MANUFACTURING_COMPONENTS_UPDATE"));
        roles.put("SUPPLIERS", Set.of("SOURCING_SUPPLIER_MANAGE"));
        roles.put("RECEIVING_STORE", Set.of(
                "PROJECT_READ", "RECEIVING_READ", "RECEIVING_MANAGE", "PARTS_READ",
                "STORE_RECEIPT_READ", "STORE_RECEIPT_MANAGE", "STORE_UPDATE",
                "ELECTRICAL_RECEIVING_READ", "ELECTRICAL_RECEIVING_UPDATE"));
        roles.put("QUALITY", Set.of(
                "PROJECT_READ", "PROJECT_QUALITY_READ", "PROJECT_QUALITY_UPDATE",
                "ELECTRICAL_QUALITY_READ", "ELECTRICAL_QUALITY_UPDATE"));
        roles.put("MECHANICAL_ASSEMBLY", Set.of(
                "PROJECT_READ", "ASSEMBLY_READ", "ASSEMBLY_PROGRESS_UPDATE", "PARTS_READ"));
        roles.put("ELECTRICAL_ASSEMBLY", Set.of(
                "PROJECT_READ", "ELECTRICAL_READ", "ELECTRICAL_UPDATE"));
        roles.put("CONTROLS", Set.of("PROJECT_READ", "CONTROLS_TASK_MANAGE", "CONTROLS_TASK_UPDATE"));
        return roles;
    }
}
