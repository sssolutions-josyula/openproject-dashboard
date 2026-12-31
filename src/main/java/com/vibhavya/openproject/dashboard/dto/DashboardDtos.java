package com.vibhavya.openproject.dashboard.dto;

import java.time.LocalDate;
import java.util.List;

public class DashboardDtos {

    public record ProjectOption(
            long id,
            String name,
            Long parentId
    ) {}

    public record KpiSummary(
            long newCount,
            long notStartedCount,
            long onTimeCount,
            long delayedCount,
            long completedCount,
            long closedCount,
            long onHoldCount,
            long rejectedCount,
            long inProgressCount,
            long totalItems
    ) {}

    public record SubprojectRollup(
            long projectId,
            String projectName,
            long newCount,
            long notStartedCount,
            long onTimeCount,
            long delayedCount,
            long completedCount,
            long closedCount,
            long onHoldCount,
            long rejectedCount,
            long inProgressCount,
            long totalItems
    ) {}

    public record DailyTransition(
            LocalDate date,
            String fromStatus,
            String toStatus,
            long count,
            double dailyHoursSpent
    ) {}

    public record WorkPackageItem(
            long id,
            Long parentId,
            String projectName,
            String type,
            String subject,
            String status,
            String assignee,
            LocalDate startDate,
            LocalDate dueDate,
            int doneRatio
    ) {}

    public record DashboardSummaryResponse(
            long rootProjectId,
            String rootProjectName,
            LocalDate startDate,
            LocalDate endDate,
            KpiSummary kpis,
            List<SubprojectRollup> subprojectRollups,
            List<DailyTransition> fiveDayTransitions,
            List<WorkPackageItem> workPackages
    ) {}
}
