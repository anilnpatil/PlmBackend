package com.nextfirst.plm.auth.service;

import java.util.Locale;
import java.util.Map;
import java.util.Set;

import com.nextfirst.plm.auth.entity.AreaAccessLevel;

final class ProjectAreaPermissionPolicy {
    private static final AreaPolicy ELECTRICAL_POLICY = new AreaPolicy(
            Set.of("ELECTRICAL_READ"),
            Set.of("ELECTRICAL_UPDATE"));
    private static final AreaPolicy PROJECT_STOCK_POLICY = new AreaPolicy(
            Set.of("PROJECT_STOCK_READ", "STORE_RECEIPT_READ"),
            Set.of("PROJECT_STOCK_UPDATE", "STORE_RECEIPT_MANAGE", "STORE_UPDATE"));

    private static final Map<String, AreaPolicy> POLICIES = Map.ofEntries(
            Map.entry("DESIGN", new AreaPolicy(
                    Set.of("DESIGN_READ", "PARTS_READ", "ASSEMBLY_READ"),
                    Set.of("DESIGN_CREATE", "DESIGN_UPDATE", "DESIGN_SUBMIT",
                            "PARTS_CREATE", "PARTS_UPDATE", "ASSEMBLY_CREATE", "ASSEMBLY_UPDATE"))),
            Map.entry("PURCHASE", new AreaPolicy(
                    Set.of("PURCHASE_COMPONENTS_READ"),
                    Set.of("PURCHASE_COMPONENTS_UPDATE", "SOURCING_SUPPLIER_MANAGE",
                            "SOURCING_QUOTE_MANAGE", "SOURCING_COST_MANAGE", "SOURCING_PURCHASE_MANAGE"))),
            Map.entry("MANUFACTURING", new AreaPolicy(
                    Set.of("MANUFACTURING_COMPONENTS_READ"),
                    Set.of("MANUFACTURING_COMPONENTS_UPDATE", "SOURCING_SUPPLIER_MANAGE",
                            "SOURCING_QUOTE_MANAGE", "SOURCING_COST_MANAGE", "SOURCING_PURCHASE_MANAGE"))),
            Map.entry("SOURCING", new AreaPolicy(
                    Set.of("MANUFACTURING_COMPONENTS_READ"),
                    Set.of("MANUFACTURING_COMPONENTS_UPDATE",
                            "SOURCING_SUPPLIER_MANAGE", "SOURCING_QUOTE_MANAGE",
                            "SOURCING_COST_MANAGE", "SOURCING_PURCHASE_MANAGE"))),
            Map.entry("STOCK", PROJECT_STOCK_POLICY),
            Map.entry("STORE", new AreaPolicy(
                    Set.of("STORE_RECEIPT_READ"),
                    Set.of("STORE_RECEIPT_MANAGE", "STORE_UPDATE"))),
            Map.entry("RECEIVING", new AreaPolicy(
                    Set.of("RECEIVING_READ"),
                    Set.of("RECEIVING_MANAGE"))),
            Map.entry("QUALITY", new AreaPolicy(
                    Set.of("PROJECT_QUALITY_READ"),
                    Set.of("PROJECT_QUALITY_UPDATE"))),
            Map.entry("ELECTRICAL_DESIGN", ELECTRICAL_POLICY),
            Map.entry("ELECTRICAL_PURCHASE", new AreaPolicy(
                    Set.of("PURCHASE_COMPONENTS_READ"),
                    Set.of("PURCHASE_COMPONENTS_UPDATE"))),
            Map.entry("ELECTRICAL_RECEIVING", new AreaPolicy(
                    Set.of("ELECTRICAL_RECEIVING_READ"),
                    Set.of("ELECTRICAL_RECEIVING_UPDATE"))),
            Map.entry("ELECTRICAL_QUALITY", new AreaPolicy(
                    Set.of("ELECTRICAL_QUALITY_READ"),
                    Set.of("ELECTRICAL_QUALITY_UPDATE"))),
            Map.entry("ELECTRICAL_MANUFACTURING", new AreaPolicy(
                    Set.of("MANUFACTURING_COMPONENTS_READ"),
                    Set.of("MANUFACTURING_COMPONENTS_UPDATE", "SOURCING_SUPPLIER_MANAGE",
                            "SOURCING_QUOTE_MANAGE", "SOURCING_COST_MANAGE", "SOURCING_PURCHASE_MANAGE"))),
            Map.entry("ELECTRICAL_STOCK", PROJECT_STOCK_POLICY),
            Map.entry("ELECTRICAL_ASSEMBLY", ELECTRICAL_POLICY),
            Map.entry("CONTROLS", new AreaPolicy(
                    Set.of("CONTROLS_TASK_READ"),
                    Set.of("CONTROLS_TASK_MANAGE", "CONTROLS_TASK_UPDATE"))),
            Map.entry("ASSEMBLY", new AreaPolicy(
                    Set.of("ASSEMBLY_READ"),
                    Set.of("ASSEMBLY_UPDATE", "ASSEMBLY_PROGRESS_UPDATE"))),
            Map.entry("MECHANICAL_ASSEMBLY", new AreaPolicy(
                    Set.of("ASSEMBLY_READ"),
                    Set.of("ASSEMBLY_UPDATE", "ASSEMBLY_PROGRESS_UPDATE"))),
            Map.entry("RECEIVING_STORE", new AreaPolicy(
                    Set.of("RECEIVING_READ", "STORE_RECEIPT_READ", "ELECTRICAL_RECEIVING_READ"),
                    Set.of("RECEIVING_MANAGE", "STORE_RECEIPT_MANAGE", "STORE_UPDATE",
                            "ELECTRICAL_RECEIVING_UPDATE"))));

    private ProjectAreaPermissionPolicy() {}

    static boolean supports(String areaCode, String permissionCode, AreaAccessLevel accessLevel) {
        AreaPolicy policy = POLICIES.get(normalize(areaCode));
        if (policy == null) {
            return false;
        }
        String permission = normalize(permissionCode);
        return policy.readPermissions().contains(permission)
                || (accessLevel == AreaAccessLevel.READ_WRITE && policy.writePermissions().contains(permission));
    }

    static boolean hasWritePermission(Set<String> rolePermissions, String areaCode) {
        AreaPolicy policy = POLICIES.get(normalize(areaCode));
        return policy != null && policy.writePermissions().stream().anyMatch(rolePermissions::contains);
    }

    static boolean hasReadPermission(Set<String> rolePermissions, String areaCode) {
        AreaPolicy policy = POLICIES.get(normalize(areaCode));
        return policy != null && policy.readPermissions().stream().anyMatch(rolePermissions::contains);
    }

    private static String normalize(String value) {
        return value == null ? "" : value.trim().toUpperCase(Locale.ROOT);
    }

    private record AreaPolicy(Set<String> readPermissions, Set<String> writePermissions) {}
}
