package com.vibhavya.openproject.dashboard.repository;

import com.vibhavya.openproject.dashboard.dto.DashboardDtos.*;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.Collections;
import java.util.List;
import java.util.Set;

@Repository
public class DashboardRepository {

    private final NamedParameterJdbcTemplate jdbc;

    public DashboardRepository(NamedParameterJdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public List<ProjectOption> findAccessibleProjects(Set<Long> allowedProjectIds) {
        if (allowedProjectIds == null || allowedProjectIds.isEmpty()) {
            return Collections.emptyList();
        }
        String sql = """
            SELECT id, name, parent_id
            FROM public.projects
            WHERE active = true
              AND id IN (:allowedIds)
             ORDER BY LOWER(name) ASC
            """;
        var params = new MapSqlParameterSource("allowedIds", allowedProjectIds);
        return jdbc.query(sql, params, (rs, rowNum) -> new ProjectOption(
                rs.getLong("id"),
                rs.getString("name"),
                rs.getObject("parent_id", Long.class)
        ));
    }

    public List<Long> findProjectTreeIds(long rootProjectId, Set<Long> allowedProjectIds) {
        if (allowedProjectIds == null || allowedProjectIds.isEmpty()) {
            return Collections.emptyList();
        }
        String sql = """
            WITH RECURSIVE project_tree AS (
                SELECT id FROM public.projects WHERE id = :rootId AND active = true
                UNION ALL
                SELECT p.id FROM public.projects p
                INNER JOIN project_tree pt ON p.parent_id = pt.id
                WHERE p.active = true
            )
            SELECT id FROM project_tree WHERE id IN (:allowedIds)
            """;
        var params = new MapSqlParameterSource()
                .addValue("rootId", rootProjectId)
                .addValue("allowedIds", allowedProjectIds);
        return jdbc.queryForList(sql, params, Long.class);
    }

    public String findProjectName(long projectId) {
        String sql = "SELECT name FROM public.projects WHERE id = :id";
        return jdbc.queryForObject(sql, new MapSqlParameterSource("id", projectId), String.class);
    }

    public List<SubprojectRollup> fetchSubprojectRollups(List<Long> scopedProjectIds) {
        if (scopedProjectIds == null || scopedProjectIds.isEmpty()) {
            return Collections.emptyList();
        }
        String sql = """
            SELECT
                p.id AS project_id,
                p.name AS project_name,
                COUNT(wp.id) FILTER (WHERE t.name IN ('Epic', 'Feature', 'User story') AND s.name = 'New') AS new_count,
                COUNT(wp.id) FILTER (WHERE t.name IN ('Epic', 'Feature', 'User story') AND s.name = 'Not Started') AS not_started_count,
                COUNT(wp.id) FILTER (WHERE t.name IN ('Epic', 'Feature', 'User story') AND s.name = 'OnTime') AS on_time_count,
                COUNT(wp.id) FILTER (WHERE t.name IN ('Epic', 'Feature', 'User story') AND s.name = 'Delayed') AS delayed_count,
                COUNT(wp.id) FILTER (WHERE t.name IN ('Epic', 'Feature', 'User story') AND s.name = 'Completed') AS completed_count,
                COUNT(wp.id) FILTER (WHERE t.name IN ('Epic', 'Feature', 'User story') AND s.name = 'Closed') AS closed_count,
                COUNT(wp.id) FILTER (WHERE t.name IN ('Epic', 'Feature', 'User story') AND s.name = 'On hold') AS on_hold_count,
                COUNT(wp.id) FILTER (WHERE t.name IN ('Epic', 'Feature', 'User story') AND s.name = 'Rejected') AS rejected_count,
                COUNT(wp.id) FILTER (WHERE t.name IN ('Epic', 'Feature', 'User story') AND s.name = 'In progress') AS in_progress_count,
                COUNT(wp.id) FILTER (
                    WHERE t.name IN ('Epic', 'Feature', 'User story')
                      AND s.name IN ('New', 'Not Started', 'OnTime', 'Delayed', 'Completed', 'Closed', 'On hold', 'Rejected', 'In progress')
                ) AS total_items
            FROM public.projects p
            LEFT JOIN public.work_packages wp ON wp.project_id = p.id
            LEFT JOIN public.types t ON wp.type_id = t.id
            LEFT JOIN public.statuses s ON wp.status_id = s.id
            WHERE p.id IN (:projectIds)
            GROUP BY p.id, p.name
            ORDER BY LOWER(p.name) ASC
            """;
        var params = new MapSqlParameterSource("projectIds", scopedProjectIds);
        return jdbc.query(sql, params, (rs, rowNum) -> new SubprojectRollup(
                rs.getLong("project_id"),
                rs.getString("project_name"),
                rs.getLong("new_count"),
                rs.getLong("not_started_count"),
                rs.getLong("on_time_count"),
                rs.getLong("delayed_count"),
                rs.getLong("completed_count"),
                rs.getLong("closed_count"),
                rs.getLong("on_hold_count"),
                rs.getLong("rejected_count"),
                rs.getLong("in_progress_count"),
                rs.getLong("total_items")
        ));
    }

    public List<DailyTransition> fetchFiveDayTransitions(List<Long> scopedProjectIds) {
        if (scopedProjectIds == null || scopedProjectIds.isEmpty()) {
            return Collections.emptyList();
        }
        String sql = """
            WITH status_history AS (
                SELECT
                    j.journable_id AS wp_id,
                    j.created_at AS changed_at,
                    LAG(wpj.status_id) OVER (PARTITION BY j.journable_id ORDER BY j.version) AS old_status_id,
                    wpj.status_id AS new_status_id
                FROM public.journals j
                JOIN public.work_package_journals wpj ON j.data_id = wpj.id
                WHERE j.journable_type = 'WorkPackage'
            )
            SELECT
                DATE(sh.changed_at AT TIME ZONE 'Asia/Kolkata') AS transition_date,
                COALESCE(s_old.name, 'Created') AS from_status,
                s_new.name AS to_status,
                COUNT(*) AS transition_count
            FROM status_history sh
            JOIN public.work_packages wp ON wp.id = sh.wp_id
            JOIN public.types t ON wp.type_id = t.id
            LEFT JOIN public.statuses s_old ON sh.old_status_id = s_old.id
            JOIN public.statuses s_new ON sh.new_status_id = s_new.id
            WHERE sh.old_status_id IS DISTINCT FROM sh.new_status_id
              AND DATE(sh.changed_at AT TIME ZONE 'Asia/Kolkata') >= (NOW() AT TIME ZONE 'Asia/Kolkata')::date - INTERVAL '4 days'
              AND wp.project_id IN (:projectIds)
              AND t.name IN ('Epic', 'Feature', 'User story')
            GROUP BY transition_date, from_status, to_status
            ORDER BY transition_date ASC, transition_count DESC
            """;
        var params = new MapSqlParameterSource("projectIds", scopedProjectIds);
        return jdbc.query(sql, params, (rs, rowNum) -> new DailyTransition(
                rs.getObject("transition_date", LocalDate.class),
                rs.getString("from_status"),
                rs.getString("to_status"),
                rs.getLong("transition_count")
        ));
    }

    public List<WorkPackageItem> fetchWorkPackages(List<Long> scopedProjectIds) {
        if (scopedProjectIds == null || scopedProjectIds.isEmpty()) {
            return Collections.emptyList();
        }
        String sql = """
            SELECT
                wp.id,
                wp.parent_id,
                p.name AS project_name,
                t.name AS type_name,
                wp.subject,
                s.name AS status_name,
                NULLIF(TRIM(COALESCE(u.firstname, '') || ' ' || COALESCE(u.lastname, '')), '') AS assignee,
                wp.start_date,
                wp.due_date,
                COALESCE(wp.done_ratio, 0) AS done_ratio
            FROM public.work_packages wp
            JOIN public.projects p ON wp.project_id = p.id
            JOIN public.types t ON wp.type_id = t.id
            JOIN public.statuses s ON wp.status_id = s.id
            LEFT JOIN public.users u ON wp.assigned_to_id = u.id
            WHERE wp.project_id IN (:projectIds)
              AND s.name IN ('New', 'Not Started', 'OnTime', 'In progress', 'On hold', 'Delayed', 'Completed', 'Closed', 'Rejected')
            ORDER BY
                CASE t.name
                    WHEN 'Milestone' THEN 1
                    WHEN 'Epic' THEN 2
                    WHEN 'Feature' THEN 3
                    WHEN 'User story' THEN 4
                    ELSE 5
                END,
                wp.id
            """;
        var params = new MapSqlParameterSource("projectIds", scopedProjectIds);
        return jdbc.query(sql, params, (rs, rowNum) -> new WorkPackageItem(
                rs.getLong("id"),
                rs.getObject("parent_id", Long.class),
                rs.getString("project_name"),
                rs.getString("type_name"),
                rs.getString("subject"),
                rs.getString("status_name"),
                rs.getString("assignee"),
                rs.getObject("start_date", LocalDate.class),
                rs.getObject("due_date", LocalDate.class),
                rs.getInt("done_ratio")
        ));
    }

}
