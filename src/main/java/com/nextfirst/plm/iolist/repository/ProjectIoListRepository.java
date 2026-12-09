package com.nextfirst.plm.iolist.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.nextfirst.plm.iolist.entity.ProjectIoList;

public interface ProjectIoListRepository extends JpaRepository<ProjectIoList, Long> {
    Optional<ProjectIoList> findByProjectId(Long projectId);
}
