package com.vibhavya.openproject.dashboard.repository;

import com.vibhavya.openproject.dashboard.dto.DashboardDtos.*;

import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Repository;

import java.sql.Date;
import java.sql.Types;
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
        return fetchTransitionsByDateRange(scopedProjectIds, null, null);
    }

    public List<DailyTransition> fetchTransitionsByDateRange(
            List<Long> scopedProjectIds,
            LocalDate startDate,
            LocalDate endDate
    ) {
        if (scopedProjectIds == null || scopedProjectIds.isEmpty()) {
            return Collections.emptyList();
        }
        String sql = """
                WITH date_window AS (
                    SELECT
                        COALESCE(
                            :startDate,
                            ((NOW() AT TIME ZONE 'Asia/Kolkata')::date - INTERVAL '4 days')::date
                        ) AS start_date,
                        COALESCE(
                            :endDate,
                            (NOW() AT TIME ZONE 'Asia/Kolkata')::date
                        ) AS end_date
                ),
                status_transitions AS (
                    SELECT
                        DATE(j.created_at AT TIME ZONE 'Asia/Kolkata') AS flow_date,
                        s_from.name AS from_status,
                        s_to.name AS to_status,
                        COUNT(DISTINCT j.journable_id) AS items
                    FROM journals j
                    JOIN work_packages wp ON wp.id = j.journable_id AND j.journable_type = 'WorkPackage'
                    JOIN types t ON t.id = wp.type_id
                    CROSS JOIN date_window w
                    JOIN LATERAL (
                        SELECT
                            COALESCE(
                                (SELECT wpj_prev.status_id FROM work_package_journals wpj_prev
                                 JOIN journals j_prev ON j_prev.data_id = wpj_prev.id AND j_prev.data_type = 'Journal::WorkPackageJournal'
                                 WHERE j_prev.journable_id = j.journable_id AND j_prev.journable_type = 'WorkPackage' AND j_prev.version < j.version
                                 ORDER BY j_prev.version DESC LIMIT 1),
                                wpj_curr.status_id
                            ) AS old_status_id,
                            wpj_curr.status_id AS new_status_id
                        FROM work_package_journals wpj_curr
                        WHERE wpj_curr.id = j.data_id AND j.data_type = 'Journal::WorkPackageJournal'
                    ) st ON st.old_status_id <> st.new_status_id
                    JOIN statuses s_from ON s_from.id = st.old_status_id
                    JOIN statuses s_to ON s_to.id = st.new_status_id
                    WHERE wp.project_id IN (:projectIds)
                      AND t.name IN ('Epic', 'Feature', 'User story')
                      AND DATE(j.created_at AT TIME ZONE 'Asia/Kolkata') BETWEEN w.start_date AND w.end_date
                    GROUP BY 1, 2, 3
                ),
                daily_hours AS (
                    SELECT
                        te.spent_on AS flow_date,
                        ROUND(COALESCE(SUM(te.hours), 0)::numeric, 2) AS hours_spent
                    FROM time_entries te
                    CROSS JOIN date_window w
                    WHERE te.project_id IN (:projectIds)
                      AND te.spent_on BETWEEN w.start_date AND w.end_date
                    GROUP BY 1
                )
                SELECT
                    COALESCE(st.flow_date, dh.flow_date) AS flow_date,
                    st.from_status,
                    st.to_status,
                    COALESCE(st.items, 0) AS items,
                    COALESCE(dh.hours_spent, 0.00) AS daily_hours_spent
                FROM status_transitions st
                FULL OUTER JOIN daily_hours dh
                    ON st.flow_date = dh.flow_date
                ORDER BY flow_date ASC, from_status ASC NULLS LAST
            """;

        MapSqlParameterSource params = new MapSqlParameterSource()
                .addValue("projectIds", scopedProjectIds)
                .addValue("startDate", startDate != null ? Date.valueOf(startDate) : null, Types.DATE)
                .addValue("endDate", endDate != null ? Date.valueOf(endDate) : null, Types.DATE);

        RowMapper<DailyTransition> mapper = (rs, rowNum) -> new DailyTransition(
                rs.getObject("flow_date", LocalDate.class),
                rs.getString("from_status"),
                rs.getString("to_status"),
                rs.getLong("items"),
                rs.getDouble("daily_hours_spent")
        );

        return jdbc.query(sql, params, mapper);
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
