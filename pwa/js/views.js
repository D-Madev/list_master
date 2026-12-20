// Render de las pantallas. Todo sale como HTML plano con atributos `data-*`;
// app.js escucha los eventos en un solo lugar.

import {
  MAX_TRASH_ENTRIES,
  PRIORITIES,
  PROJECT_STATUSES,
  TASK_STATES,
  TRASH_RETENTION_DAYS,
  canHaveSubproject,
  childListsOf,
  childrenOf,
  compareLists,
  flattenProjects,
  hasTasks,
  isClosed,
  isComplete,
  listProgress,
  pendingCount,
  pendingGroups,
  normalizeTaskState,
  priorityMeta,
  progressFor,
  progressPercentage,
  sortTasks,
  sortedItems,
  statusMeta,
  subtreeIds,
  taskBlockedBy,
  taskBlockerMessage,
  taskStateMeta,
  trashDaysLeft,
} from './domain.js';
import { escapeHtml, icon, projectIconMarkup, projectThumbMarkup } from './icons.js';
import { highlightHtml } from './search.js';
import { richTextHtml } from './links.js';
import { SHORTCUT_ACTIONS, formatCombo, isMacPlatform } from './shortcuts.js';

export function renderScreen(ctx) {
  switch (ctx.route.name) {
    case 'pending':
      return renderPending(ctx);
    case 'projects':
      return renderProjects(ctx);
    case 'project':
      return renderProjectDetail(ctx);
    case 'lists':
      return renderLists(ctx);
    case 'list':
      return renderListDetail(ctx);
    case 'settings':
      return renderSettings(ctx);
    case 'trash':
      return renderTrash(ctx);
    default:
      return renderPending(ctx);
  }
}

export function renderNav(route, search = null, shortcuts = null) {
  const tabs = [
    { key: 'pending', label: 'Pendientes', icon: 'check-list' },
    { key: 'projects', label: 'Proyectos', icon: 'folder' },
    { key: 'lists', label: 'Listas', icon: 'list' },
    { key: 'search', label: 'Buscar', icon: 'search', mobileOnly: true },
    { key: 'settings', label: 'Ajustes', icon: 'tune' },
  ];
  const active =
    search?.mobileOpen
      ? 'search'
      : route.name === 'project'
        ? 'projects'
        : route.name === 'list'
          ? 'lists'
          : route.name === 'trash'
            ? 'settings'
            : route.name;
  return `<nav class="bottom-nav" aria-label="Navegación principal">
    <span class="nav-brand">
      <span class="nav-brand-mark" aria-hidden="true">${icon('check-list', 'brand-icon')}</span>
      <span class="nav-brand-text"><strong>List Master</strong><small>Tus cosas, en orden.</small></span>
    </span>
    ${search ? renderSearchBox(search, shortcuts) : ''}
    ${tabs
      .map(
        (tab) => `<button class="nav-item ${tab.mobileOnly ? 'nav-item-mobile-only' : ''} ${active === tab.key ? 'is-active' : ''}" data-action="tab" data-tab="${tab.key}" aria-current="${active === tab.key ? 'page' : 'false'}">${icon(tab.icon, 'nav-icon')}<span>${tab.label}</span></button>`,
      )
      .join('')}
  </nav>`;
}

function renderSearchBox(search, shortcuts) {
  const hint = formatCombo(shortcuts?.search, isMacPlatform() ? 'mac' : 'other');
  return `<div class="nav-search" role="search" data-search-root>
    <div class="nav-search-field">
      ${icon('search', 'nav-search-icon')}
      <input
        id="global-search"
        class="nav-search-input"
        type="search"
        name="global-search"
        placeholder="Buscar…"
        autocomplete="off"
        autocapitalize="off"
        spellcheck="false"
        aria-label="Buscar en List Master"
        aria-controls="global-search-results"
        aria-expanded="${search.open && search.query.trim() ? 'true' : 'false'}"
        value="${escapeHtml(search.query)}"
      />
      ${hint === 'Sin atajo' ? '' : `<kbd class="nav-search-kbd" aria-hidden="true">${escapeHtml(hint)}</kbd>`}
    </div>
    ${renderSearchResults(search)}
  </div>`;
}

export function renderSearchResults(search, { id = 'global-search-results', className = '' } = {}) {
  const query = String(search.query ?? '');
  const open = search.open && query.trim().length > 0;
  const results = Array.isArray(search.results) ? search.results : [];
  const rows = results.length
    ? results
        .map(
          (result, index) => `<button type="button" class="search-result ${index === search.activeIndex ? 'is-active' : ''}" role="option" aria-selected="${index === search.activeIndex}" data-action="search-open" data-kind="${result.kind}" data-id="${escapeHtml(result.id)}" data-parent="${escapeHtml(result.parentId || '')}">
            <span class="search-result-icon">${icon(resultIcon(result.kind), 'search-kind-icon')}</span>
            <span class="search-path">${resultPath(result, query)}</span>
          </button>`,
        )
        .join('')
    : `<p class="search-empty">Sin coincidencias para «${escapeHtml(query.trim())}».</p>`;
  return `<div id="${id}" class="search-results ${className}" role="listbox" aria-label="Resultados de búsqueda" ${open ? '' : 'hidden'}>${rows}</div>`;
}

function resultIcon(kind) {
  if (kind === 'project') return 'folder';
  if (kind === 'list') return 'list';
  if (kind === 'item') return 'check';
  return 'check-list';
}

function resultPath(result, query) {
  return result.segments
    .map((segment) => {
      if (segment.label) return `<span class="search-label">${escapeHtml(segment.label)}</span>`;
      const className = segment.value ? 'search-value' : 'search-crumb';
      return `<span class="${className}">${highlightHtml(segment.text, query)}</span>`;
    })
    .join('<span class="search-sep" aria-hidden="true">›</span>');
}

export function needsNav(route) {
  return ['pending', 'projects', 'lists', 'settings'].includes(route.name);
}

// Pantallas

function renderPending(ctx) {
  const { data } = ctx;
  const groups = pendingGroups(data.projects, data.tasks);
  const count = pendingCount(groups);
  const projectCount = groups.filter((group) => group.tasks.length > 0).length;

  const blocks = [];
  for (const group of groups) {
    if (group.depth === 0) blocks.push([]);
    if (blocks.length) blocks[blocks.length - 1].push(group);
  }

  const body = count
    ? `<div class="stack">${blocks
        .map((block) => renderPendingBlock(block, ctx))
        .join('')}</div>`
    : `<div class="empty-state">${icon('check-list', 'empty-icon')}<h2>No tenés nada pendiente.</h2><p>Cuando haya tareas sin hacer, las vas a ver todas juntas acá, por proyecto.</p></div>`;

  return `<main class="screen has-fab">
    ${header({
      title: 'Pendientes',
      subtitle: count
        ? `${count} ${count === 1 ? 'tarea' : 'tareas'} en ${projectCount} ${projectCount === 1 ? 'proyecto' : 'proyectos'}.`
        : null,
    })}
    ${body}
    <button class="fab" data-action="new-task" aria-label="Nueva Tarea Pendiente">${icon('plus')}</button>
  </main>`;
}

function renderPendingBlock(block, ctx) {
  return `<section class="card pending-block">
    ${block
      .map((group) => {
        const indent = `style="--indent:${group.depth * 16}px"`;
        const project = group.project;
        const adding = ctx.ui.addingProjectId === project.id;
        const taskRows = group.tasks
          .map((task) => taskRow(task, ctx, { project }))
          .join('');
        return `<div class="pending-group" ${indent}>
          <button class="group-header" data-action="open-project" data-id="${escapeHtml(project.id)}" data-drop-project="${escapeHtml(project.id)}">
            <span class="group-icon">${projectIconMarkup(project)}</span>
            <span class="group-title">${escapeHtml(project.title)}</span>
            <span class="group-count">${group.tasks.length || ''}</span>
            ${icon('chevron-right', 'chevron muted')}
          </button>
          ${taskRows}
          ${
            adding
              ? `<form class="inline-add" data-add-task data-project="${escapeHtml(project.id)}">
                  <input class="inline-input" name="title" placeholder="Agregar tarea…" maxlength="120" autocomplete="off" autocapitalize="sentences" enterkeyhint="done" aria-label="Nueva tarea en ${escapeHtml(project.title)}">
                  <button class="inline-submit" type="submit">${icon('check')}</button>
                </form>`
              : `<button class="inline-add-trigger" data-action="start-add-task" data-project="${escapeHtml(project.id)}">${icon('plus', 'tiny')} Agregar tarea…</button>`
          }
        </div>`;
      })
      .join('')}
  </section>`;
}

function renderProjects(ctx) {
  const { data, settings, ui } = ctx;
  const allRoots = data.projects.filter((project) => !project.parentId);
  const roots = allRoots
    .filter((project) => projectMatchesFilter(project, settings.filter))
    .sort((a, b) => compareProjectOrder(a, b));
  const active = roots.filter((project) => project.status === 'Activo');
  const paused = roots.filter((project) => project.status === 'Pausa' || project.status === 'Postergado');
  const closed = roots.filter((project) => isClosed(project));
  const activeCount = allRoots.filter((project) => project.status === 'Activo').length;
  const allExpanded = roots.length > 0 && roots.every((project) => ui.expandedProjects.has(project.id));
  const filterCount =
    (sameSet(settings.filter.statuses, ['Activo', 'Pausa', 'Postergado']) ? 0 : 1) +
    (settings.filter.priorities.length !== 4 ? 1 : 0);

  const controls = `<div class="toolbar">
    <button class="toolbar-link" data-action="filter-open">${filterCount ? `Filtros · ${filterCount}` : 'Filtros'}</button>
    <div class="toolbar-group">
      <label class="switch-label">Hechas <input type="checkbox" class="switch" data-action="toggle-show-done" ${settings.showDoneTasks ? 'checked' : ''}></label>
      <button class="toolbar-link" data-action="${allExpanded ? 'collapse-all-projects' : 'expand-all-projects'}">${allExpanded ? 'Colapsar Todo' : 'Expandir Todo'}</button>
    </div>
  </div>`;

  let body = '';
  if (!allRoots.length) {
    body = `<div class="empty-state">${icon('folder', 'empty-icon')}<h2>Todavía no tenés proyectos.</h2><p>Acá van a vivir tus proyectos, subproyectos y tareas.</p><button class="primary-button" data-action="new-project">Nuevo Proyecto</button></div>`;
  } else if (!roots.length) {
    body = `<div class="empty-state">${icon('folder', 'empty-icon')}<h2>Ningún proyecto coincide con el filtro.</h2><p>Probá con otros estados o prioridades.</p><button class="text-button" data-action="filter-reset">Quitar Filtros</button></div>`;
  } else {
    const section = (title, projects) =>
      projects.length
        ? `<h3 class="section-title">${title}</h3>${projects
            .map((project) => renderProjectCard(project, ctx))
            .join('')}`
        : '';
    body = `<div class="stack">${section('Activos', active)}${section('En Pausa y Postergados', paused)}${section('Terminados y Cancelados', closed)}</div>`;
  }

  return `<main class="screen has-fab">
    ${header({
      title: 'Mis Proyectos',
      subtitle: activeCount
        ? `Tenés ${activeCount} ${activeCount === 1 ? 'proyecto activo' : 'proyectos activos'}.`
        : null,
    })}
    ${controls}
    ${body}
    <button class="fab" data-action="new-project" aria-label="Nuevo Proyecto">${icon('plus')}</button>
  </main>`;
}

function renderProjectCard(project, ctx) {
  const { data, settings, ui } = ctx;
  const progress = progressFor(project.id, data.projects, data.tasks);
  const done = progress.done;
  const expanded = ui.expandedProjects.has(project.id);

  if (!expanded) {
    return `<button class="compact-row" data-action="toggle-expand-project" data-id="${escapeHtml(project.id)}" data-drop-project="${escapeHtml(project.id)}">
      <span class="icon-tile ${project.parentId ? 'sub' : ''}">${projectThumbMarkup(project)}</span>
      <span class="compact-main">
        <span class="compact-title-row">
          <span class="compact-title ${project.status === 'Cancelado' ? 'muted' : ''}">${escapeHtml(project.title)}</span>
          <span class="compact-count">${hasTasks(progress) ? `${done} de ${progress.total}` : 'Sin tareas'}</span>
        </span>
        ${progressBar(progress)}
      </span>
      ${icon('chevron-down', 'chevron muted')}
    </button>`;
  }

  const rows = projectTreeHtml(project, ctx, { includeRootChildren: true });
  const pending = Math.max(0, progress.total - done);
  const doneToggle = doneToggleHtml(done, settings.showDoneTasks, hasTasks(progress));

  return `<article class="card project-card" data-drop-project="${escapeHtml(project.id)}">
    <div class="card-head">
      <button class="card-open" data-action="open-project" data-id="${escapeHtml(project.id)}">
        <span class="icon-tile ${project.parentId ? 'sub' : ''}">${projectIconMarkup(project)}</span>
        <span class="card-title">${escapeHtml(project.title)}</span>
      </button>
      <button class="icon-button collapse-toggle" data-action="collapse-project" data-id="${escapeHtml(project.id)}" aria-label="Colapsar ${escapeHtml(project.title)}">${icon('chevron-up')}</button>
      <button class="icon-button" data-action="project-menu" data-id="${escapeHtml(project.id)}" aria-label="Más Opciones De ${escapeHtml(project.title)}">${icon('more')}</button>
    </div>
    ${progressPill(progress)}
    ${project.description ? `<p class="project-objective clamp-two rich-text">${richTextHtml(project.description)}</p>` : ''}
    <div class="properties">
      ${propertiesHtml(project, ui.inlineMenu)}
    </div>
    ${
      project.status === 'Terminado' && pending > 0
        ? `<p class="notice warning">Te quedan ${pending} tareas sin hacer.</p>`
        : ''
    }
    ${
      isComplete(progress) && project.status === 'Activo'
        ? `<div class="notice success"><span>Todo hecho. ¿Lo marcás como Terminado?</span><button class="notice-action" data-action="mark-project-done" data-id="${escapeHtml(project.id)}">Marcar Terminado</button></div>`
        : ''
    }
    ${doneToggle}
    ${
      rows
        ? `<div class="tree" data-project-id="${escapeHtml(project.id)}" data-drop-project="${escapeHtml(project.id)}">${rows}</div>`
        : hasTasks(progress)
          ? `<p class="empty-inline">Ninguna tarea coincide con el filtro</p>`
          : ''
    }
    <div class="card-foot">
      <button class="text-button" data-action="open-project" data-id="${escapeHtml(project.id)}">Abrir Proyecto</button>
    </div>
  </article>`;
}

// El selector de hechas reserva su alto aunque todavía no haya tareas hechas:
// al completar la primera aparece en su lugar y no empuja el árbol.
function doneToggleHtml(done, checked, hasAnyTasks) {
  if (done > 0) {
    return `<label class="toggle-row"><span>Ver Hechas (${done})</span><input type="checkbox" class="switch" data-action="toggle-show-done" ${checked ? 'checked' : ''}></label>`;
  }
  if (!hasAnyTasks) return '';
  return `<div class="toggle-row is-placeholder" aria-hidden="true"><span>Ver Hechas (0)</span><span class="switch"></span></div>`;
}

function renderProjectDetail(ctx) {
  const { data, settings, ui } = ctx;
  const project = data.projects.find((candidate) => candidate.id === ctx.route.id);
  if (!project) {
    return `<main class="screen">${detailHeader('Mis Proyectos')}<div class="empty-state">${icon('folder', 'empty-icon')}<h2>Ese proyecto ya no existe.</h2></div></main>`;
  }
  const progress = progressFor(project.id, data.projects, data.tasks);
  const pending = Math.max(0, progress.total - progress.done);
  const ancestors = projectAncestorsFor(project, data.projects);
  const rows = projectTreeHtml(project, ctx, { includeRootChildren: true });
  const doneToggle = doneToggleHtml(progress.done, settings.showDoneTasks, hasTasks(progress));
  const coverRevealed = ui.openCovers?.has(project.id) || false;
  const coverHtml = project.cover
    ? settings.showProjectCover === false && !coverRevealed
      ? `<button type="button" class="cover-reveal" data-action="toggle-cover" data-id="${escapeHtml(project.id)}">${icon('image', 'tiny')} Mostrar portada</button>`
      : `<img class="project-cover detail-cover" src="${escapeHtml(project.cover)}" alt="Portada de ${escapeHtml(project.title)}">`
    : '';

  return `<main class="screen has-fab detail-screen">
    ${detailHeader(
      `<span class="icon-tile ${project.parentId ? 'sub' : ''}">${projectIconMarkup(project)}</span>
       <span class="detail-title">${escapeHtml(project.title)}</span>
       <button class="icon-button" data-action="project-menu" data-id="${escapeHtml(project.id)}" aria-label="Más Opciones De ${escapeHtml(project.title)}">${icon('more')}</button>`,
    )}
    ${coverHtml}
    ${breadcrumbHtml({
      rootLabel: 'Proyectos',
      rootAction: 'tab',
      rootTarget: 'projects',
      ancestors,
      current: project.title,
      action: 'open-project',
    })}
    <div class="detail-layout">
      <aside class="detail-aside">
        ${hasTasks(progress) ? progressPill(progress) : ''}
        <div class="properties card">
          ${propertiesHtml(project, ui.inlineMenu)}
        </div>
        ${objectiveHtml(project, ui)}
        ${
          project.status === 'Terminado' && pending > 0
            ? `<p class="notice warning">Te quedan ${pending} tareas sin hacer.</p>`
            : ''
        }
        ${
          isComplete(progress) && project.status === 'Activo'
            ? `<div class="notice success"><span>Todo hecho. ¿Lo marcás como Terminado?</span><button class="notice-action" data-action="mark-project-done" data-id="${escapeHtml(project.id)}">Marcar Terminado</button></div>`
            : ''
        }
        ${doneToggle}
      </aside>
      <div class="detail-main">
        ${
          rows
            ? `<div class="tree detail-tree" data-project-id="${escapeHtml(project.id)}" data-drop-project="${escapeHtml(project.id)}">${rows}</div>`
            : `<div class="empty-state small">${icon('check-list', 'empty-icon')}<h2>Este proyecto no tiene tareas.</h2><p>Agregá la primera para empezar a medir el progreso.</p></div>`
        }
      </div>
    </div>
    <button class="fab" data-action="add-task-here" data-project="${escapeHtml(project.id)}" aria-label="Agregar Tarea">${icon('plus')}</button>
  </main>`;
}

function renderLists(ctx) {
  const { data, settings } = ctx;
  const roots = data.lists.filter((list) => !list.parentId).sort(compareLists);
  const allExpanded = roots.length > 0 && roots.every((list) => ctx.ui.expandedLists.has(list.id));
  const body = roots.length
    ? `<div class="stack">${roots.map((list) => renderListCard(list, ctx)).join('')}</div>`
    : `<div class="empty-state">${icon('list', 'empty-icon')}<h2>Todavía no tenés listas.</h2><p>Armá una para las compras, las películas o lo que se te ocurra.</p><button class="primary-button" data-action="new-list">Nueva Lista</button></div>`;

  return `<main class="screen has-fab">
    ${header({ title: 'Mis Listas' })}
    ${
      roots.length
        ? `<div class="toolbar"><span></span><button class="toolbar-link" data-action="${allExpanded ? 'collapse-all-lists' : 'expand-all-lists'}">${allExpanded ? 'Colapsar Todo' : 'Expandir Todo'}</button></div>`
        : ''
    }
    ${body}
    <button class="fab" data-action="new-list" aria-label="Nueva Lista">${icon('plus')}</button>
  </main>`;
}

function renderListCard(list, ctx) {
  const { data, settings, ui } = ctx;
  const expanded = ui.expandedLists.has(list.id);
  const progress = listProgress(list, data.lists);
  const linkedProject = list.projectId
    ? data.projects.find((project) => project.id === list.projectId)
    : null;

  if (!expanded) {
    return `<button class="compact-row" data-action="toggle-expand-list" data-id="${escapeHtml(list.id)}">
      <span class="icon-tile sub">${icon('list')}</span>
      <span class="compact-main">
        <span class="compact-title-row">
          <span class="compact-title">${escapeHtml(list.title)}</span>
          <span class="compact-count">${progress.total ? `${progress.done} de ${progress.total}` : 'Sin ítems'}</span>
        </span>
        ${listProgressBar(progress)}
      </span>
      ${icon('chevron-down', 'chevron muted')}
    </button>`;
  }

  const directItems = sortedItems(list).filter((item) => settings.showDoneListItems || !item.done);
  const sublists = childListsOf(list.id, data.lists);
  const preview = [
    ...directItems.map((item) =>
      itemRow(item, {
        reorder: false,
        showHandle: false,
      }),
    ),
    ...sublists.map((sub) => {
      const subProgress = listProgress(sub, data.lists);
      return `<button class="sublist-row" data-action="open-list" data-id="${escapeHtml(sub.id)}">
        <span class="sublist-icon">${icon('list')}</span>
        <span class="sublist-title">${escapeHtml(sub.title)}</span>
        <span class="muted small">${subProgress.total ? `${subProgress.done} de ${subProgress.total}` : 'Sin ítems'}</span>
        ${icon('chevron-right', 'chevron muted')}
      </button>`;
    }),
  ];
  const visible = preview.slice(0, 6);
  const remaining = preview.length - visible.length;

  return `<article class="card list-card">
    <div class="card-head">
      <button class="card-open" data-action="open-list" data-id="${escapeHtml(list.id)}">
        <span class="icon-tile sub">${icon('list')}</span>
        <span class="card-title">${escapeHtml(list.title)}</span>
      </button>
      <button class="icon-button collapse-toggle" data-action="collapse-list" data-id="${escapeHtml(list.id)}" aria-label="Colapsar ${escapeHtml(list.title)}">${icon('chevron-up')}</button>
      <button class="icon-button" data-action="list-menu" data-id="${escapeHtml(list.id)}" aria-label="Más Opciones De ${escapeHtml(list.title)}">${icon('more')}</button>
    </div>
    ${listProgressBar(progress)}
    ${linkedProject ? `<button class="link-chip" data-action="open-project" data-id="${escapeHtml(linkedProject.id)}">${icon('folder', 'tiny')} En «${escapeHtml(linkedProject.title)}»</button>` : ''}
    ${visible.length ? `<div class="list-preview">${visible.join('')}</div>` : `<p class="empty-inline">Todavía no tenés ítems.</p>`}
    ${remaining > 0 ? `<button class="text-button" data-action="open-list" data-id="${escapeHtml(list.id)}">+${remaining} Más</button>` : ''}
    <div class="card-foot">
      <button class="text-button" data-action="open-list" data-id="${escapeHtml(list.id)}">Ver Detalle</button>
    </div>
  </article>`;
}

function renderListDetail(ctx) {
  const { data, settings, ui } = ctx;
  const list = data.lists.find((candidate) => candidate.id === ctx.route.id);
  if (!list) {
    return `<main class="screen">${detailHeader('Mis Listas')}<div class="empty-state">${icon('list', 'empty-icon')}<h2>Esa lista ya no existe.</h2></div></main>`;
  }
  const linkedProject = list.projectId
    ? data.projects.find((project) => project.id === list.projectId)
    : null;
  const directItems = sortedItems(list);
  const sublists = childListsOf(list.id, data.lists);
  const rows = buildDetailRows(list, data.lists, directItems, sublists, settings, ui);
  const progress = listProgress(list, data.lists);
  const ancestors = listAncestorsFor(list, data.lists);

  return `<main class="screen has-fab detail-screen">
    ${detailHeader(
      `<span class="icon-tile sub">${icon('list')}</span>
       <span class="detail-title">${escapeHtml(list.title)}</span>
       <button class="icon-button" data-action="list-menu" data-id="${escapeHtml(list.id)}" aria-label="Más Opciones De ${escapeHtml(list.title)}">${icon('more')}</button>`,
    )}
    ${breadcrumbHtml({
      rootLabel: 'Listas',
      rootAction: 'tab',
      rootTarget: 'lists',
      ancestors,
      current: list.title,
      action: 'open-list',
    })}
    <div class="detail-layout">
      <aside class="detail-aside">
        ${linkedProject ? `<button class="link-chip" data-action="open-project" data-id="${escapeHtml(linkedProject.id)}">${icon('folder', 'tiny')} En «${escapeHtml(linkedProject.title)}»</button>` : ''}
        <div class="list-summary">${listProgressBar(progress)}<span class="list-count">${progress.total ? `${progress.done} de ${progress.total}` : 'Sin ítems'}</span></div>
        ${
          progress.done > 0
            ? `<label class="toggle-row"><span>Ver Hechos (${progress.done})</span><input type="checkbox" class="switch" data-action="toggle-show-done-items" ${settings.showDoneListItems ? 'checked' : ''}></label>`
            : ''
        }
      </aside>
      <div class="detail-main">
        ${rows ? `<div class="list-rows" data-reorder-list="${escapeHtml(list.id)}">${rows}</div>` : `<div class="empty-state small">${icon('check-list', 'empty-icon')}<h2>Todavía no tenés ítems.</h2><p>Agregá el primero abajo.</p></div>`}
        <form class="inline-add bottom-add" data-add-item data-list="${escapeHtml(list.id)}">
          <input class="inline-input" name="title" placeholder="Agregar ítem…" maxlength="200" autocomplete="off" enterkeyhint="done" aria-label="Agregar ítem a ${escapeHtml(list.title)}">
          <button class="inline-submit" type="submit" aria-label="Agregar">${icon('plus')}</button>
        </form>
      </div>
    </div>
    <button class="fab" data-action="add-item-focus" aria-label="Agregar Ítem">${icon('plus')}</button>
  </main>`;
}

function buildDetailRows(list, lists, directItems, sublists, settings, ui) {
  const visibleItems = directItems.filter((item) => settings.showDoneListItems || !item.done);
  const visibleSublists = sublists;
  const rowObjects = [
    ...visibleItems.map((item) => ({ kind: 'item', position: item.position, item })),
    ...visibleSublists.map((sub) => ({ kind: 'list', position: sub.position, list: sub })),
  ].sort((a, b) => {
    if (a.position !== b.position) return a.position - b.position;
    if (a.kind !== b.kind) return a.kind === 'item' ? -1 : 1;
    return 0;
  });

  return rowObjects
    .map((row) => {
      if (row.kind === 'item') {
        return itemRow(row.item, { reorder: !row.item.done, showHandle: !row.item.done });
      }
      const sub = row.list;
      const subProgress = listProgress(sub, lists);
      const subChildren = childListsOf(sub.id, lists);
      const subItems = sortedItems(sub);
      const hasContent = Boolean(
        subItems.some((item) => settings.showDoneListItems || !item.done) || subChildren.length,
      );
      const collapsed = !hasContent || ui.collapsedLists.has(sub.id);
      const childRows = collapsed
        ? ''
        : buildDetailRows(
            { ...sub, items: sub.items || [] },
            lists,
            subItems,
            subChildren,
            settings,
            ui,
          );
      // Una sublista sin ítems ni hijas no necesita chevron de expansión ni
      // un tallo colgando: se ve cerrada y la fila entera abre la lista.
      const toggle = hasContent
        ? `<button class="sublist-toggle" data-action="toggle-collapse-list" data-id="${escapeHtml(sub.id)}" aria-label="${collapsed ? 'Expandir' : 'Colapsar'} ${escapeHtml(sub.title)}">${icon('chevron-down', `chevron ${collapsed ? 'collapsed' : ''}`)}</button>`
        : `<span class="sublist-toggle is-empty" aria-hidden="true">${icon('chevron-right', 'chevron')}</span>`;
      return `<div class="sublist-block ${collapsed ? 'is-collapsed' : ''}" data-drop-list="${escapeHtml(sub.id)}">
        <div class="sublist-row" data-reorder-id="${escapeHtml(sub.id)}">
          ${toggle}
          <button class="sublist-inner" data-action="open-list" data-id="${escapeHtml(sub.id)}">
            <span class="sublist-icon">${icon('list')}</span>
            <span class="sublist-title">${escapeHtml(sub.title)}</span>
            <span class="muted small">${subProgress.total ? `${subProgress.done} de ${subProgress.total}` : 'Sin ítems'}</span>
          </button>
          <span class="drag-handle" data-drag-handle aria-label="Mover ${escapeHtml(sub.title)}">${icon('drag', 'tiny')}</span>
        </div>
        ${childRows ? `<div class="sublist-children">${childRows}</div>` : ''}
      </div>`;
    })
    .join('');
}

function itemRow(item, options = {}) {
  const { reorder = false, showHandle = false } = options;
  const handle = showHandle
    ? `<span class="drag-handle" data-drag-handle aria-label="Mover ${escapeHtml(item.title)}">${icon('drag', 'tiny')}</span>`
    : '<span class="drag-spacer"></span>';
  return `<div class="item-row ${item.done ? 'is-done' : ''}" data-reorder-id="${escapeHtml(item.id)}">
    <button class="task-check ${item.done ? 'is-checked' : ''}" data-action="toggle-item" data-id="${escapeHtml(item.id)}" aria-label="${escapeHtml(item.title)}, ${item.done ? 'hecho' : 'pendiente'}">${item.done ? icon('check', 'check-mark') : ''}</button>
    <button class="item-title" data-action="edit-item" data-id="${escapeHtml(item.id)}">${escapeHtml(item.title)}</button>
    ${reorder ? handle : '<span class="drag-spacer"></span>'}
  </div>`;
}

function renderSettings(ctx) {
  const { settings, data, ui } = ctx;
  const themes = [
    { value: 'light', label: 'Claro', icon: 'sun' },
    { value: 'dark', label: 'Oscuro', icon: 'moon' },
    { value: 'system', label: 'Seguir al Sistema', icon: 'phone' },
  ];
  const trashCount = Array.isArray(data.trash) ? data.trash.length : 0;
  const platform = isMacPlatform() ? 'mac' : 'other';
  const groups = [...new Set(SHORTCUT_ACTIONS.map((action) => action.group))];
  return `<main class="screen settings-screen">
    ${header({ title: 'Ajustes' })}
    <section class="settings-group">
      <h3 class="section-title">Tema</h3>
      <div class="segmented" role="group" aria-label="Tema">
        ${themes
          .map(
            (theme) => `<button class="segmented-item ${settings.theme === theme.value ? 'is-active' : ''}" data-action="set-theme" data-theme="${theme.value}">${icon(theme.icon, 'tiny')}<span>${theme.label}</span></button>`,
          )
          .join('')}
      </div>
      <p class="help">Se aplica al instante y queda guardado en este dispositivo.</p>
    </section>

    <section class="settings-group">
      <h3 class="section-title">Portadas De Proyectos</h3>
      <div class="settings-card">
        <label class="settings-row settings-toggle-row">
          <span class="settings-icon">${icon('image', 'settings-icon')}</span>
          <span class="settings-main"><strong>Mostrar la portada al entrar al proyecto</strong><small>${settings.showProjectCover !== false ? 'La portada se ve de entrada.' : 'Requiere un toque para abrirse.'}</small></span>
          <input type="checkbox" class="switch" data-action="toggle-show-project-cover" ${settings.showProjectCover !== false ? 'checked' : ''}>
        </label>
      </div>
      <p class="help">Activado, la portada aparece apenas abrís el proyecto. Desactivado, queda un botón «Mostrar portada» para abrirla con un toque. En las pestañas y tarjetas la portada nunca se muestra.</p>
    </section>

    <section class="settings-group">
      <h3 class="section-title">Atajos</h3>
      <div class="settings-card shortcuts-card">
        ${groups
          .map(
            (group) => `<p class="shortcut-group">${escapeHtml(group)}</p>${SHORTCUT_ACTIONS.filter(
              (action) => action.group === group,
            )
              .map((action) => {
                const capturing = ui.captureShortcut === action.id;
                return `<button class="settings-row shortcut-row ${capturing ? 'is-capturing' : ''}" data-action="edit-shortcut" data-shortcut="${action.id}">
                  <span class="settings-main"><strong>${escapeHtml(action.label)}</strong><small>${escapeHtml(action.group)}</small></span>
                  ${capturing ? '<span class="shortcut-capture">Presioná las teclas…</span>' : `<kbd class="shortcut-key">${escapeHtml(formatCombo(settings.shortcuts?.[action.id], platform))}</kbd>`}
                </button>`;
              })
              .join('')}`,
          )
          .join('')}
        <button class="settings-row" data-action="reset-shortcuts">${icon('restore', 'settings-icon')}<span class="settings-main"><strong>Restaurar Atajos</strong><small>Vuelven las combinaciones originales.</small></span></button>
      </div>
      <p class="help">Funcionan en la versión de escritorio. Tocá uno para cambiar la combinación.</p>
    </section>

    <section class="settings-group">
      <h3 class="section-title">Tus Datos</h3>
      <div class="settings-card">
        <button class="settings-row" data-action="export-data">${icon('download', 'settings-icon')}<span class="settings-main"><strong>Exportar Todo</strong><small>Guardá un archivo JSON con todo.</small></span>${icon('chevron-right', 'chevron muted')}</button>
        <button class="settings-row" data-action="import-data">${icon('upload', 'settings-icon')}<span class="settings-main"><strong>Importar JSON</strong><small>Reemplazá todo con un archivo exportado antes.</small></span>${icon('chevron-right', 'chevron muted')}</button>
      </div>
    </section>

    <section class="settings-group">
      <h3 class="section-title">Papelera</h3>
      <div class="settings-card">
        <button class="settings-row" data-action="open-trash">${icon('trash', 'settings-icon')}<span class="settings-main"><strong>Cosas Eliminadas</strong><small>${trashCount ? `${trashCount} ${trashCount === 1 ? 'elemento' : 'elementos'} · se guardan ${TRASH_RETENTION_DAYS} días` : 'Está vacía.'}</small></span>${icon('chevron-right', 'chevron muted')}</button>
      </div>
      <p class="help">Podés restaurar proyectos, listas, tareas e ítems. Lo que no restaures se borra solo a los ${TRASH_RETENTION_DAYS} días.</p>
    </section>

    <section class="settings-group">
      <h3 class="section-title">Privacidad</h3>
      <div class="privacy-card">
        ${icon('shield', 'privacy-icon')}
        <div>
          <strong>Tus datos quedan en este dispositivo.</strong>
          <p>List Master no tiene cuenta, nube, analytics ni servidor. Las tareas se guardan en el almacenamiento local del navegador y nunca se envían a ningún lado.</p>
          <p>El sitio solo entrega los archivos de la app. No puede leer lo que escribís. Igual, hacé un export de vez en cuando: si borrás la app o el sistema limpia los datos, el archivo es tu respaldo.</p>
        </div>
      </div>
    </section>

    <section class="settings-group">
      <h3 class="section-title">Instalar en iPhone</h3>
      <div class="settings-card install-card">
        <ol>
          <li>Abrí esta dirección en <strong>Safari</strong>.</li>
          <li>Tocá <strong>Compartir</strong> y después <strong>Agregar a Inicio</strong>.</li>
          <li>Usala siempre desde el ícono: ahí los datos viven separados de una pestaña normal.</li>
        </ol>
        <p class="help">Si ya cargaste datos en una pestaña de Safari, exportalos ahí e importalos dentro del ícono.</p>
      </div>
    </section>

    <section class="settings-group about">
      <h3 class="section-title">Acerca De</h3>
      <div class="settings-card">
        <div class="settings-row static"><span class="settings-main"><strong>List Master</strong><small>Versión ${ctx.version} · PWA</small></span></div>
        <div class="settings-row static"><span class="settings-main"><strong>Hecho Para Vos</strong><small>Sin cuenta, sin nube, sin analytics.</small></span></div>
      </div>
    </section>
  </main>`;
}

function renderTrash(ctx) {
  const { data } = ctx;
  const entries = Array.isArray(data.trash) ? data.trash : [];
  const body = entries.length
    ? `<div class="stack trash-stack">${entries
        .map((entry) => {
          const days = trashDaysLeft(entry);
          const kind = trashKindMeta(entry.kind);
          return `<article class="card trash-card">
            <div class="trash-row">
              <span class="icon-tile sub">${icon(kind.icon)}</span>
              <span class="trash-main">
                <strong>${escapeHtml(entry.title || kind.label)}</strong>
                <small>${escapeHtml(kind.label)} · ${days === 0 ? 'Se borra hoy' : `Quedan ${days} ${days === 1 ? 'día' : 'días'}`}</small>
              </span>
              <button class="text-button" data-action="restore-trash-entry" data-id="${escapeHtml(entry.id)}">${icon('restore', 'tiny')} Restaurar</button>
              <button class="icon-button danger" data-action="delete-trash-entry" data-id="${escapeHtml(entry.id)}" aria-label="Eliminar Para Siempre ${escapeHtml(entry.title || kind.label)}">${icon('trash')}</button>
            </div>
          </article>`;
        })
        .join('')}</div>`
    : `<div class="empty-state">${icon('trash', 'empty-icon')}<h2>La papelera está vacía.</h2><p>Cuando elimines algo, va a quedar acá ${TRASH_RETENTION_DAYS} días por si lo necesitás.</p></div>`;

  return `<main class="screen trash-screen">
    ${detailHeader(`<span class="detail-title">Papelera</span>${entries.length ? `<button class="text-button danger" data-action="empty-trash">Vaciar</button>` : ''}`)}
    <p class="help trash-help">Se guardan ${TRASH_RETENTION_DAYS} días y también hay un máximo de ${MAX_TRASH_ENTRIES} elementos. Lo más viejo se borra primero.</p>
    ${body}
  </main>`;
}

function trashKindMeta(kind) {
  if (kind === 'project') return { label: 'Proyecto', icon: 'folder' };
  if (kind === 'list') return { label: 'Lista', icon: 'list' };
  if (kind === 'item') return { label: 'Ítem de lista', icon: 'check' };
  return { label: 'Tarea', icon: 'check-list' };
}

// Componentes

export function header({ title, subtitle = null }) {
  return `<header class="page-header"><h1>${escapeHtml(title)}</h1>${subtitle ? `<p class="subtitle">${escapeHtml(subtitle)}</p>` : ''}</header>`;
}

function detailHeader(content) {
  return `<header class="detail-header"><button class="icon-button" data-action="back" aria-label="Volver">${icon('back')}</button>${content}</header>`;
}

export function progressPill(progress) {
  if (!hasTasks(progress)) {
    return `<div class="progress-pill is-empty"><span>Sin tareas todavía</span></div>`;
  }
  const percentage = progressPercentage(progress);
  return `<div class="progress-pill ${percentage === 100 ? 'is-complete' : ''}">
    <div class="progress-text"><strong>${progress.done} de ${progress.total}</strong><span>${percentage}%</span></div>
    <div class="progress-track"><div class="progress-fill" style="width:${percentage}%"></div></div>
  </div>`;
}

function progressBar(progress) {
  if (!hasTasks(progress)) return `<span class="thin-bar"><span></span></span>`;
  return `<span class="thin-bar"><span style="width:${progressPercentage(progress)}%"></span></span>`;
}

function listProgressBar(progress) {
  const percentage = progress.total ? Math.round((progress.done * 100) / progress.total) : 0;
  return `<span class="thin-bar list-bar"><span style="width:${percentage}%"></span></span>`;
}

export function statusChip(status) {
  const meta = statusMeta(status);
  return `<span class="chip chip-status tone-${meta.tone}">${icon(meta.icon, 'chip-icon')}${escapeHtml(meta.label)}</span>`;
}

export function priorityChip(priority) {
  const meta = priorityMeta(priority);
  if (!meta) return `<span class="chip chip-priority tone-neutral">${icon('flag', 'chip-icon')}Sin Prioridad</span>`;
  return `<span class="chip chip-priority tone-${meta.tone}">${icon('flag', 'chip-icon')}${escapeHtml(meta.label)}</span>`;
}

// Propiedades con desplegable en el lugar. En escritorio no hace falta abrir
// una hoja para cambiar prioridad o estado: la lista de opciones crece debajo.
function propertiesHtml(project, inlineMenu) {
  const priorityOpen =
    inlineMenu?.type === 'priority' && inlineMenu.projectId === project.id;
  const statusOpen = inlineMenu?.type === 'status' && inlineMenu.projectId === project.id;
  return `<div class="property-group">
      <button class="property-row ${priorityOpen ? 'is-open' : ''}" data-action="toggle-inline-priority" data-id="${escapeHtml(project.id)}" aria-expanded="${priorityOpen}">${icon('flag', 'property-icon')}<span>Prioridad</span>${priorityChip(project.priority)}</button>
      ${priorityOpen ? inlineMenuHtml('priority', project) : ''}
    </div>
    <div class="property-group">
      <button class="property-row ${statusOpen ? 'is-open' : ''}" data-action="toggle-inline-status" data-id="${escapeHtml(project.id)}" aria-expanded="${statusOpen}">${icon(statusMeta(project.status).icon, 'property-icon')}<span>Estado</span>${statusChip(project.status)}</button>
      ${statusOpen ? inlineMenuHtml('status', project) : ''}
    </div>`;
}

// Objetivo del proyecto: se lee con los saltos de línea originales y se
// edita en el lugar, sin abrir la hoja completa del proyecto.
function objectiveHtml(project, ui) {
  if (ui.objectiveEditing === project.id) {
    return `<form class="objective-card is-editing" data-objective-form data-id="${escapeHtml(project.id)}">
      <span class="objective-label">Objetivo</span>
      <textarea class="input textarea objective-textarea" name="description" maxlength="2000" rows="4" placeholder="Para qué existe este proyecto">${escapeHtml(project.description || '')}</textarea>
      <div class="objective-actions">
        <button type="button" class="text-button" data-action="cancel-objective">Cancelar</button>
        <button type="submit" class="primary-button">Guardar</button>
      </div>
    </form>`;
  }
  const hasDescription = Boolean(project.description);
  return `<div class="objective-card ${hasDescription ? '' : 'is-empty'}">
    <div class="objective-head">
      <span class="objective-label">Objetivo</span>
      <button type="button" class="text-button objective-edit" data-action="edit-project-objective" data-id="${escapeHtml(project.id)}" aria-label="${hasDescription ? 'Editar' : 'Agregar'} objetivo de ${escapeHtml(project.title)}">${hasDescription ? 'Editar' : 'Agregar'}</button>
    </div>
    ${hasDescription ? `<div class="project-description rich-text">${richTextHtml(project.description)}</div>` : '<button type="button" class="objective-placeholder-button" data-action="edit-project-objective" data-id="${escapeHtml(project.id)}"><span class="objective-placeholder">Agregar un objetivo…</span></button>'}
  </div>`;
}

export function selectionBarHtml(ctx) {
  const count = ctx.ui.selectedTasks?.size || 0;
  if (!count) return '';
  return `<div class="selection-bar" role="toolbar" aria-label="Tareas seleccionadas">
    <span class="selection-count">${count} ${count === 1 ? 'tarea' : 'tareas'}</span>
    <div class="selection-actions">
      <button type="button" class="selection-action" data-action="copy-selected">Copiar</button>
      <button type="button" class="selection-action" data-action="cut-selected">Cortar</button>
      <button type="button" class="selection-action" data-action="paste-tasks">Pegar</button>
      <button type="button" class="selection-action is-primary" data-action="clear-selection">Listo</button>
    </div>
  </div>`;
}

function inlineMenuHtml(type, project) {
  const status = type === 'status';
  const current = status ? project.status : project.priority || '';
  const options = status
    ? PROJECT_STATUSES.map((entry) => ({
        value: entry.value,
        label: entry.label,
        tone: entry.tone,
        icon: entry.icon,
      }))
    : [
        { value: '', label: 'Sin Prioridad', tone: 'neutral', icon: 'flag' },
        ...PRIORITIES.map((entry) => ({
          value: entry.value,
          label: entry.label,
          tone: entry.tone,
          icon: 'flag',
        })),
      ];
  return `<div class="inline-menu" role="menu" aria-label="${status ? 'Estado' : 'Prioridad'}">
    ${options
      .map(
        (option) => `<button type="button" class="inline-option" role="menuitemradio" aria-checked="${current === option.value}" data-action="${status ? 'choose-inline-status' : 'choose-inline-priority'}" data-id="${escapeHtml(project.id)}" data-value="${escapeHtml(option.value)}">
          <span class="inline-option-icon tone-${option.tone}">${icon(option.icon, 'small-icon')}</span>
          <span class="inline-option-label">${escapeHtml(option.label)}</span>
          ${current === option.value ? icon('check', 'inline-check') : ''}
        </button>`,
      )
      .join('')}
  </div>`;
}

function taskRow(task, ctx, { project, draggable = false }) {
  const due = task.dueDate ? formatShortDate(task.dueDate) : null;
  const overdue = task.dueDate && !task.done && isOverdue(task.dueDate);
  const blockedBy = taskBlockedBy(task, ctx.data.tasks, ctx.data.projects, ctx.data.lists);
  const state = normalizeTaskState(task.state);
  const stateMeta = taskStateMeta(state);
  const selected = Boolean(ctx.ui.selectedTasks?.has(task.id));
  const stateClass = !task.done && state !== 'pendiente' ? ` is-${state}` : '';
  const stateMark = task.done
    ? icon('check', 'check-mark')
    : state === 'en_curso'
      ? '<span class="state-progress" aria-hidden="true"></span>'
      : state === 'en_pausa'
        ? '<span class="state-pause" aria-hidden="true"><i></i><i></i></span>'
        : '';
  const blockerHint = taskBlockerMessage(blockedBy);
  const check = blockedBy
    ? `<button class="task-check is-blocked" data-action="blocked-task" data-id="${escapeHtml(task.id)}" title="${escapeHtml(blockerHint)}" aria-label="${escapeHtml(task.title)}, bloqueada: ${escapeHtml(blockerHint)}">${icon('lock', 'check-mark lock-mark')}</button>`
    : `<button class="task-check ${task.done ? 'is-checked' : ''}${stateClass}" data-action="toggle-task" data-id="${escapeHtml(task.id)}" aria-label="${escapeHtml(task.title)}, ${task.done ? 'hecha' : `pendiente, ${stateMeta.label.toLowerCase()}`}">${stateMark}</button>`;
  const handle = draggable
    ? `<span class="drag-handle task-drag-handle" data-drag-handle aria-label="Mover ${escapeHtml(task.title)}">${icon('drag', 'tiny')}</span>`
    : '';
  return `<div class="task-row ${task.done ? 'is-done' : ''} ${blockedBy ? 'is-blocked' : ''} ${selected ? 'is-selected' : ''}" data-task-id="${escapeHtml(task.id)}" data-project-id="${escapeHtml(project.id)}">
    ${check}
    <button class="task-main" data-action="open-task" data-id="${escapeHtml(task.id)}" data-project="${escapeHtml(project.id)}">
      <span class="task-title">${escapeHtml(task.title)}</span>
      ${
        due || task.priority
          ? `<span class="task-meta">${task.priority ? `<span class="priority-dot tone-${priorityMeta(task.priority).tone}"></span>` : ''}${due ? `<span class="${overdue ? 'overdue' : ''}">${icon('calendar', 'tau')}${due}</span>` : ''}</span>`
          : ''
      }
    </button>
    ${handle}
  </div>`;
}

/** Un subproyecto hecho (todas sus tareas o marcado Terminado) se oculta con "Ver hechas". */
function isSubprojectComplete(project, data) {
  const progress = progressFor(project.id, data.projects, data.tasks);
  if (!hasTasks(progress)) return false;
  return isComplete(progress) || project.status === 'Terminado';
}

function projectTreeHtml(project, ctx, { includeRootChildren }) {
  const { data, settings } = ctx;
  const tasksByProject = new Map();
  data.tasks.forEach((task) => {
    if (!tasksByProject.has(task.projectId)) tasksByProject.set(task.projectId, []);
    tasksByProject.get(task.projectId).push(task);
  });

  function renderLevel(current) {
    const ownTasks = sortTasks(tasksByProject.get(current.id) || []).filter(
      (task) => settings.showDoneTasks || !task.done,
    );
    const subprojects = childrenOf(current.id, data.projects).filter(
      (subproject) => settings.showDoneTasks || !isSubprojectComplete(subproject, data),
    );
    const items = [
      ...ownTasks.map((task) => ({ kind: 'task', task })),
      ...subprojects.map((subproject) => ({ kind: 'project', project: subproject })),
    ];
    if (!items.length) return '';
    return items
      .map((item) => {
        if (item.kind === 'task') {
          return `<div class="tree-task">${taskRow(item.task, ctx, { project: current, draggable: true })}</div>`;
        }
        const sub = item.project;
        const subProgress = progressFor(sub.id, data.projects, data.tasks);
        return `<div class="tree-project">
          <button class="subproject-row" data-action="open-project" data-id="${escapeHtml(sub.id)}" data-drop-project="${escapeHtml(sub.id)}">
            <span class="tree-branch"></span>
            <span class="icon-tile small ${sub.parentId ? 'sub' : ''}">${projectIconMarkup(sub)}</span>
            <span class="subproject-title ${sub.status === 'Cancelado' ? 'muted' : ''}">${escapeHtml(sub.title)}</span>
            <span class="subproject-count">${hasTasks(subProgress) ? `${subProgress.done} de ${subProgress.total}` : 'Sin tareas'}</span>
            ${icon('chevron-right', 'chevron muted')}
          </button>
          <div class="subproject-children" data-project-id="${escapeHtml(sub.id)}" data-drop-project="${escapeHtml(sub.id)}">${renderLevel(sub)}</div>
        </div>`;
      })
      .join('');
  }

  return includeRootChildren ? renderLevel(project) : '';
}

function projectAncestorsFor(project, projects) {
  return ancestorsFor(project, projects);
}

function listAncestorsFor(list, lists) {
  return ancestorsFor(list, lists);
}

function ancestorsFor(item, collection) {
  const index = new Map(collection.map((candidate) => [candidate.id, candidate]));
  const result = [];
  let current = index.get(item.id);
  const visited = new Set([item.id]);
  while (current && current.parentId) {
    if (visited.has(current.parentId)) break;
    current = index.get(current.parentId);
    if (!current) break;
    visited.add(current.id);
    result.unshift(current);
  }
  return result;
}

function breadcrumbHtml({ rootLabel, rootAction, rootTarget, ancestors = [], current, action }) {
  const root = `<button class="breadcrumb-link" data-action="${rootAction}"${rootTarget ? ` data-tab="${rootTarget}"` : ''}>${escapeHtml(rootLabel)}</button>`;
  const middle = ancestors
    .map(
      (ancestor) =>
        `<button class="breadcrumb-link" data-action="${action}" data-id="${escapeHtml(ancestor.id)}">${escapeHtml(ancestor.title)}</button>`,
    )
    .join('<span class="breadcrumb-sep" aria-hidden="true">/</span>');
  return `<nav class="breadcrumb desktop-breadcrumb" aria-label="Ubicación">${root}<span class="breadcrumb-sep" aria-hidden="true">/</span>${middle ? `${middle}<span class="breadcrumb-sep" aria-hidden="true">/</span>` : ''}<span class="breadcrumb-current" aria-current="page">${escapeHtml(current)}</span></nav>`;
}

function projectMatchesFilter(project, filter) {
  const statuses = filter.statuses || [];
  const priorities = filter.priorities || [];
  return statuses.includes(project.status) && priorities.includes(project.priority ?? null);
}

function compareProjectOrder(a, b) {
  const rank = (priority) => (priority === 'Alta' ? 0 : priority === 'Media' ? 1 : priority === 'Baja' ? 2 : 3);
  const diff = rank(a.priority) - rank(b.priority);
  if (diff !== 0) return diff;
  if (a.createdAt !== b.createdAt) return a.createdAt < b.createdAt ? -1 : 1;
  return a.id < b.id ? -1 : 1;
}

function sameSet(values, expected) {
  if (!Array.isArray(values) || values.length !== expected.length) return false;
  return expected.every((value) => values.includes(value));
}

export function formatShortDate(isoDate) {
  const [year, month, day] = isoDate.split('-').map(Number);
  const date = new Date(year, month - 1, day);
  const text = new Intl.DateTimeFormat('es-AR', {
    weekday: 'short',
    day: 'numeric',
    month: 'short',
  }).format(date);
  return capitalize(text.replaceAll('.', ''));
}

export function formatLongDate(isoDate) {
  const [year, month, day] = isoDate.split('-').map(Number);
  const date = new Date(year, month - 1, day);
  const text = new Intl.DateTimeFormat('es-AR', {
    weekday: 'long',
    day: 'numeric',
    month: 'long',
  }).format(date);
  return capitalize(text);
}

export function isOverdue(isoDate) {
  const today = new Date();
  const local = `${today.getFullYear()}-${String(today.getMonth() + 1).padStart(2, '0')}-${String(today.getDate()).padStart(2, '0')}`;
  return isoDate < local;
}

function capitalize(text) {
  return text.charAt(0).toUpperCase() + text.slice(1);
}

export function projectOptionsForPicker(projects, currentId = null) {
  return flattenProjects(projects).filter((row) => row.project.id !== currentId);
}

export function listOptionsForPicker(lists, currentId = null) {
  const result = [];
  const walk = (parentId, depth) => {
    childListsOf(parentId, lists).forEach((list) => {
      if (list.id !== currentId) {
        result.push({ list, depth });
        walk(list.id, depth + 1);
      }
    });
  };
  walk(null, 0);
  return result;
}

export function listDepthSafe(list, lists) {
  // Se usa en el editor para decidir si todavía puede tener sublistas.
  return list ? canHaveSubprojectSafe(list.id, lists) : true;
}

function canHaveSubprojectSafe(listId, lists) {
  const index = new Map(lists.map((list) => [list.id, list]));
  let current = index.get(listId);
  if (!current) return false;
  let depth = 0;
  const visited = new Set([listId]);
  while (current.parentId) {
    if (visited.has(current.parentId)) return false;
    current = index.get(current.parentId);
    if (!current) return false;
    visited.add(current.id);
    depth += 1;
  }
  return depth < 3;
}

export { canHaveSubproject, subtreeIds, isClosed };
