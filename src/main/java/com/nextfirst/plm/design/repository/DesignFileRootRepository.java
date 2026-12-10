package com.nextfirst.plm.design.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.nextfirst.plm.design.entity.DesignFileRoot;
import com.nextfirst.plm.design.entity.DesignFileRootType;

public interface DesignFileRootRepository extends JpaRepository<DesignFileRoot, Long> {
    List<DesignFileRoot> findByProjectIdAndFolderTypeOrderById(Long projectId, DesignFileRootType folderType);
    Optional<DesignFileRoot> findByIdAndProjectIdAndFolderType(Long id, Long projectId, DesignFileRootType folderType);
    boolean existsByProjectIdAndFolderTypeAndPathIgnoreCase(Long projectId, DesignFileRootType folderType, String path);
}
