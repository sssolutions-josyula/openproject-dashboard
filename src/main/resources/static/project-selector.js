let allProjects = [];
let currentProjectId = null;
let highlightedProjectIdx = 0;
let filteredProjectsList = [];

const urlParams = new URLSearchParams(window.location.search);
let currentAsUser = urlParams.get('asUser') || '';

function apiUrl(path) {
  if (!currentAsUser) return path;
  const sep = path.includes('?') ? '&' : '?';
  return `${path}${sep}asUser=${encodeURIComponent(currentAsUser)}`;
}

async function loadDevUsers() {
  const switcher = document.getElementById('devUserSwitcher');
  if (!switcher) return;
  const res = await fetch(apiUrl('/api/dashboard/dev-users'));
  if (!res.ok) return;
  const users = await res.json();
  if (!users || users.length === 0) return;

  switcher.style.display = 'inline-block';
  switcher.innerHTML = users.map(u =>
    `<option value="${u.login}" ${u.login === currentAsUser ? 'selected' : ''}>Switch User: ${u.fullName} (@${u.login})</option>`
  ).join('');
}

function switchDevUser(login) {
  const url = new URL(window.location.href);
  url.searchParams.set('asUser', login);
  window.location.href = url.toString();
}

function renderProjectMenu(list) {
  filteredProjectsList = list;
  const menu = document.getElementById('projectMenu');
  if (!list.length) {
    menu.innerHTML = `<div class="combo-item" style="color:var(--muted);cursor:default;">No matching projects</div>`;
    return;
  }
  highlightedProjectIdx = Math.min(highlightedProjectIdx, list.length - 1);
  if (highlightedProjectIdx < 0) highlightedProjectIdx = 0;

  menu.innerHTML = list.map((p, idx) => `
    <div class="combo-item ${idx === highlightedProjectIdx ? 'active' : ''}"
         onmouseenter="highlightedProjectIdx=${idx}; updateProjectHighlight()"
         onclick="selectProject(${p.id})">
      ${p.name}
    </div>
  `).join('');
}

function updateProjectHighlight() {
  const items = document.querySelectorAll('#projectMenu .combo-item');
  items.forEach((el, idx) => {
    el.classList.toggle('active', idx === highlightedProjectIdx);
    if (idx === highlightedProjectIdx) {
      el.scrollIntoView({ block: 'nearest' });
    }
  });
}

function openProjectMenu(showAll = false) {
  const menu = document.getElementById('projectMenu');
  const term = showAll ? '' : document.getElementById('projectSearch').value.trim().toLowerCase();
  const filtered = term
    ? allProjects.filter(p => p.name.toLowerCase().includes(term))
    : allProjects;
  highlightedProjectIdx = 0;
  renderProjectMenu(filtered);
  menu.classList.add('open');
}

function toggleProjectMenu() {
  const menu = document.getElementById('projectMenu');
  if (menu.classList.contains('open')) {
    menu.classList.remove('open');
  } else {
    openProjectMenu(true);
    document.getElementById('projectSearch').focus();
  }
}

function filterProjectMenu(val) {
  highlightedProjectIdx = 0;
  openProjectMenu(false);
}

function handleProjectKeydown(e) {
  const menu = document.getElementById('projectMenu');
  if (e.key === 'ArrowDown') {
    e.preventDefault();
    if (!menu.classList.contains('open')) {
      openProjectMenu(false);
      return;
    }
    if (filteredProjectsList.length > 0) {
      highlightedProjectIdx = (highlightedProjectIdx + 1) % filteredProjectsList.length;
      updateProjectHighlight();
    }
  } else if (e.key === 'ArrowUp') {
    e.preventDefault();
    if (filteredProjectsList.length > 0) {
      highlightedProjectIdx = (highlightedProjectIdx - 1 + filteredProjectsList.length) % filteredProjectsList.length;
      updateProjectHighlight();
    }
  } else if (e.key === 'Enter') {
    e.preventDefault();
    if (filteredProjectsList.length > 0) {
      const target = filteredProjectsList[highlightedProjectIdx] || filteredProjectsList[0];
      selectProject(target.id);
    }
  } else if (e.key === 'Escape') {
    menu.classList.remove('open');
  }
}

function selectProject(projectId) {
  currentProjectId = projectId;
  const selected = allProjects.find(p => p.id === projectId);
  if (selected) {
    document.getElementById('projectSearch').value = selected.name;
  }
  document.getElementById('projectMenu').classList.remove('open');
  loadDashboard(projectId);
}

document.addEventListener('click', (e) => {
  const combo = document.getElementById('projectCombo');
  if (combo && !combo.contains(e.target)) {
    document.getElementById('projectMenu').classList.remove('open');
  }
});
