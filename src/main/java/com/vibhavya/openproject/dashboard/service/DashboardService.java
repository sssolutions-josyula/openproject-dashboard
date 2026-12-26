package com.vibhavya.openproject.dashboard.service;

import com.vibhavya.openproject.dashboard.dto.DashboardDtos.*;
import com.vibhavya.openproject.dashboard.repository.DashboardRepository;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Set;

@Service
public class DashboardService {

    private final DashboardRepository repository;

    public DashboardService(DashboardRepository repository) {
        this.repository = repository;
    }

    public List<ProjectOption> getAccessibleProjects(Set<Long> allowedProjectIds) {
        return repository.findAccessibleProjects(allowedProjectIds);
    }

    public DashboardSummaryResponse getProjectDashboard(long rootProjectId, Set<Long> allowedProjectIds) {
        List<Long> scopedIds = repository.findProjectTreeIds(rootProjectId, allowedProjectIds);
        String rootName = repository.findProjectName(rootProjectId);

        List<SubprojectRollup> rollups = repository.fetchSubprojectRollups(scopedIds);
        List<DailyTransition> transitions = repository.fetchFiveDayTransitions(scopedIds);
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
        return new DashboardSummaryResponse(rootProjectId, rootName, kpis, rollups, transitions, workPackages);


 }

}
