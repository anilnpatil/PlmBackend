package com.nextfirst.plm.sourcing.service;

import java.io.IOException;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import com.nextfirst.plm.sourcing.entity.PurchaseOrderDocument;
import com.nextfirst.plm.sourcing.repository.PurchaseOrderDocumentRepository;

@Component
@Order(Ordered.LOWEST_PRECEDENCE)
public class PurchaseOrderStorageMigrationRunner implements ApplicationRunner {
    private static final Logger LOGGER = LoggerFactory.getLogger(PurchaseOrderStorageMigrationRunner.class);

    private final PurchaseOrderDocumentRepository documentRepository;
    private final Path storageRoot;
    private final Path migrationSourceRoot;

    public PurchaseOrderStorageMigrationRunner(
            PurchaseOrderDocumentRepository documentRepository,
            @Value("${plm.documents.storage-root:${user.home}/.nextfirst/documents}") String storageRoot,
            @Value("${plm.documents.migration-source-root:${user.home}/.nextfirst/documents}")
                    String migrationSourceRoot) {
        this.documentRepository = documentRepository;
        this.storageRoot = Path.of(storageRoot).toAbsolutePath().normalize();
        this.migrationSourceRoot = Path.of(migrationSourceRoot).toAbsolutePath().normalize();
    }

    @Override
    public void run(ApplicationArguments args) {
        for (PurchaseOrderDocument document : documentRepository.findAllByOrderByIdAsc()) {
            migrate(document);
        }
    }

    private void migrate(PurchaseOrderDocument document) {
        Path target = PurchaseOrderStoragePaths.directory(
                storageRoot, document.getProject(), document.getDiscipline(), document.getWorkflowType())
                .resolve(document.getFileName())
                .normalize();
        Path targetDirectory = target.getParent();
        if (!target.startsWith(targetDirectory) || !targetDirectory.startsWith(storageRoot)) {
            throw new IllegalStateException("The configured purchase order PDF path is invalid.");
        }

        Path source = Path.of(document.getStoragePath()).toAbsolutePath().normalize();
        if (!isAllowedSource(source)) {
            throw new IllegalStateException(
                    "Purchase order PDF is outside the configured migration source and storage roots: " + source);
        }
        if (source.equals(target)) {
            if (!Files.isRegularFile(target)) {
                throw new IllegalStateException("Purchase order PDF is missing: " + target);
            }
            return;
        }

        try {
            if (Files.isRegularFile(source)) {
                copyAtomically(source, target);
            } else if (!Files.isRegularFile(target)) {
                throw new IllegalStateException("Purchase order PDF is missing: " + source);
            }
            document.setStoragePath(target.toString());
            documentRepository.saveAndFlush(document);
            if (Files.exists(source)) {
                try {
                    Files.delete(source);
                } catch (IOException exception) {
                    LOGGER.warn("Migrated purchase order PDF but could not remove old file {}", source, exception);
                }
            }
            LOGGER.info("Migrated purchase order {} to {}", document.getPoNumber(), target);
        } catch (IOException exception) {
            throw new IllegalStateException(
                    "Unable to migrate purchase order PDF " + document.getPoNumber() + ".", exception);
        }
    }

    private boolean isAllowedSource(Path source) {
        if (!source.startsWith(storageRoot) && !source.startsWith(migrationSourceRoot)) {
            return false;
        }
        if (!Files.isRegularFile(source)) {
            return true;
        }
        try {
            Path realSource = source.toRealPath();
            return isWithinRealRoot(realSource, storageRoot) || isWithinRealRoot(realSource, migrationSourceRoot);
        } catch (IOException exception) {
            throw new IllegalStateException("Unable to validate the existing purchase order PDF path.", exception);
        }
    }

    private boolean isWithinRealRoot(Path file, Path root) throws IOException {
        return Files.exists(root) && file.startsWith(root.toRealPath());
    }

    private void copyAtomically(Path source, Path target) throws IOException {
        Files.createDirectories(target.getParent());
        Path temporaryPath = Files.createTempFile(target.getParent(), "po-migration-", ".tmp");
        try {
            Files.copy(source, temporaryPath, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.COPY_ATTRIBUTES);
            try {
                Files.move(
                        temporaryPath, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException exception) {
                Files.move(temporaryPath, target, StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            Files.deleteIfExists(temporaryPath);
        }
    }
}
