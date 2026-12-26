package com.vibhavya.openproject.dashboard.security;

import java.util.Set;

public record DashboardUserPrincipal(
        long opUserId,
        String login,
        String fullName,
        boolean globalAdmin,
        Set<Long> allowedProjectIds
) {
    public boolean canAccessProject(Long projectId) {
        if (projectId == null) {
            return false;
        }
        return globalAdmin || allowedProjectIds.contains(projectId);
    }
}
