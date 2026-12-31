let allWorkPackages = [];

let activeProjectId = null;
let activeFlowFilter = { mode: '5d', startDate: null, endDate: null };

function onFlowModeChange() {
  const mode = document.getElementById('flowRangeMode').value;
  const customInputs = document.getElementById('customDateInputs');
  const titleEl = document.getElementById('flowCardTitle');

  if (mode === 'custom') {
    customInputs.style.display = 'flex';
    const startEl = document.getElementById('filterStartDate');
    const endEl = document.getElementById('filterEndDate');

    if (!endEl.value) {
      const today = new Date();
      const fiveDaysAgo = new Date();
      fiveDaysAgo.setDate(today.getDate() - 4);
      endEl.value = today.toISOString().slice(0, 10);
      startEl.value = fiveDaysAgo.toISOString().slice(0, 10);
    }
    titleEl.textContent = 'Status Transition Flow (Date Range)';
  } else {
    customInputs.style.display = 'none';
    activeFlowFilter = { mode: '5d', startDate: null, endDate: null };
    titleEl.textContent = '5-Day Status Transition Flow';
    if (activeProjectId !== null) {
      loadDashboard(activeProjectId);
    }
  }
}

function applyCustomDateRange() {
  const startDate = document.getElementById('filterStartDate').value;
  const endDate = document.getElementById('filterEndDate').value;

  if (!startDate || !endDate) {
    alert('Please select both From and To dates.');
    return;
  }
  if (startDate > endDate) {
    alert('From Date cannot be after To Date.');
    return;
  }

  activeFlowFilter = { mode: 'custom', startDate, endDate };
  document.getElementById('flowCardTitle').textContent = `Status Transition Flow (${startDate} to ${endDate})`;

  if (activeProjectId !== null) {
    loadDashboard(activeProjectId);
  }
}


async function init() {
	const meRes = await fetch(apiUrl('/api/v1/me'));

  if (meRes.ok) {
    const me = await meRes.json();
    document.getElementById('userBadge').textContent = `${me.fullName} (@${me.login})`;
    if (!currentAsUser) currentAsUser = me.login;
    loadDevUsers();
  }

  const projRes = await fetch(apiUrl('/api/v1/dashboard/projects'));

  if (!projRes.ok) {
    document.getElementById('syncMeta').textContent = 'No accessible projects found for your user.';
    return;
  }

  allProjects = await projRes.json();
  if (allProjects.length === 0) {
    document.getElementById('syncMeta').textContent = 'You do not have view_work_packages permission on any active projects.';
    return;
  }

  renderProjectMenu(allProjects);

  const defaultProj = allProjects.find(p => p.parentId === null) || allProjects[0];
  selectProject(defaultProj.id);
}

async function loadDashboard(projectId) {
  activeProjectId = projectId;
  document.getElementById('syncMeta').textContent = 'Loading live status rollup...';

  const params = new URLSearchParams();
  if (activeFlowFilter.mode === 'custom' && activeFlowFilter.startDate && activeFlowFilter.endDate) {
    params.append('startDate', activeFlowFilter.startDate);
    params.append('endDate', activeFlowFilter.endDate);
  }

  const query = params.toString();
  const endpoint = `/api/v1/dashboard/projects/${projectId}/summary${query ? `?${query}` : ''}`;
  const res = await fetch(apiUrl(endpoint));

  if (!res.ok) {
    document.getElementById('syncMeta').textContent = 'Access denied or error loading project summary.';
    return;
  }
  const data = await res.json();
  document.getElementById('syncMeta').textContent =
    `Scope: ${data.rootProjectName} (${data.subprojectRollups.length} project(s)) • Updated ${new Date().toLocaleTimeString()}`;

  const k = data.kpis;
  const kNew = k.newCount + k.notStartedCount;
  const kOnTime = k.onTimeCount + k.inProgressCount;
  const kDelayed = k.delayedCount + k.onHoldCount;
  const kClosed = k.completedCount + k.closedCount + k.rejectedCount;
  const kTotal = kNew + kOnTime + kDelayed + kClosed;

  document.getElementById('kpiTotal').textContent = kTotal;
  document.getElementById('kpiNew').textContent = kNew;
  document.getElementById('kpiOnTime').textContent = kOnTime;
  document.getElementById('kpiDelayed').textContent = kDelayed;
  document.getElementById('kpiClosed').textContent = kClosed;

  document.getElementById('rollupBody').innerHTML = data.subprojectRollups.map(r => {
    const rNew = r.newCount + r.notStartedCount;
    const rOnTime = r.onTimeCount + r.inProgressCount;
    const rDelayed = r.delayedCount + r.onHoldCount;
    const rClosed = r.completedCount + r.closedCount + r.rejectedCount;
    const rTotal = rNew + rOnTime + rDelayed + rClosed;

    return `
      <tr class="clickable" onclick="selectProject(${r.projectId})">
        <td><strong>${r.projectName}</strong></td>
        <td title="New: ${r.newCount}, Not Started: ${r.notStartedCount}">${rNew || '-'}</td>
        <td title="OnTime: ${r.onTimeCount}, In progress: ${r.inProgressCount}">${rOnTime || '-'}</td>
        <td title="Delayed: ${r.delayedCount}, On hold: ${r.onHoldCount}" style="color:${rDelayed > 0 ? '#dc2626' : 'inherit'};font-weight:${rDelayed > 0 ? '700' : '400'}">${rDelayed || '-'}</td>
        <td title="Completed: ${r.completedCount}, Closed: ${r.closedCount}, Rejected: ${r.rejectedCount}">${rClosed || '-'}</td>
        <td><strong>${rTotal}</strong></td>
      </tr>
    `;
  }).join('');

  renderTransitions(data.fiveDayTransitions);
  allWorkPackages = data.workPackages;
  renderHierarchy(allWorkPackages);
}

function renderTransitions(transitions) {
  const chart = document.getElementById('flowChart');
  const tbody = document.getElementById('transitionBody');
  const emptyLabel = activeFlowFilter.mode === 'custom'
    ? 'No status transitions or hours logged in selected range'
    : 'No status transitions or hours logged in the last 5 days';

  if (!transitions || transitions.length === 0) {
    chart.innerHTML = `<div style="color:var(--muted);font-size:13px;margin:auto;">${emptyLabel}</div>`;
    tbody.innerHTML = '<tr><td colspan="4" style="text-align:center;color:var(--muted);">No transitions recorded</td></tr>';
    return;
  }

  const byDate = {};
  transitions.forEach(t => {
    if (!byDate[t.date]) {
      byDate[t.date] = { count: 0, hours: 0 };
    }
    byDate[t.date].count += (t.count || 0);
    byDate[t.date].hours = Number(t.dailyHoursSpent || 0);
  });

  const maxMetric = Math.max(
    ...Object.values(byDate).map(d => (d.count > 0 ? d.count : d.hours)),
    1
  );

  chart.innerHTML = Object.entries(byDate).map(([date, info]) => {
    const metricVal = info.count > 0 ? info.count : info.hours;
    const hasActivity = info.count > 0 || info.hours > 0;
    const heightPct = hasActivity ? Math.max(15, Math.round((metricVal / maxMetric) * 85)) : 4;
    const hoursLabel = info.hours > 0 ? `${info.hours}h` : '0h';

    return `
      <div style="flex:1;min-width:46px;display:flex;flex-direction:column;align-items:center;gap:4px;" title="${date}: ${info.count} item(s), ${info.hours} hrs spent">
        <span style="font-size:12px;font-weight:700;color:var(--primary);white-space:nowrap;">${info.count} <span style="font-weight:500;color:var(--muted);font-size:11px;">(${hoursLabel})</span></span>
        <div style="width:100%;max-width:44px;height:${heightPct}px;background:var(--primary);border-radius:4px 4px 0 0;opacity:${hasActivity ? '1' : '0.25'};"></div>
        <span style="font-size:11px;color:var(--muted);">${date.slice(5)}</span>
      </div>
    `;
  }).join('');

  const statusRows = transitions.filter(t => t.fromStatus || t.toStatus || (t.count || 0) > 0);
  if (statusRows.length === 0) {
    tbody.innerHTML = '<tr><td colspan="4" style="text-align:center;color:var(--muted);">No status transitions recorded (hours logged shown above)</td></tr>';
    return;
  }

  tbody.innerHTML = statusRows.map(t => `
    <tr>
      <td>${t.date}</td>
      <td>${t.fromStatus ? statusPill(t.fromStatus) : '<span style="color:var(--muted);font-size:12px;">—</span>'}</td>
      <td>${t.toStatus ? statusPill(t.toStatus) : '<span style="color:var(--muted);font-size:12px;">No status change</span>'}</td>
      <td><strong>${t.count || 0}</strong></td>
    </tr>
  `).join('');
}

function buildHierarchyTree(items) {
  if (!items || items.length === 0) return [];

  const byId = new Map();
  items.forEach(wp => byId.set(wp.id, { ...wp, children: [], depth: 0 }));

  const roots = [];
  byId.forEach(node => {
    if (node.parentId && byId.has(node.parentId)) {
      byId.get(node.parentId).children.push(node);
    } else {
      roots.push(node);
    }
  });

  const flattened = [];
  function traverse(node, depth) {
    node.depth = depth;
    flattened.push(node);
    node.children.forEach(child => traverse(child, depth + 1));
  }

  roots.forEach(root => traverse(root, 0));
  return flattened;
}

function renderHierarchy(items) {
  const tbody = document.getElementById('hierarchyBody');
  if (!items || items.length === 0) {
    tbody.innerHTML = '<tr><td colspan="6" style="text-align:center;color:var(--muted);">No work packages in scope</td></tr>';
    return;
  }

  const orderedItems = buildHierarchyTree(items);

  tbody.innerHTML = orderedItems.map(wp => `
    <tr class="tree-row-${Math.min(wp.depth, 2)}">
      <td>
        <span class="type-tag">${wp.type || '-'}</span>
        #${wp.id} ${wp.subject}
      </td>
      <td>${wp.projectName}</td>
      <td>${statusPill(wp.status)}</td>
      <td>${wp.assignee || '-'}</td>
      <td>${wp.dueDate || '-'}</td>
      <td>
        <div class="progress-bar"><div class="progress-fill" style="width:${wp.doneRatio}%"></div></div>
        ${wp.doneRatio}%
      </td>
    </tr>
  `).join('');
}

function filterHierarchy() {
  const q = document.getElementById('searchInput').value.toLowerCase();
  if (!q) {
    renderHierarchy(allWorkPackages);
    return;
  }
  const filtered = allWorkPackages.filter(wp =>
    (wp.subject || '').toLowerCase().includes(q) ||
    (wp.status || '').toLowerCase().includes(q) ||
    (wp.assignee || '').toLowerCase().includes(q) ||
    (wp.type || '').toLowerCase().includes(q) ||
    (wp.projectName || '').toLowerCase().includes(q)
  );
  renderHierarchy(filtered);
}

function statusPill(status) {
  const s = (status || '').toLowerCase();
  let cls = 'pill-new';
  if (s.includes('ontime') || s.includes('progress')) cls = 'pill-prog';
  else if (s.includes('hold') || s.includes('delay')) cls = 'pill-risk';
  else if (s.includes('complet') || s.includes('closed')) cls = 'pill-done';
  return `<span class="pill ${cls}">${status}</span>`;
}

init();
