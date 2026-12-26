package com.vibhavya.openproject.dashboard.security;

import com.vibhavya.openproject.dashboard.rbac.OpenProjectRbacRepository;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.client.userinfo.DefaultOAuth2UserService;
import org.springframework.security.oauth2.client.userinfo.OAuth2UserRequest;
import org.springframework.security.oauth2.client.userinfo.OAuth2UserService;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.core.user.DefaultOAuth2User;
import org.springframework.security.oauth2.core.user.OAuth2User;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.security.config.Customizer;

@Configuration
@EnableWebSecurity
@EnableMethodSecurity
public class SecurityConfig {

    private final LocalDevUserFilter localDevUserFilter;
    private final OpenProjectRbacRepository rbacRepository;
    private final String authMode;

    public SecurityConfig(ObjectProvider<LocalDevUserFilter> localDevUserFilterProvider,
                          OpenProjectRbacRepository rbacRepository,
                          @Value("${app.auth.mode:oauth2}") String authMode) {
        this.localDevUserFilter = localDevUserFilterProvider.getIfAvailable();
        this.rbacRepository = rbacRepository;
        this.authMode = authMode;
    }



    @Bean
    public SecurityFilterChain securityFilterChain(
            HttpSecurity http,
            Environment env,
            ObjectProvider<LocalDevUserFilter> localDevUserFilterProvider) throws Exception {

        boolean isDevProfile = env.acceptsProfiles(Profiles.of("local", "docker"));

        http.csrf(csrf -> csrf.disable())
            .authorizeHttpRequests(auth -> {
                auth.requestMatchers("/", "/index.html", "/styles.css", "/project-selector.js", "/app.js", "/images/**").permitAll();
                if (isDevProfile) {
                    auth.anyRequest().permitAll();
                } else {
                    auth.anyRequest().authenticated();
                }
            });

        LocalDevUserFilter devFilter = localDevUserFilterProvider.getIfAvailable();
        if (isDevProfile && devFilter != null) {
            http.addFilterBefore(devFilter, UsernamePasswordAuthenticationFilter.class);
        } else {
            http.oauth2Login(Customizer.withDefaults());
        }

        return http.build();
    }


    @Bean
    public OAuth2UserService<OAuth2UserRequest, OAuth2User> openProjectOAuth2UserService() {
        DefaultOAuth2UserService delegate = new DefaultOAuth2UserService();
        return userRequest -> {
            OAuth2User oauth2User = delegate.loadUser(userRequest);
            String login = oauth2User.getAttribute("login");

            var userInfo = rbacRepository.findActiveUserByLogin(login)
                    .orElseThrow(() -> new OAuth2AuthenticationException("OpenProject user not found or inactive: " + login));

            Set<Long> allowedProjects = rbacRepository.getAllowedProjectIds(userInfo.id(), userInfo.admin());
            DashboardUserPrincipal principal = new DashboardUserPrincipal(
                    userInfo.id(),
                    userInfo.login(),
                    userInfo.fullName(),
                    userInfo.admin(),
                    allowedProjects
            );

            Map<String, Object> enrichedAttributes = new HashMap<>(oauth2User.getAttributes());
            enrichedAttributes.put("dashboardPrincipal", principal);

            var authorities = userInfo.admin()
                    ? List.of(new SimpleGrantedAuthority("ROLE_ADMIN"), new SimpleGrantedAuthority("ROLE_USER"))
                    : List.of(new SimpleGrantedAuthority("ROLE_USER"));

            return new DefaultOAuth2User(authorities, enrichedAttributes, "login");
        };
    }
}