package com.vibhavya.openproject.dashboard.security;

import com.vibhavya.openproject.dashboard.rbac.OpenProjectRbacRepository;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Component;

@Component("opRbac")
public class OpRbacEvaluator {

    private final OpenProjectRbacRepository rbacRepository;

    public OpRbacEvaluator(OpenProjectRbacRepository rbacRepository) {
        this.rbacRepository = rbacRepository;
    }

    public boolean canViewProject(Long projectId, Authentication authentication) {
        if (authentication == null || !(authentication.getPrincipal() instanceof DashboardUserPrincipal user)) {
            return false;
        }
        return user.canAccessProject(projectId);
    }

    public boolean canTriggerSync(Long projectId, Authentication authentication) {
        if (!canViewProject(projectId, authentication)) {
            return false;
        }
        DashboardUserPrincipal user = (DashboardUserPrincipal) authentication.getPrincipal();
        if (user.globalAdmin()) {
            return true;
        }
        return rbacRepository.getProjectRoleNames(user.opUserId(), projectId)
                .stream()
                .anyMatch(role -> role.equalsIgnoreCase("Project admin") || role.equalsIgnoreCase("Manager"));
    }
}
