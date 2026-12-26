package com.vibhavya.openproject.dashboard.security;

import com.vibhavya.openproject.dashboard.rbac.OpenProjectRbacRepository;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.context.annotation.Profile;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.List;
import java.util.Set;

@Component
@Profile({"local", "docker"})
public class LocalDevUserFilter extends OncePerRequestFilter {

    private final OpenProjectRbacRepository rbacRepository;

    public LocalDevUserFilter(OpenProjectRbacRepository rbacRepository) {
        this.rbacRepository = rbacRepository;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        if (SecurityContextHolder.getContext().getAuthentication() == null) {
            String devLogin = request.getHeader("X-Dev-User");
            if (devLogin == null || devLogin.isBlank()) {
                devLogin = request.getParameter("devUser");
            }
            if (devLogin == null || devLogin.isBlank()) {
                devLogin = "Shiva.M"; // Replace with your exact admin login from public.users
            }

            rbacRepository.findActiveUserByLogin(devLogin).ifPresent(userInfo -> {
                Set<Long> allowedProjects = rbacRepository.getAllowedProjectIds(userInfo.id(), userInfo.admin());
                DashboardUserPrincipal principal = new DashboardUserPrincipal(
                        userInfo.id(),
                        userInfo.login(),
                        userInfo.fullName(),
                        userInfo.admin(),
                        allowedProjects
                );

                var authorities = userInfo.admin()
                        ? List.of(new SimpleGrantedAuthority("ROLE_ADMIN"), new SimpleGrantedAuthority("ROLE_USER"))
                        : List.of(new SimpleGrantedAuthority("ROLE_USER"));

                var auth = new UsernamePasswordAuthenticationToken(principal, null, authorities);
                SecurityContextHolder.getContext().setAuthentication(auth);
            });
        }

        filterChain.doFilter(request, response);
    }
}

