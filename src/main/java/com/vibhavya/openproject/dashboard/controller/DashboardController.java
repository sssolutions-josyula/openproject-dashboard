package com.vibhavya.openproject.dashboard.controller;

import com.vibhavya.openproject.dashboard.dto.DashboardDtos.DashboardSummaryResponse;
import com.vibhavya.openproject.dashboard.dto.DashboardDtos.ProjectOption;
import com.vibhavya.openproject.dashboard.security.DashboardUserPrincipal;
import com.vibhavya.openproject.dashboard.service.DashboardService;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.core.user.OAuth2User;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/dashboard")
public class DashboardController {

    private final DashboardService dashboardService;

    public DashboardController(DashboardService dashboardService) {
        this.dashboardService = dashboardService;
    }

    @GetMapping("/projects")
    public List<ProjectOption> listProjects(Authentication authentication) {
        DashboardUserPrincipal user = extractPrincipal(authentication);
        return dashboardService.getAccessibleProjects(user.allowedProjectIds());
    }

    @GetMapping("/projects/{projectId}/summary")
    @PreAuthorize("@opRbac.canViewProject(#projectId, authentication)")
    public DashboardSummaryResponse getSummary(@PathVariable long projectId, Authentication authentication) {
        DashboardUserPrincipal user = extractPrincipal(authentication);
        return dashboardService.getProjectDashboard(projectId, user.allowedProjectIds());
    }

    private DashboardUserPrincipal extractPrincipal(Authentication authentication) {
        if (authentication.getPrincipal() instanceof DashboardUserPrincipal principal) {
            return principal;
        }
        if (authentication.getPrincipal() instanceof OAuth2User oauth2User) {
            return oauth2User.getAttribute("dashboardPrincipal");
        }
        throw new IllegalStateException("Unsupported principal");
    }
}
