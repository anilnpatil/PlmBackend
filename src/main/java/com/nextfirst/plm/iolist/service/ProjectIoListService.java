package com.nextfirst.plm.iolist.service;

import java.util.List;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.parameters.P;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.nextfirst.plm.auth.service.AuthAuditService;
import com.nextfirst.plm.iolist.dto.ProjectIoListRequest;
import com.nextfirst.plm.iolist.dto.ProjectIoListResponse;
import com.nextfirst.plm.iolist.entity.ProjectIoList;
import com.nextfirst.plm.iolist.repository.ProjectIoListRepository;
import com.nextfirst.plm.project.entity.Projects;
import com.nextfirst.plm.project.exception.ProjectNotFoundException;
import com.nextfirst.plm.project.repository.ProjectRepository;

@Service
public class ProjectIoListService {
    private static final int MAX_ROWS = 1000;
    private static final int MAX_COLUMNS = 100;
    private static final int MAX_CELL_LENGTH = 10000;
    private static final int MAX_TOTAL_CHARACTERS = 2_000_000;

    private final ProjectIoListRepository ioListRepository;
    private final ProjectRepository projectRepository;
    private final AuthAuditService auditService;

    public ProjectIoListService(
            ProjectIoListRepository ioListRepository,
            ProjectRepository projectRepository,
            AuthAuditService auditService) {
        this.ioListRepository = ioListRepository;
        this.projectRepository = projectRepository;
        this.auditService = auditService;
    }

    @Transactional(readOnly = true)
    @PreAuthorize("@authorizationService.hasProjectPermission(authentication, #p0, 'ELECTRICAL_READ', 'ELECTRICAL_DESIGN') or "
            + "@authorizationService.hasProjectPermission(authentication, #p0, 'ELECTRICAL_UPDATE', 'ELECTRICAL_DESIGN')")
    public ProjectIoListResponse getIoList(@P("projectId") Long projectId) {
        requireProject(projectId);
        return ioListRepository.findByProjectId(projectId)
                .map(this::response)
                .orElseGet(() -> new ProjectIoListResponse(List.of(), null));
    }

    @Transactional
    @PreAuthorize("@authorizationService.hasProjectPermission(authentication, #p0, 'ELECTRICAL_UPDATE', 'ELECTRICAL_DESIGN')")
    public ProjectIoListResponse saveIoList(
            @P("projectId") Long projectId,
            ProjectIoListRequest request,
            Authentication authentication) {
        Projects project = requireProject(projectId);
        validateCells(request.cells());

        ProjectIoList ioList = ioListRepository.findByProjectId(projectId).orElseGet(ProjectIoList::new);
        ioList.setProject(project);
        ioList.setCells(request.cells());
        ioList.setUpdatedBy(authentication.getName());
        ioList = ioListRepository.save(ioList);
        auditService.record("PROJECT_IO_LIST_UPDATED", "PROJECT_IO_LIST",
                ioList.getId(), project.getProjectNumber());
        return response(ioList);
    }

    private void validateCells(List<List<String>> cells) {
        if (cells.isEmpty() || cells.size() > MAX_ROWS) {
            throw new IllegalArgumentException("The IO List must contain between 1 and " + MAX_ROWS + " rows.");
        }
        List<String> firstRow = cells.get(0);
        if (firstRow == null || firstRow.isEmpty() || firstRow.size() > MAX_COLUMNS) {
            throw new IllegalArgumentException("The IO List must contain between 1 and " + MAX_COLUMNS + " columns.");
        }

        int totalCharacters = 0;
        int columnCount = firstRow.size();
        for (List<String> row : cells) {
            if (row == null || row.size() != columnCount) {
                throw new IllegalArgumentException("All IO List rows must have the same number of columns.");
            }
            for (String cell : row) {
                if (cell == null || cell.length() > MAX_CELL_LENGTH) {
                    throw new IllegalArgumentException("IO List cells must contain no more than "
                            + MAX_CELL_LENGTH + " characters.");
                }
                totalCharacters += cell.length();
                if (totalCharacters > MAX_TOTAL_CHARACTERS) {
                    throw new IllegalArgumentException("The IO List contains too much text to save.");
                }
            }
        }
    }

    private Projects requireProject(Long projectId) {
        return projectRepository.findById(projectId)
                .orElseThrow(() -> new ProjectNotFoundException(projectId));
    }

    private ProjectIoListResponse response(ProjectIoList ioList) {
        return new ProjectIoListResponse(ioList.getCells(), ioList.getUpdatedAt());
    }
}
