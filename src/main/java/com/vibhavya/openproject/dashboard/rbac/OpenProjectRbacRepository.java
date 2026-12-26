package com.vibhavya.openproject.dashboard.rbac;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

@Repository
public class OpenProjectRbacRepository {

    private final JdbcTemplate jdbcTemplate;

    public OpenProjectRbacRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public record OpUserInfo(long id, String login, String fullName, boolean admin) {}

    public Optional<OpUserInfo> findActiveUserById(long opUserId) {
        String sql = """
            SELECT id, login, TRIM(COALESCE(firstname, '') || ' ' || COALESCE(lastname, '')) AS full_name, COALESCE(admin, false) AS admin
            FROM public.users
            WHERE id = ? AND status = 1 AND type = 'User'
            """;
        List<OpUserInfo> users = jdbcTemplate.query(sql, (rs, rowNum) -> new OpUserInfo(
                rs.getLong("id"),
                rs.getString("login"),
                rs.getString("full_name"),
                rs.getBoolean("admin")
        ), opUserId);
        return users.stream().findFirst();
    }

    public Optional<OpUserInfo> findActiveUserByLogin(String login) {
        String sql = """
            SELECT id, login, TRIM(COALESCE(firstname, '') || ' ' || COALESCE(lastname, '')) AS full_name, COALESCE(admin, false) AS admin
            FROM public.users
            WHERE LOWER(login) = LOWER(?) AND status = 1 AND type = 'User'
            """;
        List<OpUserInfo> users = jdbcTemplate.query(sql, (rs, rowNum) -> new OpUserInfo(
                rs.getLong("id"),
                rs.getString("login"),
                rs.getString("full_name"),
                rs.getBoolean("admin")
        ), login);
        return users.stream().findFirst();
    }

    public Set<Long> getAllowedProjectIds(long opUserId, boolean isGlobalAdmin) {
        if (isGlobalAdmin) {
            String allSql = "SELECT id FROM public.projects WHERE active = true";
            return new HashSet<>(jdbcTemplate.queryForList(allSql, Long.class));
        }

        String sql = """
            SELECT DISTINCT p.id
            FROM public.projects p
            LEFT JOIN public.members m ON m.project_id = p.id AND m.user_id = ?
            WHERE p.active = true
              AND (m.id IS NOT NULL OR p.public = true)
            """;
        return new HashSet<>(jdbcTemplate.queryForList(sql, Long.class, opUserId));
    }

    public List<String> getProjectRoleNames(long opUserId, long projectId) {
        String sql = """
            SELECT r.name
            FROM public.members m
            JOIN public.member_roles mr ON mr.member_id = m.id
            JOIN public.roles r ON r.id = mr.role_id
            WHERE m.user_id = ? AND m.project_id = ?
            """;
        return jdbcTemplate.queryForList(sql, String.class, opUserId, projectId);
    }
}
