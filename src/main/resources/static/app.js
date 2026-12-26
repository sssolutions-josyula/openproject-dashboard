let allWorkPackages = [];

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
  document.getElementById('syncMeta').textContent = 'Loading live status rollup...';
  const res = await fetch(apiUrl(`/api/v1/dashboard/projects/${projectId}/summary`));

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
  if (!transitions || transitions.length === 0) {
    chart.innerHTML = '<div style="color:var(--muted);font-size:13px;margin:auto;">No status transitions in the last 5 days</div>';
    tbody.innerHTML = '<tr><td colspan="4" style="text-align:center;color:var(--muted);">No transitions recorded</td></tr>';
    return;
  }

  const byDate = {};
  transitions.forEach(t => {
    byDate[t.date] = (byDate[t.date] || 0) + t.count;
  });
  const maxCount = Math.max(...Object.values(byDate), 1);

  chart.innerHTML = Object.entries(byDate).map(([date, count]) => {
    const heightPct = Math.max(15, Math.round((count / maxCount) * 85));
    return `
      <div style="flex:1;display:flex;flex-direction:column;align-items:center;gap:4px;">
        <span style="font-size:12px;font-weight:700;color:var(--primary);">${count}</span>
        <div style="width:100%;max-width:44px;height:${heightPct}px;background:var(--primary);border-radius:4px 4px 0 0;"></div>
        <span style="font-size:11px;color:var(--muted);">${date.slice(5)}</span>
      </div>
    `;
  }).join('');

  tbody.innerHTML = transitions.map(t => `
    <tr>
      <td>${t.date}</td>
      <td>${statusPill(t.fromStatus)}</td>
      <td>${statusPill(t.toStatus)}</td>
      <td><strong>${t.count}</strong></td>
    </tr>
  `).join('');
}

function renderHierarchy(items) {
  const tbody = document.getElementById('hierarchyBody');
  if (!items || items.length === 0) {
    tbody.innerHTML = '<tr><td colspan="6" style="text-align:center;color:var(--muted);">No work packages in scope</td></tr>';
    return;
  }
  tbody.innerHTML = items.map(wp => `
    <tr class="tree-row-${Math.min(wp.depth, 2)}">
      <td>
        <span class="type-tag">${wp.typeName}</span>
        #${wp.id} ${wp.subject}
      </td>
      <td>${wp.projectName}</td>
      <td>${statusPill(wp.statusName)}</td>
      <td>${wp.assigneeName}</td>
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
    wp.subject.toLowerCase().includes(q) ||
    wp.statusName.toLowerCase().includes(q) ||
    wp.assigneeName.toLowerCase().includes(q) ||
    wp.typeName.toLowerCase().includes(q) ||
    wp.projectName.toLowerCase().includes(q)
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
