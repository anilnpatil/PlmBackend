package com.nextfirst.plm.sourcing.service;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.ApplicationArguments;

import com.nextfirst.plm.project.entity.Projects;
import com.nextfirst.plm.sourcing.entity.PurchaseOrderDiscipline;
import com.nextfirst.plm.sourcing.entity.PurchaseOrderDocument;
import com.nextfirst.plm.sourcing.entity.PurchaseOrderFlow;
import com.nextfirst.plm.sourcing.repository.PurchaseOrderDocumentRepository;

class PurchaseOrderStorageMigrationRunnerTest {
    @TempDir
    Path temporaryDirectory;

    @Test
    void migratesExistingPdfIntoItsProjectDisciplineAndWorkflowDirectory() throws Exception {
        Path legacyRoot = temporaryDirectory.resolve("legacy");
        Path storageRoot = temporaryDirectory.resolve("documents");
        Projects project = new Projects();
        project.setId(7L);
        project.setProjectNumber("600");

        PurchaseOrderDocument document = new PurchaseOrderDocument();
        document.setProject(project);
        document.setDiscipline(PurchaseOrderDiscipline.MECHANICAL);
        document.setWorkflowType(PurchaseOrderFlow.MANUFACTURING);
        document.setPoNumber("20260001");
        document.setFileName("PO-20260001.pdf");

        Path source = legacyRoot.resolve("7-600").resolve("MECHANICAL").resolve(document.getFileName());
        byte[] content = "existing purchase order pdf".getBytes();
        Files.createDirectories(source.getParent());
        Files.write(source, content);
        document.setStoragePath(source.toString());

        PurchaseOrderDocumentRepository repository = mock(PurchaseOrderDocumentRepository.class);
        when(repository.findAllByOrderByIdAsc()).thenReturn(List.of(document));
        when(repository.saveAndFlush(any(PurchaseOrderDocument.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));
        PurchaseOrderStorageMigrationRunner runner = new PurchaseOrderStorageMigrationRunner(
                repository, storageRoot.toString(), legacyRoot.toString());

        runner.run(mock(ApplicationArguments.class));
        runner.run(mock(ApplicationArguments.class));

        Path expected = storageRoot.resolve("600")
                .resolve("MECHANICAL")
                .resolve("SOURCING")
                .resolve(document.getFileName());
        assertEquals(expected.toString(), document.getStoragePath());
        assertArrayEquals(content, Files.readAllBytes(expected));
        assertFalse(Files.exists(source));
        verify(repository, times(1)).saveAndFlush(document);
    }
}
