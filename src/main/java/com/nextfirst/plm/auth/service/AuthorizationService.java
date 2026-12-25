package com.nextfirst.plm.auth.service;

import java.util.Collection;

import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.nextfirst.plm.auth.entity.AuthPermission;
import com.nextfirst.plm.auth.entity.AuthRole;
import com.nextfirst.plm.auth.entity.AuthUser;
import com.nextfirst.plm.auth.entity.AreaAccessLevel;
import com.nextfirst.plm.auth.entity.ProjectAssignment;
import com.nextfirst.plm.auth.repository.AuthUserRepository;
import com.nextfirst.plm.auth.repository.ProjectAssignmentRepository;

@Service("authorizationService")
public class AuthorizationService {
    private static final String SYSTEM_ADMIN = "SYSTEM_ADMIN";

    private final AuthUserRepository userRepository;
    private final ProjectAssignmentRepository assignmentRepository;

    public AuthorizationService(
            AuthUserRepository userRepository,
            ProjectAssignmentRepository assignmentRepository) {
        this.userRepository = userRepository;
        this.assignmentRepository = assignmentRepository;
    }

    @Transactional(readOnly = true)
    public boolean hasGlobalPermission(Authentication authentication, String permissionCode) {
        AuthUser user = findActiveUser(authentication);
        return user != null && (hasPermission(user.getRoles(), SYSTEM_ADMIN)
                || hasPermission(user.getRoles(), permissionCode));
    }

    @Transactional(readOnly = true)
    public boolean hasProjectPermission(
            Authentication authentication, Long projectId, String permissionCode, String functionalAreaCode) {
        AuthUser user = findActiveUser(authentication);
        if (user == null) {
            return false;
        }
        if (hasPermission(user.getRoles(), SYSTEM_ADMIN)) {
            return true;
        }
        ProjectAssignment assignment = assignmentRepository.findByProjectIdAndUserId(projectId, user.getId())
                .orElse(null);
        if (assignment == null) {
            return false;
        }
        if ("PROJECT_READ".equalsIgnoreCase(permissionCode) && functionalAreaCode == null
                && !assignment.getAreaAccessGrants().isEmpty()) {
            return true;
        }
        if (functionalAreaCode != null && !assignment.getAreaAccessGrants().isEmpty()) {
            return assignment.getAreaAccessGrants().stream()
                    .filter(grant -> grant.getArea().getCode().equalsIgnoreCase(functionalAreaCode)
                            || isSourcingAreaAlias(functionalAreaCode, grant.getArea().getCode())
                            || ("RECEIVING".equalsIgnoreCase(functionalAreaCode)
                                && grant.getArea().getCode().equalsIgnoreCase("RECEIVING_STORE"))
                            || ("ELECTRICAL_PURCHASE".equalsIgnoreCase(functionalAreaCode)
                                && grant.getArea().getCode().equalsIgnoreCase("PURCHASE"))
                            || ("STOCK".equalsIgnoreCase(functionalAreaCode)
                                && grant.getArea().getCode().equalsIgnoreCase("ELECTRICAL_STOCK"))
                            || ("ELECTRICAL_STOCK".equalsIgnoreCase(functionalAreaCode)
                                && grant.getArea().getCode().equalsIgnoreCase("STOCK"))
                            || ("ASSEMBLY".equalsIgnoreCase(functionalAreaCode)
                                && grant.getArea().getCode().equalsIgnoreCase("MECHANICAL_ASSEMBLY"))
                            || ("MECHANICAL_ASSEMBLY".equalsIgnoreCase(functionalAreaCode)
                                && grant.getArea().getCode().equalsIgnoreCase("ASSEMBLY")))
                    .anyMatch(grant -> ProjectAreaPermissionPolicy.supports(
                            functionalAreaCode, permissionCode, grant.getAccessLevel()));
        }
        if (hasPermission(assignment.getRoles(), permissionCode)) {
            return functionalAreaCode == null || hasAssignedArea(assignment, functionalAreaCode);
        }
        return functionalAreaCode != null
                && hasPermission(assignment.getRoles(), "PROJECT_READ")
                && hasAssignedArea(assignment, functionalAreaCode)
                && ProjectAreaPermissionPolicy.supports(
                        functionalAreaCode, permissionCode, AreaAccessLevel.READ_ONLY);
    }

    @Transactional(readOnly = true)
    public boolean hasAnyProjectPermission(Authentication authentication, String permissionCode) {
        AuthUser user = findActiveUser(authentication);
        if (user == null) {
            return false;
        }
        if (hasPermission(user.getRoles(), SYSTEM_ADMIN)
                || assignmentRepository.countByUserIdAndPermissionCode(user.getId(), permissionCode) > 0) {
            return true;
        }
        if ("PROJECT_READ".equalsIgnoreCase(permissionCode)
                && assignmentRepository.countByUserIdWithAreaAccess(user.getId()) > 0) {
            return true;
        }
        return assignmentRepository.findAreaAccessGrantsByUserId(user.getId()).stream()
                .anyMatch(grant -> ProjectAreaPermissionPolicy.supports(
                        grant.getArea().getCode(), permissionCode, grant.getAccessLevel()));
    }

    @Transactional(readOnly = true)
    public Long currentUserId(Authentication authentication) {
        AuthUser user = findActiveUser(authentication);
        return user == null ? null : user.getId();
    }

    @Transactional(readOnly = true)
    public boolean isSystemAdmin(Authentication authentication) {
        AuthUser user = findActiveUser(authentication);
        return user != null && hasPermission(user.getRoles(), SYSTEM_ADMIN);
    }

    private AuthUser findActiveUser(Authentication authentication) {
        if (authentication == null || authentication.getName() == null) {
            return null;
        }
        return userRepository.findByEmailIgnoreCase(authentication.getName())
                .filter(AuthUser::isActive)
                .orElse(null);
    }

    private boolean hasPermission(Collection<AuthRole> roles, String permissionCode) {
        return roles.stream()
                .flatMap(role -> role.getPermissions().stream())
                .map(AuthPermission::getCode)
                .anyMatch(code -> code.equalsIgnoreCase(permissionCode));
    }

    private boolean hasAssignedArea(ProjectAssignment assignment, String functionalAreaCode) {
        return assignment.getFunctionalAreas().stream()
                .anyMatch(area -> area.getCode().equalsIgnoreCase(functionalAreaCode)
                        || isSourcingAreaAlias(functionalAreaCode, area.getCode())
                        || ("STOCK".equalsIgnoreCase(functionalAreaCode)
                            && area.getCode().equalsIgnoreCase("ELECTRICAL_STOCK"))
                        || ("ELECTRICAL_STOCK".equalsIgnoreCase(functionalAreaCode)
                            && area.getCode().equalsIgnoreCase("STOCK")));
    }

    private static boolean isSourcingAreaAlias(String requestedAreaCode, String assignedAreaCode) {
        return ("SOURCING".equalsIgnoreCase(assignedAreaCode)
                    && ("MANUFACTURING".equalsIgnoreCase(requestedAreaCode)
                        || "ELECTRICAL_MANUFACTURING".equalsIgnoreCase(requestedAreaCode)))
                || ("SOURCING".equalsIgnoreCase(requestedAreaCode)
                    && "MANUFACTURING".equalsIgnoreCase(assignedAreaCode));
    }
}
