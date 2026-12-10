package com.nextfirst.plm.electrical.controller;

import java.nio.charset.StandardCharsets;
import java.nio.file.Path;

import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.MediaTypeFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.parameters.P;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.nextfirst.plm.design.dto.DesignFileBrowserResponse;
import com.nextfirst.plm.design.dto.DesignFileRootRequest;
import com.nextfirst.plm.design.dto.DesignFileRootResponse;
import com.nextfirst.plm.design.dto.DesignFileRootsResponse;
import com.nextfirst.plm.design.service.DesignFileService;
import com.nextfirst.plm.electrical.dto.ElectricalAssemblyRequest;
import com.nextfirst.plm.electrical.dto.ElectricalPartRequest;
import com.nextfirst.plm.electrical.dto.ElectricalPartResponse;
import com.nextfirst.plm.electrical.dto.ElectricalWorkspaceResponse;
import com.nextfirst.plm.electrical.service.ElectricalRegisterService;

import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/projects/{projectId}/electrical")
public class ElectricalController {
    private final ElectricalRegisterService registerService;
    private final DesignFileService fileService;

    public ElectricalController(
            ElectricalRegisterService registerService,
            DesignFileService fileService) {
        this.registerService = registerService;
        this.fileService = fileService;
    }

    @GetMapping({"", "/workspace"})
    public ElectricalWorkspaceResponse workspace(
            @P("projectId") @PathVariable Long projectId,
            Authentication authentication) {
        return registerService.workspace(projectId, authentication);
    }

    @GetMapping("/file-roots")
    public DesignFileRootsResponse listFileRoots(
            @P("projectId") @PathVariable Long projectId,
            Authentication authentication) {
        return fileService.listRootsForElectrical(projectId, authentication);
    }

    @PostMapping("/file-roots")
    @ResponseStatus(HttpStatus.CREATED)
    public DesignFileRootResponse addFileRoot(
            @P("projectId") @PathVariable Long projectId,
            @Valid @RequestBody DesignFileRootRequest request,
            Authentication authentication) {
        return fileService.addElectricalRoot(projectId, request, authentication);
    }

    @DeleteMapping("/file-roots/{rootId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void removeFileRoot(
            @P("projectId") @PathVariable Long projectId,
            @PathVariable Long rootId) {
        fileService.removeElectricalRoot(projectId, rootId);
    }

    @GetMapping("/file-browser")
    public DesignFileBrowserResponse browseElectricalFiles(
            @P("projectId") @PathVariable Long projectId,
            @RequestParam Long rootId,
            @RequestParam(defaultValue = "") String path) {
        return fileService.browseForElectrical(projectId, rootId, path);
    }

    @GetMapping("/parts/{partId}/file")
    public ResponseEntity<Resource> openPartFile(
            @P("projectId") @PathVariable Long projectId,
            @PathVariable Long partId) {
        return partFile(projectId, partId, false);
    }

    @GetMapping("/parts/{partId}/file/download")
    public ResponseEntity<Resource> downloadPartFile(
            @P("projectId") @PathVariable Long projectId,
            @PathVariable Long partId) {
        return partFile(projectId, partId, true);
    }

    @PostMapping("/assemblies")
    @ResponseStatus(HttpStatus.CREATED)
    public void createAssembly(
            @P("projectId") @PathVariable Long projectId,
            @Valid @RequestBody ElectricalAssemblyRequest request,
            Authentication authentication) {
        registerService.createAssembly(projectId, request, authentication);
    }

    @PutMapping("/assemblies/{assemblyId}")
    public void updateAssembly(
            @P("projectId") @PathVariable Long projectId,
            @PathVariable Long assemblyId,
            @Valid @RequestBody ElectricalAssemblyRequest request) {
        registerService.updateAssembly(projectId, assemblyId, request);
    }

    @DeleteMapping("/assemblies/{assemblyId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteAssembly(
            @P("projectId") @PathVariable Long projectId,
            @PathVariable Long assemblyId,
            Authentication authentication) {
        registerService.deleteAssembly(projectId, assemblyId, authentication);
    }

    @PostMapping("/parts")
    @ResponseStatus(HttpStatus.CREATED)
    public ElectricalPartResponse createPart(
            @P("projectId") @PathVariable Long projectId,
            @Valid @RequestBody ElectricalPartRequest request,
            Authentication authentication) {
        return registerService.createPart(projectId, request, authentication);
    }

    @PutMapping("/parts/{partId}")
    public ElectricalPartResponse updatePart(
            @P("projectId") @PathVariable Long projectId,
            @PathVariable Long partId,
            @Valid @RequestBody ElectricalPartRequest request,
            Authentication authentication) {
        return registerService.updatePart(projectId, partId, request, authentication);
    }

    @DeleteMapping("/parts/{partId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deletePart(
            @P("projectId") @PathVariable Long projectId,
            @PathVariable Long partId,
            Authentication authentication) {
        registerService.deletePart(projectId, partId, authentication);
    }

    private ResponseEntity<Resource> partFile(Long projectId, Long partId, boolean download) {
        String filePath = registerService.partFilePath(projectId, partId);
        Path path = fileService.getElectricalFile(projectId, filePath);
        FileSystemResource resource = new FileSystemResource(path);
        ContentDisposition disposition = (download
                ? ContentDisposition.attachment()
                : ContentDisposition.inline())
                .filename(path.getFileName().toString(), StandardCharsets.UTF_8)
                .build();
        return ResponseEntity.ok()
                .contentType(MediaTypeFactory.getMediaType(resource).orElse(MediaType.APPLICATION_OCTET_STREAM))
                .header(HttpHeaders.CONTENT_DISPOSITION, disposition.toString())
                .body(resource);
    }
}
