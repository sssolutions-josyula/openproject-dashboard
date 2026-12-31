package com.vibhavya.openproject.dashboard.service;

import com.vibhavya.openproject.dashboard.dto.DashboardDtos.*;
import com.vibhavya.openproject.dashboard.repository.DashboardRepository;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Set;

@Service
public class DashboardService {

    private static final ZoneId IST_ZONE = ZoneId.of("Asia/Kolkata");

    private final DashboardRepository repository;

    public DashboardService(DashboardRepository repository) {
        this.repository = repository;
    }

    public List<ProjectOption> getAccessibleProjects(Set<Long> allowedProjectIds) {
        return repository.findAccessibleProjects(allowedProjectIds);
    }

    public DashboardSummaryResponse getProjectDashboard(long rootProjectId, Set<Long> allowedProjectIds) {
        return getProjectDashboard(rootProjectId, allowedProjectIds, null, null);
    }

    public DashboardSummaryResponse getProjectDashboard(
            long rootProjectId,
            Set<Long> allowedProjectIds,
            LocalDate startDate,
            LocalDate endDate
    ) {
        LocalDate todayIst = LocalDate.now(IST_ZONE);
        LocalDate resolvedEnd = (endDate != null) ? endDate : todayIst;
        LocalDate resolvedStart = (startDate != null) ? startDate : resolvedEnd.minusDays(4);

        List<Long> scopedIds = repository.findProjectTreeIds(rootProjectId, allowedProjectIds);
        String rootName = repository.findProjectName(rootProjectId);

        List<SubprojectRollup> rollups = repository.fetchSubprojectRollups(scopedIds);
        List<DailyTransition> transitions = repository.fetchTransitionsByDateRange(scopedIds, resolvedStart, resolvedEnd);
        List<WorkPackageItem> workPackages = repository.fetchWorkPackages(scopedIds);

        long newCnt = rollups.stream().mapToLong(SubprojectRollup::newCount).sum();
        long notStarted = rollups.stream().mapToLong(SubprojectRollup::notStartedCount).sum();
        long onTime = rollups.stream().mapToLong(SubprojectRollup::onTimeCount).sum();
        long delayed = rollups.stream().mapToLong(SubprojectRollup::delayedCount).sum();
        long completed = rollups.stream().mapToLong(SubprojectRollup::completedCount).sum();
        long closed = rollups.stream().mapToLong(SubprojectRollup::closedCount).sum();
        long onHold = rollups.stream().mapToLong(SubprojectRollup::onHoldCount).sum();
        long rejected = rollups.stream().mapToLong(SubprojectRollup::rejectedCount).sum();
        long inProgress = rollups.stream().mapToLong(SubprojectRollup::inProgressCount).sum();
        long total = rollups.stream().mapToLong(SubprojectRollup::totalItems).sum();

        KpiSummary kpis = new KpiSummary(newCnt, notStarted, onTime, delayed, completed, closed, onHold, rejected, inProgress, total);
        return new DashboardSummaryResponse(
                rootProjectId,
                rootName,
                resolvedStart,
                resolvedEnd,
                kpis,
                rollups,
                transitions,
                workPackages
        );
    }
}
