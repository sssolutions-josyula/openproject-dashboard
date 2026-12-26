package com.vibhavya.openproject.dashboard.controller;

import com.vibhavya.openproject.dashboard.security.DashboardUserPrincipal;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.core.user.OAuth2User;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
public class UserProfileController {

    @GetMapping("/me")
    public DashboardUserPrincipal getCurrentUser(Authentication authentication) {
        if (authentication.getPrincipal() instanceof DashboardUserPrincipal principal) {
            return principal;
        }
        if (authentication.getPrincipal() instanceof OAuth2User oauth2User) {
            return oauth2User.getAttribute("dashboardPrincipal");
        }
        throw new IllegalStateException("Unsupported authentication principal");
    }
}
