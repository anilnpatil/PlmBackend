package com.nextfirst.plm.sourcing.service;

import java.nio.file.Path;

import com.nextfirst.plm.project.entity.Projects;
import com.nextfirst.plm.sourcing.entity.PurchaseOrderDiscipline;
import com.nextfirst.plm.sourcing.entity.PurchaseOrderFlow;

final class PurchaseOrderStoragePaths {
    private PurchaseOrderStoragePaths() {
    }

    static Path directory(
            Path storageRoot,
            Projects project,
            PurchaseOrderDiscipline discipline,
            PurchaseOrderFlow workflowType) {
        Path root = storageRoot.toAbsolutePath().normalize();
        String projectFolder = project.getProjectNumber().replaceAll("[^A-Za-z0-9._-]", "_");
        Path directory = root.resolve(projectFolder)
                .resolve(discipline.name())
                .resolve(workflowFolder(workflowType))
                .normalize();
        if (!directory.startsWith(root)) {
            throw new IllegalStateException("The configured document path is invalid.");
        }
        return directory;
    }

    private static String workflowFolder(PurchaseOrderFlow workflowType) {
        return workflowType == PurchaseOrderFlow.PURCHASE ? "PURCHASE" : "SOURCING";
    }
}
