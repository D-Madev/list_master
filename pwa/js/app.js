// List Master PWA. Toda la lógica vive acá: estado, ruteo, eventos y hojas.
// No se hace ninguna petición de red después de cargar los archivos.

import {
  ALL_PRIORITIES,
  DEFAULT_STATUSES,
  DomainError,
  MAX_COVER_DIMENSION,
  MAX_COVER_LENGTH,
  MAX_ITEM_TITLE_LENGTH,
  MAX_SUBPROJECT_DEPTH,
  MAX_TRASH_ENTRIES,
  PRIORITIES,
  PROJECT_STATUSES,
  TASK_STATES,
  TRASH_RETENTION_DAYS,
  canHaveSublist,
  canHaveSubproject,
  clearMissingTaskDependencies,
  flattenLists,
  flattenProjects,
  isClosed,
  listDepth,
  listProgress,
  mergeReorder,
  moveItemBetweenLists,
  normalizeCover,
  normalizeDescription,
  normalizeIcon,
  normalizeLocation,
  normalizeTaskState,
  normalizeTitle,
  nowIso,
  newId,
  priorityMeta,
  projectDepth,
  pruneTrash,
  subtreeIds,
  taskBlockedBy,
  taskBlockerMessage,
  taskStateMeta,
  taskBlocker,
  validListParents,
  validProjectParents,
  wouldCreateTaskCycle,
} from './domain.js';
import { decodeBackup, encodeBackup } from './backup.js';
import { loadData, loadSettings, saveData, saveSettings } from './store.js';
import { ICON_KEYS, escapeHtml, icon, projectIconMarkup } from './icons.js';
import { attachLocationField } from './location.js';
import { richTextHtml } from './links.js';
import { applyEmoji, emojiQueryAt, searchEmojis } from './emoji.js';
import {
  DEFAULT_SHORTCUTS,
  assignShortcut,
  comboFromEvent,
  comboIsValid,
  findShortcutAction,
  formatCombo,
  isMacPlatform,
  normalizeShortcuts,
} from './shortcuts.js';
import {
  formatLongDate,
  needsNav,
  renderNav,
  renderScreen,
  renderSearchResults,
  selectionBarHtml,
} from './views.js';
import { createSearchIndex, foldText, highlightHtml } from './search.js';

const APP_VERSION = '2.13.1';
// Tachar tarda en verse y la fila se va suave: se re-renderiza al final.
const COMPLETION_LEAVE_MS = 620;
const COMPLETION_TOTAL_MS = 900;
const DEFAULT_SETTINGS = {
  theme: 'system',
  showDoneTasks: false,
  showDoneListItems: false,
  showProjectCover: true,
  filter: {
    statuses: [...DEFAULT_STATUSES],
    priorities: [...ALL_PRIORITIES],
  },
  shortcuts: { ...DEFAULT_SHORTCUTS },
};

let data = { projects: [], tasks: [], lists: [], trash: [] };
let settings = cloneSettings(DEFAULT_SETTINGS);
let route = parseRoute(location.hash);
let ui = {
  expandedProjects: new Set(),
  expandedLists: new Set(),
  collapsedLists: new Set(),
  addingProjectId: null,
  selectedTasks: new Set(),
  openCovers: new Set(),
  inlineMenu: null,
  objectiveEditing: null,
  captureShortcut: null,
};
let searchState = { query: '', open: false, activeIndex: -1, results: [], mobileOpen: false };
let searchIndex = null;
let mobileSearchActive = false;
// Un resultado de búsqueda puede pedir abrir una hoja después de navegar.
let pendingSheet = null;
let taskClipboard = null;
let emojiState = { input: null, token: null, items: [], active: 0 };
let emojiPopup = null;

const sheets = [];
let saveTimer = null;
let toastTimer = null;
let toastClearTimer = null;
let toastAction = null;
let suppressClick = false;
let dragState = null;
let dragScrollFrame = null;
let longPress = null;
let longPressFired = false;
const LONG_PRESS_MS = 450;

const appRoot = document.getElementById('app');
const navRoot = document.getElementById('nav-root');
const mobileSearchRoot = document.getElementById('mobile-search-root');
const overlayRoot = document.getElementById('overlay-root');
const toastRoot = document.getElementById('toast-root');
const importInput = document.getElementById('import-input');

// Arranque

async function boot() {
  // El servidor del celular inyecta js/remote.js en el <head>. Ese módulo pide
  // el código y deja listo LM_REMOTE al final; hay que esperarlo antes de leer,
  // si no arrancaríamos con la base local vacía y nunca se refrescaría.
  if (!globalThis.LM_REMOTE && document.querySelector('script[src$="js/remote.js"]')) {
    try {
      await import('./remote.js');
    } catch (error) {
      console.warn('No se pudo iniciar el modo remoto.', error);
    }
  }
  data = await loadData();
  data = normalizeData(data);
  settings = normalizeSettings(loadSettings(DEFAULT_SETTINGS));
  applyTheme();
  bindEvents();
  if (!location.hash) {
    history.replaceState(null, '', '#/pending');
    route = parseRoute(location.hash);
  }
  render();
  if (globalThis.LM_REMOTE) {
    // Modo remoto: el celular avisa cuando cambió algo y se vuelve a pintar,
    // salvo que haya una hoja abierta o alguien escribiendo.
    document.body.classList.add('is-remote');
    window.addEventListener('lm-remote-updated', async () => {
      const active = document.activeElement;
      if (sheets.length) return;
      if (active && active.matches('input, textarea, select')) return;
      try {
        data = normalizeData(await globalThis.LM_REMOTE.load());
        render({ preserveScroll: true });
      } catch {
        // Se reintenta en el próximo sondeo.
      }
    });
  } else {
    registerServiceWorker();
  }
}

// Ruteo

function parseRoute(hash) {
  const path = String(hash || '').replace(/^#\/?/, '').split('?')[0];
  const [name, id] = path.split('/');
  if (name === 'project' && id) return { name: 'project', id: decodeURIComponent(id) };
  if (name === 'list' && id) return { name: 'list', id: decodeURIComponent(id) };
  if (['pending', 'projects', 'lists', 'settings', 'trash'].includes(name)) return { name };
  return { name: 'pending' };
}

function navigate(name, id = null) {
  closeAllSheets();
  clearSearch();
  ui.selectedTasks.clear();
  ui.openCovers.clear();
  ui.inlineMenu = null;
  ui.objectiveEditing = null;
  const target = `#/${name}${id ? `/${encodeURIComponent(id)}` : ''}`;
  if (location.hash === target) {
    route = parseRoute(target);
    render();
    flushPendingSheet();
    return;
  }
  location.hash = target;
}

function handleHashChange() {
  route = parseRoute(location.hash);
  closeAllSheets();
  clearSearch();
  ui.selectedTasks.clear();
  ui.openCovers.clear();
  ui.inlineMenu = null;
  ui.objectiveEditing = null;
  render();
  flushPendingSheet();
}

// Buscador del escritorio

function currentSearchIndex() {
  if (!searchIndex) searchIndex = createSearchIndex(data);
  return searchIndex;
}

function clearSearch() {
  searchState = {
    query: '',
    open: false,
    activeIndex: -1,
    results: [],
    mobileOpen: false,
  };
  mobileSearchActive = false;
}

function flushPendingSheet() {
  if (!pendingSheet) return;
  const pending = pendingSheet;
  pendingSheet = null;
  if (pending.type === 'task') openTaskSheet(pending.id);
  else if (pending.type === 'item') openItemSheet(pending.id);
}

function focusSearch() {
  const input = navRoot.querySelector('#global-search');
  if (!input) return;
  searchState.open = true;
  updateSearchUi();
  input.focus();
  input.select();
}

function updateSearchUi() {
  const input = navRoot.querySelector('#global-search');
  const panel = navRoot.querySelector('#global-search-results');
  if (!input || !panel) return;
  searchState.results = currentSearchIndex().search(searchState.query);
  if (searchState.activeIndex >= searchState.results.length) {
    searchState.activeIndex = searchState.results.length - 1;
  }
  const open = searchState.open && searchState.query.trim().length > 0;
  input.setAttribute('aria-expanded', open ? 'true' : 'false');
  panel.outerHTML = renderSearchResults(searchState);
  positionSearchPanel();
}

function positionSearchPanel() {
  const field = navRoot.querySelector('.nav-search-field');
  const panel = navRoot.querySelector('#global-search-results');
  if (!field || !panel) return;
  const rect = field.getBoundingClientRect();
  panel.style.left = `${Math.round(rect.left)}px`;
  panel.style.top = `${Math.round(rect.bottom + 8)}px`;
  panel.style.width = `${Math.round(Math.max(rect.width, 360))}px`;
}

// Buscador de móvil. Vive en una capa propia: el campo aparece centrado y,
// al enfocarlo, sube arriba y deja lugar a los resultados.

function openMobileSearch() {
  searchState = {
    query: '',
    open: true,
    activeIndex: 0,
    results: [],
    mobileOpen: true,
  };
  mobileSearchActive = false;
  render({ preserveScroll: true });
}

function closeMobileSearch() {
  if (!searchState.mobileOpen) return;
  searchState = {
    query: '',
    open: false,
    activeIndex: -1,
    results: [],
    mobileOpen: false,
  };
  mobileSearchActive = false;
  render({ preserveScroll: true });
}

function renderMobileSearch() {
  if (!mobileSearchRoot) return;
  document.body.classList.toggle('mobile-search-open', Boolean(searchState.mobileOpen));
  if (!searchState.mobileOpen) {
    mobileSearchRoot.innerHTML = '';
    return;
  }
  const previousInput = mobileSearchRoot.querySelector('#mobile-search-input');
  const hadFocus = previousInput && document.activeElement === previousInput;
  const caret = hadFocus ? previousInput.selectionStart : null;
  const query = searchState.query;
  const active = mobileSearchActive || query.trim().length > 0;
  mobileSearchRoot.innerHTML = `<div class="mobile-search-layer ${active ? 'is-active' : ''}" data-mobile-search>
    <div class="mobile-search-bar">
      <button type="button" class="icon-button" data-action="close-mobile-search" aria-label="Cerrar búsqueda">${icon('back')}</button>
      <div class="mobile-search-field">
        ${icon('search', 'mobile-search-icon')}
        <input
          id="mobile-search-input"
          class="mobile-search-input"
          type="search"
          name="mobile-search"
          placeholder="Buscar tareas y proyectos…"
          autocomplete="off"
          autocapitalize="off"
          spellcheck="false"
          aria-label="Buscar en List Master"
          aria-controls="mobile-search-results"
          aria-expanded="${query.trim().length > 0 ? 'true' : 'false'}"
          value="${escapeHtml(query)}"
        />
        ${query.trim() ? `<button type="button" class="icon-button small" data-action="clear-mobile-search" aria-label="Borrar búsqueda">${icon('close', 'tiny')}</button>` : ''}
      </div>
    </div>
    <p class="mobile-search-hint" ${query.trim() ? 'hidden' : ''}>Buscá una tarea, un proyecto o una lista. Los resultados muestran el camino completo.</p>
    ${renderSearchResults(searchState, { id: 'mobile-search-results', className: 'mobile-search-results' })}
  </div>`;
  if (hadFocus) {
    const input = mobileSearchRoot.querySelector('#mobile-search-input');
    if (input) {
      input.focus();
      const position = Math.min(caret ?? query.length, query.length);
      input.setSelectionRange(position, position);
    }
  }
}

function updateMobileSearchUi() {
  if (!searchState.mobileOpen) return;
  const layer = mobileSearchRoot.querySelector('.mobile-search-layer');
  if (!layer) return;
  const query = searchState.query;
  const active = mobileSearchActive || query.trim().length > 0;
  layer.classList.toggle('is-active', active);
  const hint = mobileSearchRoot.querySelector('.mobile-search-hint');
  if (hint) hint.hidden = query.trim().length > 0;
  const input = mobileSearchRoot.querySelector('#mobile-search-input');
  if (input) {
    input.setAttribute('aria-expanded', query.trim().length > 0 ? 'true' : 'false');
    if (input.value !== query) {
      const focused = document.activeElement === input;
      const caret = focused ? input.selectionStart : null;
      input.value = query;
      if (focused) {
        const position = Math.min(caret ?? query.length, query.length);
        input.setSelectionRange(position, position);
      }
    }
  }
  const panel = mobileSearchRoot.querySelector('#mobile-search-results');
  if (panel) {
    panel.outerHTML = renderSearchResults(searchState, {
      id: 'mobile-search-results',
      className: 'mobile-search-results',
    });
  }
}

function openSearchResult(element) {
  const kind = element.dataset.kind;
  const id = element.dataset.id;
  const parentId = element.dataset.parent;
  if (kind === 'project') {
    navigate('project', id);
    return;
  }
  if (kind === 'list') {
    navigate('list', id);
    return;
  }
  if (kind === 'task') {
    if (route.name === 'project' && route.id === parentId) {
      clearSearch();
      render({ preserveScroll: true });
      openTaskSheet(id);
    } else {
      pendingSheet = { type: 'task', id };
      navigate('project', parentId);
    }
    return;
  }
  if (kind === 'item') {
    if (route.name === 'list' && route.id === parentId) {
      clearSearch();
      render({ preserveScroll: true });
      openItemSheet(id);
    } else {
      pendingSheet = { type: 'item', id };
      navigate('list', parentId);
    }
  }
}

// Emoji al escribir «:nombre»

function hideEmojiSuggestions() {
  if (emojiPopup) {
    emojiPopup.remove();
    emojiPopup = null;
  }
  emojiState = { input: null, token: null, items: [], active: 0 };
}

function updateEmojiSuggestions(input) {
  if (!(input instanceof HTMLInputElement) && !(input instanceof HTMLTextAreaElement)) {
    hideEmojiSuggestions();
    return;
  }
  const token = emojiQueryAt(input.value, input.selectionStart ?? input.value.length);
  if (!token) {
    hideEmojiSuggestions();
    return;
  }
  const items = searchEmojis(token.query, 7);
  if (!items.length) {
    hideEmojiSuggestions();
    return;
  }
  const sameInput = emojiState.input === input;
  emojiState = {
    input,
    token,
    items,
    active: sameInput ? Math.min(emojiState.active, items.length - 1) : 0,
  };
  renderEmojiPopup();
}

function renderEmojiPopup() {
  const { input, items, active } = emojiState;
  if (!input || !items.length) {
    hideEmojiSuggestions();
    return;
  }
  if (!emojiPopup) {
    emojiPopup = document.createElement('div');
    emojiPopup.className = 'emoji-popup';
    emojiPopup.setAttribute('role', 'listbox');
    emojiPopup.setAttribute('aria-label', 'Sugerencias de emoji');
    document.body.appendChild(emojiPopup);
  }
  emojiPopup.innerHTML = items
    .map(
      (item, index) =>
        `<button type="button" class="emoji-suggestion ${index === active ? 'is-active' : ''}" role="option" aria-selected="${index === active}" data-action="pick-emoji" data-index="${index}">
          <span class="emoji-glyph" aria-hidden="true">${item.emoji}</span>
          <span class="emoji-name">${escapeHtml(item.label)}</span>
        </button>`,
    )
    .join('');
  positionEmojiPopup();
}

function positionEmojiPopup() {
  if (!emojiPopup || !emojiState.input) return;
  const rect = emojiState.input.getBoundingClientRect();
  const width = Math.max(180, Math.min(280, rect.width));
  const height = emojiPopup.offsetHeight || 240;
  const below = rect.bottom + 6;
  const top = below + height > window.innerHeight - 8 ? Math.max(8, rect.top - height - 6) : below;
  const left = Math.min(Math.max(8, rect.left), window.innerWidth - width - 8);
  emojiPopup.style.left = `${Math.round(left)}px`;
  emojiPopup.style.top = `${Math.round(top)}px`;
  emojiPopup.style.width = `${Math.round(width)}px`;
}

function moveEmojiSelection(step) {
  if (!emojiState.items.length) return;
  const count = emojiState.items.length;
  emojiState.active = (emojiState.active + step + count) % count;
  renderEmojiPopup();
  const active = emojiPopup?.querySelector('.emoji-suggestion.is-active');
  if (active) active.scrollIntoView({ block: 'nearest' });
}

function applyEmojiSuggestion(index = emojiState.active) {
  const { input, token, items } = emojiState;
  const item = items[index];
  if (!input || !token || !item) return;
  const result = applyEmoji(input.value, token, item.emoji);
  hideEmojiSuggestions();
  input.value = result.value;
  input.setSelectionRange(result.caret, result.caret);
  input.dispatchEvent(new Event('input', { bubbles: true }));
  input.focus();
}

// Render

function render({ preserveScroll = false } = {}) {
  hideEmojiSuggestions();
  // Los datos pueden haber cambiado: el índice se arma de nuevo en la próxima
  // búsqueda, no en cada tecla.
  searchIndex = null;
  const scroll = preserveScroll ? window.scrollY : 0;
  const searchHadFocus =
    document.activeElement instanceof HTMLElement &&
    document.activeElement.id === 'global-search';
  const ctx = { data, settings, ui, route, version: APP_VERSION };
  appRoot.innerHTML = renderScreen(ctx);
  if (ui.selectedTasks.size && (route.name === 'pending' || route.name === 'project')) {
    appRoot.insertAdjacentHTML('beforeend', selectionBarHtml(ctx));
  }
  // La barra se oculta en móvil con CSS fuera de las pestañas; en escritorio
  // queda como barra lateral también en el detalle de proyecto o lista.
  if (searchState.query.trim()) {
    searchState.results = currentSearchIndex().search(searchState.query);
    searchState.activeIndex = Math.min(searchState.activeIndex, searchState.results.length - 1);
  }
  navRoot.innerHTML = renderNav(route, searchState, settings.shortcuts);
  renderMobileSearch();
  document.body.classList.toggle('has-nav', needsNav(route));
  document.body.dataset.route = route.name;
  document.title = routeTitle(route);
  window.scrollTo(0, scroll);
  positionSearchPanel();
  // Un cambio remoto puede repintar mientras se escribe: no se pierde el foco.
  if (searchHadFocus) {
    const input = navRoot.querySelector('#global-search');
    if (input) {
      input.focus();
      input.setSelectionRange(input.value.length, input.value.length);
    }
  }
}

function routeTitle(current) {
  if (current.name === 'project') {
    const project = findProject(current.id);
    return project ? `${project.title} · List Master` : 'List Master';
  }
  if (current.name === 'list') {
    const list = findList(current.id);
    return list ? `${list.title} · List Master` : 'List Master';
  }
  const titles = {
    pending: 'Pendientes',
    projects: 'Mis Proyectos',
    lists: 'Mis Listas',
    settings: 'Ajustes',
    trash: 'Papelera',
  };
  return `${titles[current.name] || 'List Master'} · List Master`;
}

function renderOverlay({ focus = false } = {}) {
  hideEmojiSuggestions();
  const scrolls = Array.from(overlayRoot.querySelectorAll('.sheet-body')).map(
    (element) => element.scrollTop,
  );
  const entering = new Set();
  sheets.forEach((sheet) => {
    if (!sheet.__shown) entering.add(sheet);
  });
  overlayRoot.innerHTML = sheets
    .map((sheet, index) => {
      const html = renderSheet(sheet, index);
      return entering.has(sheet)
        ? html
            .replace('class="sheet-layer"', 'class="sheet-layer is-entering"')
            .replace('class="sheet ', 'class="sheet is-entering ')
        : html;
    })
    .join('');
  sheets.forEach((sheet) => {
    sheet.__shown = true;
  });
  overlayRoot.querySelectorAll('.sheet-body').forEach((element, index) => {
    if (scrolls[index] != null) element.scrollTop = scrolls[index];
  });
  document.body.classList.toggle('sheet-open', sheets.length > 0);
  if (focus && sheets.length) {
    const top = sheets[sheets.length - 1];
    if (top && top.focusField !== false) {
      requestAnimationFrame(() => {
        const input = overlayRoot.querySelector('.sheet-layer:last-child [data-autofocus]');
        if (input && typeof input.focus === 'function') input.focus();
      });
    }
  }
  const topSheet = sheets[sheets.length - 1];
  if (topSheet && topSheet.type === 'task') {
    const layer = overlayRoot.querySelector('.sheet-layer:last-child');
    if (layer) {
      attachLocationField(layer, (label) => {
        topSheet.draft.location = label;
      });
    }
  }
}

// Hojas

function pushSheet(sheet) {
  hideToast();
  sheets.push(sheet);
  renderOverlay({ focus: true });
}

function popSheet() {
  sheets.pop();
  renderOverlay();
}

function closeAllSheets() {
  if (!sheets.length) return;
  sheets.length = 0;
  renderOverlay();
}

function renderSheet(sheet, index) {
  switch (sheet.type) {
    case 'task':
      return renderTaskSheet(sheet, index);
    case 'project':
      return renderProjectSheet(sheet, index);
    case 'list':
      return renderListSheet(sheet, index);
    case 'item':
      return renderItemSheet(sheet, index);
    case 'project-menu':
      return renderProjectMenu(sheet, index);
    case 'list-menu':
      return renderListMenu(sheet, index);
    case 'status-picker':
      return renderStatusPicker(sheet, index);
    case 'priority-picker':
      return renderPriorityPicker(sheet, index);
    case 'project-picker':
      return renderProjectPicker(sheet, index);
    case 'list-picker':
      return renderListPicker(sheet, index);
    case 'task-picker':
      return renderTaskDependencyPicker(sheet, index);
    case 'icon-picker':
      return renderIconPicker(sheet, index);
    case 'filters':
      return renderFilters(sheet, index);
    case 'confirm':
      return renderConfirm(sheet, index);
    default:
      return '';
  }
}

function sheetShell(index, { title, body, footer = '', form = null, className = '' }) {
  const tag = form ? 'form' : 'div';
  const attrs = form ? ` data-sheet-form="${form}" novalidate` : '';
  return `<div class="sheet-layer" style="z-index:${100 + index}" data-sheet-layer="${index}">
    <div class="scrim" data-action="close-sheet" data-layer="${index}"></div>
    <${tag} class="sheet ${className}"${attrs} role="dialog" aria-modal="true" aria-label="${escapeHtml(title)}">
      <div class="sheet-grab" aria-hidden="true"></div>
      <header class="sheet-head">
        <h2>${escapeHtml(title)}</h2>
        <button type="button" class="icon-button" data-action="close-sheet" data-layer="${index}" aria-label="Cerrar">${icon('close')}</button>
      </header>
      <div class="sheet-body">${body}</div>
      ${footer ? `<footer class="sheet-foot">${footer}</footer>` : ''}
    </${tag}>
  </div>`;
}

function renderTaskSheet(sheet, index) {
  const draft = sheet.draft;
  const task = sheet.taskId ? findTask(sheet.taskId) : null;
  const project = findProject(draft.projectId);
  const dependency = draft.dependsOn ? findTask(draft.dependsOn) : null;
  const dependencyProject = draft.dependsOnProject ? findProject(draft.dependsOnProject) : null;
  const dependencyList = draft.dependsOnList ? findList(draft.dependsOnList) : null;
  const selectedState = normalizeTaskState(draft.state);
  const dependencyLabel = dependency
    ? `«${dependency.title}»`
    : dependencyProject
      ? `Proyecto: ${dependencyProject.title}`
      : dependencyList
        ? `Lista: ${dependencyList.title}`
        : 'Sin Dependencia';
  const dependencySub = dependency
    ? projectPathFor(dependency.projectId)
    : dependencyProject
      ? 'Debe estar Terminado'
      : dependencyList
        ? 'Todos los ítems hechos'
        : '';
  const title = task ? 'Editar Tarea' : 'Nueva Tarea';
  const dateText = draft.dueDate ? formatLongDate(draft.dueDate) : 'Sin Fecha';
  const body = `
    <div class="form-layout">
      <div class="form-main">
        <label class="field field-title">
          ${fieldLabel('edit', 'Título')}
          <input class="input" name="title" data-autofocus value="${escapeHtml(draft.title)}" maxlength="120" autocomplete="off" autocapitalize="sentences" enterkeyhint="next" placeholder="Comprar filtros">
        </label>
        <div class="field field-description">
          ${fieldLabel('align-left', 'Descripción', { optional: true })}
          <div class="description-editor" data-description-editor>
            <div class="input textarea description-view rich-text" data-description-view tabindex="0" role="textbox" aria-multiline="true" aria-label="Descripción">${descriptionViewHtml(draft.description)}</div>
            <textarea class="input textarea" name="description" maxlength="2000" rows="3" autocapitalize="sentences" placeholder="Un detalle que no querés olvidar" hidden>${escapeHtml(draft.description)}</textarea>
          </div>
        </div>
        <div class="field field-location" data-location-field>
          ${fieldLabel('map-pin', 'Ubicación', { optional: true })}
          <div class="input-with-icon">
            <span class="input-leading-icon" aria-hidden="true">${icon('map-pin')}</span>
            <input class="input has-leading-icon" name="location" data-location-input value="${escapeHtml(draft.location || '')}" maxlength="200" autocomplete="off" autocapitalize="sentences" placeholder="Casa, oficina, una dirección" aria-autocomplete="list">
          </div>
          <div class="location-suggestions" data-location-suggestions hidden></div>
          <div class="location-map" data-location-map></div>
        </div>
      </div>
      <div class="form-aside">
        <div class="field field-priority">
          ${fieldLabel('flag', 'Prioridad')}
          <div class="priority-segments" role="radiogroup" aria-label="Prioridad">${priorityOptions('set-task-priority', draft.priority)}</div>
        </div>
        <div class="field field-state">
          ${fieldLabel('status-active', 'Estado')}
          <div class="option-row state-options" role="radiogroup" aria-label="Estado de la tarea">${stateOptions('set-task-state', selectedState)}</div>
        </div>
        <div class="field field-date">
          ${fieldLabel('calendar', 'Fecha', { optional: true })}
          <div class="date-row">
            <span class="date-text ${draft.dueDate ? '' : 'muted'}">${icon('calendar', 'tiny')}${escapeHtml(dateText)}</span>
            <button type="button" class="icon-button small clear-date" data-action="clear-task-date" aria-label="Quitar Fecha" ${draft.dueDate ? '' : 'hidden'}>${icon('close', 'tiny')}</button>
            <input class="date-input" type="date" name="dueDate" value="${escapeHtml(draft.dueDate || '')}" aria-label="Elegir Fecha">
          </div>
        </div>
        <div class="field field-project">
          ${fieldLabel('layers', 'Proyecto')}
          <button type="button" class="selector-row" data-action="open-task-project">
            <span class="selector-icon">${icon('layers', 'small-icon')}</span>
            <span class="selector-main"><span class="selector-value">${escapeHtml(project ? project.title : 'Elegir Proyecto')}</span></span>
            ${icon('chevron-right', 'chevron muted')}
          </button>
          ${task ? '<p class="help">Podés moverla a otro proyecto sin recrearla.</p>' : ''}
        </div>
        <div class="field field-dependency">
          ${fieldLabel('lock', 'Depende De', { optional: true })}
          <button type="button" class="selector-row" data-action="open-task-dependency">
            <span class="selector-icon">${icon('lock', 'small-icon')}</span>
            <span class="selector-main"><span class="selector-value">${escapeHtml(dependencyLabel)}</span>${dependencySub ? `<span class="selector-sub">${escapeHtml(dependencySub)}</span>` : ''}</span>
            ${icon('chevron-right', 'chevron muted')}
          </button>
          <p class="help">La tarea queda bloqueada hasta completar otra tarea, un proyecto (Terminado) o una lista (todos sus ítems hechos).</p>
        </div>
      </div>
    </div>
    ${sheet.error ? `<p class="form-error" role="alert">${escapeHtml(sheet.error)}</p>` : ''}
  `;
  const footer = `<button type="submit" class="primary-button">Guardar</button>
    ${task ? `<button type="button" class="text-button danger" data-action="request-delete-task">Eliminar</button>` : ''}`;
  return sheetShell(index, {
    title,
    body,
    footer,
    form: 'task',
    className: 'is-form-sheet is-task-sheet',
  });
}

function renderProjectSheet(sheet, index) {
  const draft = sheet.draft;
  const project = sheet.projectId ? findProject(sheet.projectId) : null;
  const parent = draft.parentId ? findProject(draft.parentId) : null;
  const title = project ? 'Editar Proyecto' : draft.parentId ? 'Nuevo Subproyecto' : 'Nuevo Proyecto';
  const emojiValue = draft.icon && !ICON_KEYS.some((entry) => entry.key === draft.icon) ? draft.icon : '';
  const body = `
    <div class="form-layout">
      <div class="form-main">
        <label class="field field-title">
          ${fieldLabel('edit', 'Título')}
          <input class="input" name="title" data-autofocus value="${escapeHtml(draft.title)}" maxlength="120" autocomplete="off" autocapitalize="sentences" enterkeyhint="next" placeholder="Diseño Web">
        </label>
        <label class="field field-description">
          ${fieldLabel('target', 'Objetivo', { optional: true })}
          <textarea class="input textarea" name="description" maxlength="2000" rows="3" autocapitalize="sentences" placeholder="Para qué existe este proyecto">${escapeHtml(draft.description)}</textarea>
        </label>
        <div class="field field-cover">
          ${fieldLabel('image', 'Portada', { optional: true })}
          ${
            draft.cover
              ? `<img class="cover-preview" src="${escapeHtml(draft.cover)}" alt="Portada de ${escapeHtml(draft.title || 'el proyecto')}">`
              : `<div class="cover-preview is-empty">${icon('image', 'cover-placeholder-icon')}<span>Sin portada</span></div>`
          }
          <div class="cover-actions">
            <label class="text-button cover-pick">
              ${draft.cover ? 'Cambiar Imagen' : 'Elegir Imagen'}
              <input type="file" name="coverFile" accept="image/*" aria-label="Elegir portada">
            </label>
            ${draft.cover ? `<button type="button" class="text-button danger" data-action="remove-project-cover">Quitar Portada</button>` : ''}
          </div>
          <p class="help">Se achica sola para viajar en el respaldo.</p>
        </div>
        <div class="field field-icon">
          ${fieldLabel('star', 'Ícono')}
          <div class="icon-grid">
            <button type="button" class="icon-choice ${draft.icon ? '' : 'is-selected'}" data-action="pick-icon" data-icon="" aria-label="Predeterminado" aria-pressed="${draft.icon ? 'false' : 'true'}">${icon(draft.parentId ? 'layers' : 'folder')}</button>
            ${ICON_KEYS.map(
              (entry) => `<button type="button" class="icon-choice ${draft.icon === entry.key ? 'is-selected' : ''}" data-action="pick-icon" data-icon="${entry.key}" aria-label="${entry.label}" aria-pressed="${draft.icon === entry.key ? 'true' : 'false'}">${icon(entry.key)}</button>`,
            ).join('')}
          </div>
          <label class="emoji-field">
            <span>O usá un emoji</span>
            <input class="input emoji-input" name="iconEmoji" value="${escapeHtml(emojiValue)}" maxlength="16" autocomplete="off" placeholder="🚀" aria-label="Emoji del proyecto">
          </label>
        </div>
      </div>
      <div class="form-aside">
        <div class="field">
          ${fieldLabel('status-active', 'Estado')}
          <div class="option-row">${statusOptions('set-project-status-draft', draft.status)}</div>
        </div>
        <div class="field">
          ${fieldLabel('flag', 'Prioridad')}
          <div class="priority-segments">${priorityOptions('set-project-priority-draft', draft.priority)}</div>
        </div>
        <div class="field">
          ${fieldLabel('layers', 'Proyecto Padre')}
          <button type="button" class="selector-row" data-action="open-project-parent">
            <span class="selector-icon">${icon('layers', 'small-icon')}</span>
            <span class="selector-main"><span class="selector-value">${escapeHtml(parent ? parent.title : 'Sin Proyecto Padre')}</span></span>
            ${icon('chevron-right', 'chevron muted')}
          </button>
          <p class="help">Los subproyectos pueden anidarse hasta tres niveles.</p>
        </div>
      </div>
    </div>
    ${sheet.error ? `<p class="form-error" role="alert">${escapeHtml(sheet.error)}</p>` : ''}
  `;
  const footer = `<button type="submit" class="primary-button">Guardar</button>
    ${project ? `<button type="button" class="text-button danger" data-action="request-delete-project">Eliminar</button>` : ''}`;
  return sheetShell(index, {
    title,
    body,
    footer,
    form: 'project',
    className: 'is-form-sheet',
  });
}

function renderListSheet(sheet, index) {
  const draft = sheet.draft;
  const list = sheet.listId ? findList(sheet.listId) : null;
  const project = draft.projectId ? findProject(draft.projectId) : null;
  const parent = draft.parentId ? findList(draft.parentId) : null;
  const title = list ? 'Editar Lista' : draft.parentId ? 'Nueva Sublista' : 'Nueva Lista';
  const body = `
    <div class="form-layout">
      <div class="form-main">
        <label class="field field-title">
          ${fieldLabel('edit', 'Título')}
          <input class="input" name="title" data-autofocus value="${escapeHtml(draft.title)}" maxlength="120" autocomplete="off" autocapitalize="sentences" enterkeyhint="next" placeholder="Compras">
        </label>
      </div>
      <div class="form-aside">
        <div class="field">
          ${fieldLabel('folder', 'Proyecto Vinculado', { optional: true })}
          <button type="button" class="selector-row" data-action="open-list-project">
            <span class="selector-icon">${icon('folder', 'small-icon')}</span>
            <span class="selector-main"><span class="selector-value">${escapeHtml(project ? project.title : 'Sin Proyecto')}</span></span>
            ${icon('chevron-right', 'chevron muted')}
          </button>
        </div>
        <div class="field">
          ${fieldLabel('list', 'Lista Padre')}
          <button type="button" class="selector-row" data-action="open-list-parent">
            <span class="selector-icon">${icon('list', 'small-icon')}</span>
            <span class="selector-main"><span class="selector-value">${escapeHtml(parent ? parent.title : 'Lista Principal')}</span></span>
            ${icon('chevron-right', 'chevron muted')}
          </button>
          <p class="help">Las listas pueden anidarse hasta tres niveles.</p>
        </div>
      </div>
    </div>
    ${sheet.error ? `<p class="form-error" role="alert">${escapeHtml(sheet.error)}</p>` : ''}
  `;
  const footer = `<button type="submit" class="primary-button">Guardar</button>
    ${list ? `<button type="button" class="text-button danger" data-action="request-delete-list">Eliminar</button>` : ''}`;
  return sheetShell(index, {
    title,
    body,
    footer,
    form: 'list',
    className: 'is-form-sheet',
  });
}

function renderItemSheet(sheet, index) {
  const draft = sheet.draft;
  const body = `
    <div class="form-layout">
      <div class="form-main">
        <label class="field field-title">
          ${fieldLabel('list', 'Ítem')}
          <input class="input" name="title" data-autofocus value="${escapeHtml(draft.title)}" maxlength="200" autocomplete="off" autocapitalize="sentences" enterkeyhint="done">
        </label>
      </div>
      <div class="form-aside">
        <label class="toggle-row sheet-toggle">
          <span>Hecho</span>
          <input type="checkbox" class="switch" name="done" data-action="item-done-field" ${draft.done ? 'checked' : ''}>
        </label>
      </div>
    </div>
    ${sheet.error ? `<p class="form-error" role="alert">${escapeHtml(sheet.error)}</p>` : ''}
  `;
  const footer = `<button type="submit" class="primary-button">Guardar</button>
    <button type="button" class="text-button danger" data-action="request-delete-item">Eliminar</button>`;
  return sheetShell(index, {
    title: 'Editar Ítem',
    body,
    footer,
    form: 'item',
    className: 'is-form-sheet',
  });
}

function renderProjectMenu(sheet, index) {
  const project = findProject(sheet.projectId);
  if (!project) return '';
  const canAdd = canHaveSubproject(project.id, data.projects);
  const body = `<p class="menu-caption">${escapeHtml(project.title)}</p>
    <button type="button" class="menu-row" data-action="menu-edit-project" data-id="${escapeHtml(project.id)}">${icon('edit', 'menu-icon')}<span>Editar</span></button>
    <button type="button" class="menu-row" data-action="menu-status-project" data-id="${escapeHtml(project.id)}">${icon('status-active', 'menu-icon')}<span>Cambiar Estado</span></button>
    <button type="button" class="menu-row" data-action="menu-priority-project" data-id="${escapeHtml(project.id)}">${icon('flag', 'menu-icon')}<span>Cambiar Prioridad</span></button>
    ${canAdd ? `<button type="button" class="menu-row" data-action="menu-add-subproject" data-id="${escapeHtml(project.id)}">${icon('layers', 'menu-icon')}<span>Agregar Subproyecto</span></button>` : ''}
    <button type="button" class="menu-row" data-action="menu-add-task" data-id="${escapeHtml(project.id)}">${icon('plus', 'menu-icon')}<span>Agregar Tarea</span></button>
    <div class="menu-separator"></div>
    <button type="button" class="menu-row danger" data-action="menu-delete-project" data-id="${escapeHtml(project.id)}">${icon('trash', 'menu-icon')}<span>Eliminar</span></button>`;
  return sheetShell(index, { title: 'Opciones Del Proyecto', body });
}

function renderListMenu(sheet, index) {
  const list = findList(sheet.listId);
  if (!list) return '';
  const canAdd = canHaveSublist(list.id, data.lists);
  const body = `<p class="menu-caption">${escapeHtml(list.title)}</p>
    <button type="button" class="menu-row" data-action="menu-edit-list" data-id="${escapeHtml(list.id)}">${icon('edit', 'menu-icon')}<span>Editar</span></button>
    ${canAdd ? `<button type="button" class="menu-row" data-action="menu-add-sublist" data-id="${escapeHtml(list.id)}">${icon('list', 'menu-icon')}<span>Agregar Sublista</span></button>` : ''}
    <button type="button" class="menu-row" data-action="menu-add-item" data-id="${escapeHtml(list.id)}">${icon('plus', 'menu-icon')}<span>Agregar Ítem</span></button>
    <div class="menu-separator"></div>
    <button type="button" class="menu-row danger" data-action="menu-delete-list" data-id="${escapeHtml(list.id)}">${icon('trash', 'menu-icon')}<span>Eliminar</span></button>`;
  return sheetShell(index, { title: 'Opciones De La Lista', body });
}

function renderStatusPicker(sheet, index) {
  const project = findProject(sheet.projectId);
  const current = project ? project.status : 'Activo';
  const body = `${PROJECT_STATUSES.map(
    (status) => `<button type="button" class="picker-row" data-action="choose-status" data-value="${status.value}">
      <span class="picker-icon tone-${status.tone}">${icon(status.icon, 'small-icon')}</span>
      <span class="picker-title">${escapeHtml(status.label)}</span>
      ${current === status.value ? icon('check', 'picker-check') : ''}
    </button>`,
  ).join('')}`;
  return sheetShell(index, { title: 'Cambiar Estado', body });
}

function renderPriorityPicker(sheet, index) {
  const project = findProject(sheet.projectId);
  const current = project ? project.priority : null;
  const options = [{ value: '', label: 'Sin Prioridad', tone: 'neutral' }, ...PRIORITIES];
  const body = `${options.map(
    (option) => `<button type="button" class="picker-row" data-action="choose-priority" data-value="${option.value}">
      <span class="picker-icon tone-${option.tone}">${icon('flag', 'small-icon')}</span>
      <span class="picker-title">${escapeHtml(option.label)}</span>
      ${(current || '') === option.value ? icon('check', 'picker-check') : ''}
    </button>`,
  ).join('')}`;
  return sheetShell(index, { title: 'Cambiar Prioridad', body });
}

function renderProjectPicker(sheet, index) {
  const options = projectPickerOptions(sheet);
  const body = options.length
    ? options
        .map(
          (row) => `${row.divider ? '<div class="picker-divider" role="separator"></div>' : ''}
          <button type="button" class="picker-row" data-action="choose-project" data-id="${escapeHtml(row.project.id)}" style="--picker-indent:${row.depth * 16}px">
            <span class="picker-icon">${projectIconMarkup(row.project)}</span>
            <span class="picker-title">${escapeHtml(row.project.title)}</span>
            ${isClosed(row.project) ? `<span class="muted small">${escapeHtml(row.project.status)}</span>` : ''}
            ${sheet.currentId === row.project.id ? icon('check', 'picker-check') : ''}
          </button>`,
        )
        .join('')
    : `<p class="empty-inline">No hay proyectos disponibles.</p>`;
  return sheetShell(index, {
    title: sheet.title || 'Elegir Proyecto',
    body: `${sheet.allowNone ? `<button type="button" class="picker-row" data-action="choose-project" data-id=""><span class="picker-icon">${icon('folder', 'small-icon')}</span><span class="picker-title">${escapeHtml(sheet.noneLabel || 'Sin Proyecto')}</span>${sheet.currentId ? '' : icon('check', 'picker-check')}</button>` : ''}${body}${sheet.help ? `<p class="help">${escapeHtml(sheet.help)}</p>` : ''}`,
  });
}

function renderListPicker(sheet, index) {
  const options = listPickerOptions(sheet);
  const body = options.length
    ? options
        .map(
          (row) => `<button type="button" class="picker-row" data-action="choose-list" data-id="${escapeHtml(row.list.id)}" style="--picker-indent:${row.depth * 16}px">
            <span class="picker-icon">${icon('list', 'small-icon')}</span>
            <span class="picker-title">${escapeHtml(row.list.title)}</span>
            ${sheet.currentId === row.list.id ? icon('check', 'picker-check') : ''}
          </button>`,
        )
        .join('')
    : `<p class="empty-inline">No hay listas disponibles.</p>`;
  return sheetShell(index, {
    title: sheet.title || 'Elegir Lista',
    body: `${sheet.allowNone ? `<button type="button" class="picker-row" data-action="choose-list" data-id=""><span class="picker-icon">${icon('list', 'small-icon')}</span><span class="picker-title">${escapeHtml(sheet.noneLabel || 'Lista Principal')}</span>${sheet.currentId ? '' : icon('check', 'picker-check')}</button>` : ''}${body}${sheet.help ? `<p class="help">${escapeHtml(sheet.help)}</p>` : ''}`,
  });
}

function projectPathFor(projectId) {
  const index = new Map(data.projects.map((project) => [project.id, project]));
  const names = [];
  const visited = new Set();
  let current = index.get(projectId) || null;
  while (current && !visited.has(current.id)) {
    visited.add(current.id);
    names.unshift(current.title);
    current = current.parentId ? index.get(current.parentId) || null : null;
  }
  return names.join(' › ') || 'Proyecto';
}

function listPathFor(listId) {
  const index = new Map(data.lists.map((list) => [list.id, list]));
  const names = [];
  const visited = new Set();
  let current = index.get(listId) || null;
  while (current && !visited.has(current.id)) {
    visited.add(current.id);
    names.unshift(current.title);
    current = current.parentId ? index.get(current.parentId) || null : null;
  }
  return names.join(' › ') || 'Lista';
}

function dependencyResultsHtml(sheet) {
  // La dependencia es transversal: cualquier tarea, proyecto o lista puede
  // bloquear a una tarea, siempre que la tarea no se dependa de sí misma ni
  // se forme un ciclo entre tareas. El orden sigue el árbol de proyectos.
  const query = String(sheet.query || '').trim();
  const needle = foldText(query);
  const currentKind = sheet.currentKind || (sheet.currentId ? 'task' : null);
  const projectOrder = new Map(
    flattenProjects(data.projects).map((row, index) => [row.project.id, index]),
  );
  const matches = (...values) => !needle || values.some((value) => foldText(value).includes(needle));

  const taskOptions = data.tasks
    .filter((task) => task.id !== sheet.taskId)
    .filter((task) => !sheet.taskId || !wouldCreateTaskCycle(sheet.taskId, task.id, data.tasks))
    .map((task) => ({
      task,
      path: projectPathFor(task.projectId),
      order: projectOrder.get(task.projectId) ?? Number.MAX_SAFE_INTEGER,
    }))
    .filter(({ task, path }) => matches(task.title, path))
    .sort((a, b) => {
      if (a.order !== b.order) return a.order - b.order;
      return a.task.title.localeCompare(b.task.title, 'es');
    });
  let lastProjectId = null;
  const taskRows = taskOptions
    .map(({ task, path }) => {
      const divider =
        lastProjectId !== null && lastProjectId !== task.projectId
          ? '<div class="picker-divider" role="separator"></div>'
          : '';
      lastProjectId = task.projectId;
      return `${divider}<button type="button" class="picker-row" data-action="choose-task-dependency" data-id="${escapeHtml(task.id)}">
        <span class="picker-icon">${task.done ? icon('status-done', 'small-icon') : icon('check-list', 'small-icon')}</span>
        <span class="picker-main"><span class="picker-title">${highlightHtml(task.title, query)}</span><small>${highlightHtml(path, query)}</small></span>
        ${currentKind === 'task' && sheet.currentId === task.id ? icon('check', 'picker-check') : ''}
      </button>`;
    })
    .join('');

  const projectRows = flattenProjects(data.projects)
    .filter(({ project }) => matches(project.title, projectPathFor(project.id)))
    .map(
      ({ project }) => `<button type="button" class="picker-row" data-action="choose-project-dependency" data-id="${escapeHtml(project.id)}">
        <span class="picker-icon">${projectIconMarkup(project)}</span>
        <span class="picker-main"><span class="picker-title">${highlightHtml(project.title, query)}</span><small>${escapeHtml(projectPathFor(project.id))} · ${project.status === 'Terminado' ? 'Terminado (ya no bloquea)' : `Estado: ${escapeHtml(project.status)}`}</small></span>
        ${currentKind === 'project' && sheet.currentId === project.id ? icon('check', 'picker-check') : ''}
      </button>`,
    )
    .join('');

  const listRows = flattenLists(data.lists)
    .filter(({ list }) => matches(list.title, listPathFor(list.id)))
    .map(({ list }) => {
      const progress = listProgress(list, data.lists);
      return `<button type="button" class="picker-row" data-action="choose-list-dependency" data-id="${escapeHtml(list.id)}">
        <span class="picker-icon">${icon('list', 'small-icon')}</span>
        <span class="picker-main"><span class="picker-title">${highlightHtml(list.title, query)}</span><small>${escapeHtml(listPathFor(list.id))} · ${progress.total ? `${progress.done} de ${progress.total} hechos` : 'Sin ítems'}</small></span>
        ${currentKind === 'list' && sheet.currentId === list.id ? icon('check', 'picker-check') : ''}
      </button>`;
    })
    .join('');

  const sections = [
    projectRows ? `<p class="dependency-section-title">Proyectos</p>${projectRows}` : '',
    listRows ? `<p class="dependency-section-title">Listas</p>${listRows}` : '',
    taskRows ? `<p class="dependency-section-title">Tareas</p>${taskRows}` : '',
  ]
    .filter(Boolean)
    .join('');
  if (sections) return sections;
  return `<p class="empty-inline">${
    query ? 'No hay tareas, proyectos ni listas que coincidan con la búsqueda.' : 'No hay otras dependencias disponibles.'
  }</p>`;
}

function renderTaskDependencyPicker(sheet, index) {
  const body = `<label class="field picker-search-field">
      ${fieldLabel('search', 'Buscar')}
      <input class="input picker-search" type="search" name="dependencyQuery" data-dependency-search data-autofocus value="${escapeHtml(sheet.query || '')}" placeholder="Tarea, proyecto o lista" autocomplete="off" spellcheck="false">
    </label>
    <button type="button" class="picker-row" data-action="choose-task-dependency" data-id="">
      <span class="picker-icon">${icon('lock', 'small-icon')}</span>
      <span class="picker-title">Sin Dependencia</span>
      ${sheet.currentId ? '' : icon('check', 'picker-check')}
    </button>
    <p class="help">Puede ser otra tarea, un proyecto (Terminado) o una lista (todos sus ítems hechos). No se permiten ciclos entre tareas.</p>
    <div class="dependency-results" data-dependency-results>${dependencyResultsHtml(sheet)}</div>`;
  return sheetShell(index, { title: sheet.title || 'Depende De', body });
}

function renderIconPicker(sheet, index) {
  const body = `<div class="icon-grid large">
    ${ICON_KEYS.map(
      (entry) => `<button type="button" class="icon-choice ${sheet.current === entry.key ? 'is-selected' : ''}" data-action="choose-icon" data-icon="${entry.key}">${icon(entry.key)}<span>${entry.label}</span></button>`,
    ).join('')}
  </div>
  <button type="button" class="text-button" data-action="choose-icon" data-icon="">Usar Predeterminado</button>`;
  return sheetShell(index, { title: 'Ícono Del Proyecto', body });
}

function renderFilters(sheet, index) {
  const body = `<div class="field">
      ${fieldLabel('status-active', 'Estados')}
      <div class="option-row">${PROJECT_STATUSES.map(
        (status) => `<button type="button" class="option-chip tone-${status.tone} ${settings.filter.statuses.includes(status.value) ? 'is-selected' : ''}" data-action="toggle-filter-status" data-value="${status.value}" aria-pressed="${settings.filter.statuses.includes(status.value)}">${icon(status.icon, 'tiny')}${escapeHtml(status.label)}</button>`,
      ).join('')}</div>
    </div>
    <div class="field">
      ${fieldLabel('flag', 'Prioridades')}
      <div class="option-row">
        <button type="button" class="option-chip tone-neutral ${settings.filter.priorities.includes(null) ? 'is-selected' : ''}" data-action="toggle-filter-priority" data-value="" aria-pressed="${settings.filter.priorities.includes(null)}">${icon('flag', 'tiny')}Sin Prioridad</button>
        ${PRIORITIES.map(
          (priority) => `<button type="button" class="option-chip tone-${priority.tone} ${settings.filter.priorities.includes(priority.value) ? 'is-selected' : ''}" data-action="toggle-filter-priority" data-value="${priority.value}" aria-pressed="${settings.filter.priorities.includes(priority.value)}">${icon('flag', 'tiny')}${escapeHtml(priority.label)}</button>`,
        ).join('')}
      </div>
    </div>
    <button type="button" class="text-button" data-action="reset-filters">Quitar Filtros</button>`;
  return sheetShell(index, {
    title: 'Filtros',
    body,
    footer: '<button type="button" class="primary-button" data-action="close-sheet">Listo</button>',
  });
}

function renderConfirm(sheet, index) {
  const body = `<p class="confirm-message">${escapeHtml(sheet.message)}</p>`;
  const footer = `<button type="button" class="primary-button ${sheet.tone === 'danger' ? 'danger' : ''}" data-action="confirm-yes">${escapeHtml(sheet.confirmLabel || 'Aceptar')}</button>
    ${sheet.secondaryLabel ? `<button type="button" class="secondary-button" data-action="confirm-secondary">${escapeHtml(sheet.secondaryLabel)}</button>` : ''}
    <button type="button" class="text-button" data-action="confirm-no">Cancelar</button>`;
  return sheetShell(index, { title: sheet.title || 'Confirmar', body, footer });
}

function statusOptions(action, current) {
  return PROJECT_STATUSES.map(
    (status) => `<button type="button" class="option-chip tone-${status.tone} ${current === status.value ? 'is-selected' : ''}" data-action="${action}" data-value="${status.value}" aria-pressed="${current === status.value}">${icon(status.icon, 'tiny')}${escapeHtml(status.label)}</button>`,
  ).join('');
}

function priorityOptions(action, current) {
  const options = [{ value: '', label: 'Sin Prioridad', tone: 'neutral' }, ...PRIORITIES];
  return options
    .map((option) => {
      const selected = (current || '') === option.value;
      return `<button type="button" class="option-chip priority-option tone-${option.tone} ${selected ? 'is-selected' : ''}" data-action="${action}" data-value="${option.value}" aria-pressed="${selected}">
        <span class="priority-option-flag">${icon('flag', 'tiny')}</span>
        <span class="priority-option-label">${escapeHtml(option.label)}</span>
        ${selected ? icon('check', 'priority-option-check') : ''}
      </button>`;
    })
    .join('');
}

function stateOptions(action, current) {
  const selectedValue = normalizeTaskState(current);
  return TASK_STATES.map((state) => {
    const selected = selectedValue === state.value;
    const mark =
      state.value === 'en_curso'
        ? '<span class="state-option-mark state-option-progress" aria-hidden="true"></span>'
        : state.value === 'en_pausa'
          ? '<span class="state-option-mark state-option-pause" aria-hidden="true"><i></i><i></i></span>'
          : '<span class="state-option-mark state-option-pending" aria-hidden="true"></span>';
    return `<button type="button" class="option-chip state-option tone-${state.tone} ${selected ? 'is-selected' : ''}" data-action="${action}" data-value="${state.value}" aria-pressed="${selected}">${mark}${escapeHtml(state.label)}</button>`;
  }).join('');
}

/** Rótulo de campo con el mismo ícono de línea en toda la app. */
function fieldLabel(iconName, text, { optional = false } = {}) {
  return `<span class="field-label"><span class="field-label-text">${icon(iconName, 'label-icon')}${escapeHtml(text)}</span>${optional ? '<span class="optional">Opcional</span>' : ''}</span>`;
}


// Opciones de pickers

function projectPickerOptions(sheet) {
  if (sheet.excludeId) {
    return withPickerDividers(
      validProjectParents(sheet.excludeId, data.projects).map((project) => ({
        project,
        depth: projectDepth(project.id, data.projects),
      })),
    );
  }
  const rows = flattenProjects(data.projects).filter(
    (row) => !sheet.onlyParents || canHaveSubproject(row.project.id, data.projects),
  );
  // Al agregar o mover una tarea lo más probable es elegir otro proyecto de la
  // misma rama, así que el proyecto actual y sus subproyectos van primero.
  return withPickerDividers(branchFirstRows(rows, sheet.currentId));
}

/**
 * Reordena las filas del árbol para que la rama del proyecto actual quede
 * arriba en cada nivel: el proyecto actual, sus subproyectos y después el resto.
 * No toca el orden de prioridad dentro de cada grupo.
 */
function branchFirstRows(rows, currentId) {
  if (!currentId) return rows;
  const byId = new Map(rows.map((row) => [row.project.id, row]));
  if (!byId.has(currentId)) return rows;

  const branch = new Set();
  let node = byId.get(currentId);
  while (node) {
    branch.add(node.project.id);
    node = node.project.parentId ? byId.get(node.project.parentId) : null;
  }

  const byParent = new Map();
  for (const row of rows) {
    const key = row.project.parentId ?? null;
    if (!byParent.has(key)) byParent.set(key, []);
    byParent.get(key).push(row);
  }
  const branchFirst = (list) =>
    list
      .slice()
      .sort(
        (a, b) =>
          Number(branch.has(b.project.id)) - Number(branch.has(a.project.id)),
      );

  const result = [];
  const emit = (row) => {
    result.push(row);
    branchFirst(byParent.get(row.project.id) || []).forEach(emit);
  };
  branchFirst(byParent.get(null) || []).forEach(emit);

  const emitted = new Set(result.map((row) => row.project.id));
  rows.forEach((row) => {
    if (!emitted.has(row.project.id)) result.push(row);
  });
  return result;
}

/** Marca qué filas arrancan un proyecto principal, para separarlas visualmente. */
function withPickerDividers(rows) {
  let previousRoot = null;
  return rows.map((row) => {
    const root = rootProjectId(row.project.id);
    const divider = row.depth === 0 && previousRoot !== null && root !== previousRoot;
    previousRoot = root;
    return { ...row, divider };
  });
}

function rootProjectId(projectId) {
  const byId = new Map(data.projects.map((project) => [project.id, project]));
  let current = byId.get(projectId) || null;
  const seen = new Set();
  while (current && current.parentId && !seen.has(current.id)) {
    seen.add(current.id);
    current = byId.get(current.parentId) || null;
  }
  return current ? current.id : null;
}

function listPickerOptions(sheet) {
  if (sheet.excludeId) {
    return validListParents(sheet.excludeId, data.lists).map((list) => ({
      list,
      depth: listDepth(list.id, data.lists),
    }));
  }
  const rows = flattenLists(data.lists);
  return sheet.onlyParents
    ? rows.filter((row) => canHaveSublist(row.list.id, data.lists))
    : rows;
}

// Eventos

function bindEvents() {
  document.addEventListener('click', onClick);
  document.addEventListener('click', onDocumentClick);
  document.addEventListener('submit', onSubmit);
  document.addEventListener('change', onChange);
  document.addEventListener('input', onInput);
  document.addEventListener('keydown', onKeyDown);
  document.addEventListener('focusin', onFocusIn);
  document.addEventListener('focusout', onFocusOut);
  window.addEventListener('resize', () => {
    positionSearchPanel();
    positionEmojiPopup();
    if (
      searchState.mobileOpen &&
      window.matchMedia('(min-width: 900px) and (min-height: 520px)').matches
    ) {
      closeMobileSearch();
    }
  });
  window.addEventListener('scroll', positionEmojiPopup, true);
  window.addEventListener('hashchange', handleHashChange);
  window.addEventListener('pagehide', () => persist({ immediate: true }));
  document.addEventListener('pointerdown', onDragStart);
  document.addEventListener('pointermove', onDragMove, { passive: false });
  document.addEventListener('pointerup', onDragEnd);
  document.addEventListener('pointercancel', onDragCancel);
  document.addEventListener('pointerdown', onLongPressStart);
  document.addEventListener('pointermove', onLongPressMove, { passive: true });
  document.addEventListener('pointerup', onLongPressEnd);
  document.addEventListener('pointercancel', onLongPressEnd);

  const media = window.matchMedia('(prefers-color-scheme: dark)');
  if (media.addEventListener) {
    media.addEventListener('change', () => {
      if (settings.theme === 'system') applyTheme();
    });
  }

  importInput.addEventListener('change', onImportFile);
}

function onClick(event) {
  if (suppressClick) {
    event.preventDefault();
    event.stopPropagation();
    suppressClick = false;
    return;
  }
  const origin = event.target instanceof Element ? event.target : null;
  if (origin) {
    if (origin.matches('input[type="date"]')) openNativeDatePicker(origin);
    const descriptionView = origin.closest('[data-description-view]');
    if (descriptionView && !origin.closest('a')) {
      activateDescriptionEditor(descriptionView.closest('[data-description-editor]'));
      return;
    }
  }
  const target = event.target.closest('[data-action]');
  if (!target) return;
  if (target.matches('input, select, textarea')) return;
  const action = target.dataset.action;
  handleAction(action, target, event);
}

// En escritorio el selector nativo de fecha solo se abre al tocar el ícono
// interno (acá invisible). Pedirlo desde el click abre el calendario en todo
// el campo.
function openNativeDatePicker(input) {
  if (typeof input.showPicker !== 'function') return;
  try {
    input.showPicker();
  } catch {
    // Ya estaba abierto o el navegador pidió un gesto puntual.
  }
}

function onDocumentClick(event) {
  const target = event.target;
  if (
    ui.inlineMenu &&
    !(target instanceof Element && target.closest('.properties'))
  ) {
    ui.inlineMenu = null;
    render({ preserveScroll: true });
  }
  if (emojiPopup) {
    const insidePopup = target instanceof Element && target.closest('.emoji-popup');
    const onActiveInput = target === emojiState.input;
    if (!insidePopup && !onActiveInput) hideEmojiSuggestions();
  }
  if (!searchState.open) return;
  if (target instanceof Element && target.closest('.nav-search')) return;
  searchState.open = false;
  updateSearchUi();
}

function onFocusIn(event) {
  const target = event.target;
  if (!(target instanceof HTMLElement)) return;
  if (target.id === 'mobile-search-input') {
    mobileSearchActive = true;
    updateMobileSearchUi();
    return;
  }
  if (target.id !== 'global-search') return;
  searchState.open = true;
  updateSearchUi();
}

function onSubmit(event) {
  const form = event.target;
  if (!(form instanceof HTMLFormElement)) return;

  if (form.matches('[data-sheet-form]')) {
    event.preventDefault();
    saveSheetForm(form.dataset.sheetForm);
    return;
  }
  if (form.matches('[data-objective-form]')) {
    event.preventDefault();
    saveObjectiveForm(form);
    return;
  }
  if (form.matches('[data-add-task]')) {
    event.preventDefault();
    const input = form.querySelector('input[name="title"]');
    const projectId = form.dataset.project;
    try {
      const title = normalizeTitle(input.value);
      data.tasks.push({
        id: newId(),
        title,
        done: false,
        projectId,
        dueDate: null,
        description: '',
        location: '',
        priority: null,
        state: 'pendiente',
        dependsOn: null,
        dependsOnProject: null,
        dependsOnList: null,
        createdAt: nowIso(),
        updatedAt: nowIso(),
      });
      persist();
      input.value = '';
      // Se cierra el campo: para otra tarea hay que tocar "+" de nuevo.
      ui.addingProjectId = null;
      render({ preserveScroll: true });
    } catch (error) {
      showToast(error.message || 'No pudimos agregar la tarea.');
    }
    return;
  }
  if (form.matches('[data-add-item]')) {
    event.preventDefault();
    const input = form.querySelector('input[name="title"]');
    const list = findList(form.dataset.list);
    if (!list) return;
    try {
      const title = normalizeTitle(input.value, MAX_ITEM_TITLE_LENGTH);
      const items = list.items || (list.items = []);
      const position = items.reduce((max, item) => Math.max(max, item.position ?? -1), -1) + 1;
      items.push({ id: newId(), title, done: false, position });
      list.updatedAt = nowIso();
      persist();
      input.value = '';
      render({ preserveScroll: true });
      focusInline('item', list.id);
    } catch (error) {
      showToast(error.message || 'No pudimos agregar el ítem.');
    }
  }
}

function onChange(event) {
  const target = event.target;
  if (!(target instanceof HTMLElement)) return;
  if (target.matches('[data-action="toggle-show-done"]')) {
    settings.showDoneTasks = target.checked;
    saveSettings(settings);
    render({ preserveScroll: true });
    return;
  }
  if (target.matches('[data-action="toggle-show-done-items"]')) {
    settings.showDoneListItems = target.checked;
    saveSettings(settings);
    render({ preserveScroll: true });
    return;
  }
  if (target.matches('[data-action="toggle-show-project-cover"]')) {
    settings.showProjectCover = target.checked;
    saveSettings(settings);
    render({ preserveScroll: true });
    if (sheets.length) renderOverlay();
    return;
  }
  if (target.matches('input[name="coverFile"]')) {
    const sheet = sheets[sheets.length - 1];
    const file = target.files && target.files[0];
    target.value = '';
    if (!sheet || sheet.type !== 'project' || !file) return;
    projectCoverFromFile(file)
      .then((cover) => {
        sheet.draft.cover = cover;
        sheet.error = null;
        renderOverlay();
      })
      .catch((error) => {
        sheet.error = error.message || 'No pudimos cargar esa imagen.';
        renderOverlay();
      });
    return;
  }
  if (target.matches('input[name="dueDate"]')) {
    const sheet = sheets[sheets.length - 1];
    if (sheet && sheet.type === 'task') {
      sheet.draft.dueDate = target.value || '';
      updateTaskDateUi(sheet);
    }
    return;
  }
  if (target.matches('[data-action="item-done-field"]')) {
    const sheet = sheets[sheets.length - 1];
    if (sheet && sheet.type === 'item') sheet.draft.done = target.checked;
  }
}

function readFileAsDataUrl(file) {
  return new Promise((resolve, reject) => {
    const reader = new FileReader();
    reader.onload = () => resolve(String(reader.result || ''));
    reader.onerror = () => reject(new DomainError('No pudimos leer esa imagen.'));
    reader.readAsDataURL(file);
  });
}

function loadImageElement(src) {
  return new Promise((resolve, reject) => {
    const image = new Image();
    image.onload = () => resolve(image);
    image.onerror = () => reject(new DomainError('No pudimos leer esa imagen.'));
    image.src = src;
  });
}

/** Achica la foto en el propio navegador y la deja como data URI JPEG. */
async function projectCoverFromFile(file) {
  if (!file.type || !file.type.startsWith('image/')) {
    throw new DomainError('Elegí un archivo de imagen.');
  }
  const source = await readFileAsDataUrl(file);
  const image = await loadImageElement(source);
  let scale = Math.min(
    1,
    MAX_COVER_DIMENSION / Math.max(image.width || 1, image.height || 1),
  );
  for (let attempt = 0; attempt < 3; attempt += 1) {
    const canvas = document.createElement('canvas');
    canvas.width = Math.max(1, Math.round((image.width || 1) * scale));
    canvas.height = Math.max(1, Math.round((image.height || 1) * scale));
    const context = canvas.getContext('2d');
    if (!context) throw new DomainError('No pudimos preparar esa imagen.');
    context.fillStyle = '#ffffff';
    context.fillRect(0, 0, canvas.width, canvas.height);
    context.drawImage(image, 0, 0, canvas.width, canvas.height);
    const cover = canvas.toDataURL('image/jpeg', 0.78 - attempt * 0.12);
    if (cover.length <= MAX_COVER_LENGTH) return cover;
    scale *= 0.75;
  }
  throw new DomainError('La imagen es demasiado grande. Probá con una más chica.');
}

function onInput(event) {
  const target = event.target;
  if (!(target instanceof HTMLInputElement) && !(target instanceof HTMLTextAreaElement)) return;
  if (target.id === 'global-search') {
    searchState.query = target.value;
    searchState.open = true;
    searchState.activeIndex = 0;
    updateSearchUi();
    return;
  }
  if (target.id === 'mobile-search-input') {
    searchState.query = target.value;
    searchState.open = true;
    searchState.activeIndex = 0;
    searchState.results = currentSearchIndex().search(searchState.query);
    updateMobileSearchUi();
    return;
  }
  if (target.matches('[data-dependency-search]')) {
    const sheet = sheets[sheets.length - 1];
    if (sheet && sheet.type === 'task-picker') {
      sheet.query = target.value;
      const results = document.querySelector('[data-dependency-results]');
      if (results) results.innerHTML = dependencyResultsHtml(sheet);
    }
    return;
  }
  if (!target.name) return;
  if (target.name === 'iconEmoji') {
    const sheet = sheets[sheets.length - 1];
    if (sheet && sheet.type === 'project') {
      sheet.draft.icon = target.value.trim() || null;
      updateIconSelection();
    }
    return;
  }
  const sheet = sheets[sheets.length - 1];
  if (!sheet || !sheet.draft) {
    hideEmojiSuggestions();
    return;
  }
  if (!(target.name in sheet.draft)) {
    hideEmojiSuggestions();
    return;
  }
  sheet.draft[target.name] = target.value;
  if (target.name === 'dueDate') {
    updateTaskDateUi(sheet);
    return;
  }
  if (['title', 'description'].includes(target.name)) updateEmojiSuggestions(target);
}

function descriptionViewHtml(value) {
  const text = String(value ?? '');
  if (!text.trim()) {
    return '<span class="description-placeholder">Un detalle que no querés olvidar</span>';
  }
  return richTextHtml(text);
}

/** La descripción se ve como texto con enlaces; recién al editarla muestra la sintaxis. */
function activateDescriptionEditor(editor) {
  if (!editor || editor.classList.contains('is-editing')) return;
  const input = editor.querySelector('textarea[name="description"]');
  const view = editor.querySelector('[data-description-view]');
  if (!input || !view) return;
  editor.classList.add('is-editing');
  view.hidden = true;
  input.hidden = false;
  input.focus();
  input.setSelectionRange(input.value.length, input.value.length);
}

function deactivateDescriptionEditor(editor) {
  if (!editor) return;
  const input = editor.querySelector('textarea[name="description"]');
  const view = editor.querySelector('[data-description-view]');
  if (!input || !view) return;
  editor.classList.remove('is-editing');
  view.innerHTML = descriptionViewHtml(input.value);
  input.hidden = true;
  view.hidden = false;
}

function onFocusOut(event) {
  const target = event.target;
  if (!(target instanceof HTMLTextAreaElement) || target.name !== 'description') return;
  deactivateDescriptionEditor(target.closest('[data-description-editor]'));
}

function isEditableTarget(target) {
  return (
    target instanceof HTMLElement &&
    (target.matches('input, textarea, select') || target.isContentEditable)
  );
}

function onKeyDown(event) {
  if (
    event.target instanceof Element &&
    event.target.matches('[data-description-view]') &&
    (event.key === 'Enter' || event.key === ' ')
  ) {
    event.preventDefault();
    activateDescriptionEditor(event.target.closest('[data-description-editor]'));
    return;
  }
  if (ui.captureShortcut) {
    if (event.key === 'Escape') {
      event.preventDefault();
      ui.captureShortcut = null;
      render({ preserveScroll: true });
      return;
    }
    const combo = comboFromEvent(event);
    if (!combo || !comboIsValid(combo)) {
      event.preventDefault();
      return;
    }
    event.preventDefault();
    const actionId = ui.captureShortcut;
    settings.shortcuts = assignShortcut(settings.shortcuts, actionId, combo);
    saveSettings(settings);
    ui.captureShortcut = null;
    render({ preserveScroll: true });
    showToast(`Atajo guardado: ${formatCombo(combo, isMacPlatform() ? 'mac' : 'other')}.`);
    return;
  }

  if (emojiPopup) {
    if (event.key === 'ArrowDown' || event.key === 'ArrowUp') {
      event.preventDefault();
      moveEmojiSelection(event.key === 'ArrowDown' ? 1 : -1);
      return;
    }
    if (event.key === 'Enter' || event.key === 'Tab') {
      event.preventDefault();
      applyEmojiSuggestion();
      return;
    }
    if (event.key === 'Escape') {
      event.preventDefault();
      hideEmojiSuggestions();
      return;
    }
  }

  const target = event.target;
  if (target instanceof HTMLElement && target.id === 'mobile-search-input') {
    if (event.key === 'ArrowDown' || event.key === 'ArrowUp') {
      event.preventDefault();
      const count = searchState.results.length;
      if (!count) return;
      const step = event.key === 'ArrowDown' ? 1 : -1;
      const next =
        searchState.activeIndex < 0
          ? 0
          : (searchState.activeIndex + step + count) % count;
      searchState.activeIndex = next;
      updateMobileSearchUi();
      const active = mobileSearchRoot.querySelector('.search-result.is-active');
      if (active) active.scrollIntoView({ block: 'nearest' });
      return;
    }
    if (event.key === 'Enter') {
      event.preventDefault();
      const result =
        searchState.results[searchState.activeIndex] || searchState.results[0];
      const element = result
        ? mobileSearchRoot.querySelector(
            `[data-action="search-open"][data-kind="${result.kind}"][data-id="${cssEscape(result.id)}"]`,
          )
        : null;
      if (element) {
        openSearchResult(element);
      } else {
        target.blur();
      }
      return;
    }
    if (event.key === 'Escape') {
      event.preventDefault();
      closeMobileSearch();
      return;
    }
  }
  if (target instanceof HTMLElement && target.id === 'global-search') {
    if (event.key === 'ArrowDown' || event.key === 'ArrowUp') {
      event.preventDefault();
      const count = searchState.results.length;
      if (!count) return;
      const step = event.key === 'ArrowDown' ? 1 : -1;
      const next =
        searchState.activeIndex < 0
          ? 0
          : (searchState.activeIndex + step + count) % count;
      searchState.activeIndex = next;
      updateSearchUi();
      const active = navRoot.querySelector('.search-result.is-active');
      if (active) active.scrollIntoView({ block: 'nearest' });
      return;
    }
    if (event.key === 'Enter') {
      event.preventDefault();
      const result =
        searchState.results[searchState.activeIndex] || searchState.results[0];
      if (!result) return;
      const element = navRoot.querySelector(
        `[data-action="search-open"][data-kind="${result.kind}"][data-id="${cssEscape(result.id)}"]`,
      );
      if (element) openSearchResult(element);
      return;
    }
    if (event.key === 'Escape') {
      event.preventDefault();
      searchState.open = false;
      updateSearchUi();
      target.blur();
      return;
    }
  }

  if (event.key === 'Escape') {
    if (searchState.mobileOpen) {
      event.preventDefault();
      closeMobileSearch();
      return;
    }
    if (searchState.open) {
      event.preventDefault();
      searchState.open = false;
      updateSearchUi();
      const input = navRoot.querySelector('#global-search');
      if (input && document.activeElement === input) input.blur();
      return;
    }
    if (sheets.length) {
      event.preventDefault();
      popSheet();
      return;
    }
    if (ui.objectiveEditing) {
      event.preventDefault();
      ui.objectiveEditing = null;
      render({ preserveScroll: true });
      return;
    }
    if (ui.inlineMenu) {
      event.preventDefault();
      ui.inlineMenu = null;
      render({ preserveScroll: true });
      return;
    }
    if (ui.selectedTasks.size) {
      event.preventDefault();
      ui.selectedTasks.clear();
      render({ preserveScroll: true });
      return;
    }
    return;
  }

  if (event.repeat) return;
  const action = findShortcutAction(settings.shortcuts, event);
  // Guardar funciona incluso con el foco dentro de un campo de la hoja o del
  // objetivo del proyecto.
  if (action === 'save.task') {
    if (sheets.length) {
      const sheet = sheets[sheets.length - 1];
      if (['task', 'project', 'item'].includes(sheet.type)) {
        event.preventDefault();
        saveSheetForm(sheet.type);
      }
      return;
    }
    if (ui.objectiveEditing) {
      const form = document.querySelector('[data-objective-form]');
      if (form) {
        event.preventDefault();
        form.requestSubmit();
      }
      return;
    }
  }
  // Con una hoja abierta manda Escape; el resto de atajos espera a cerrarla.
  if (sheets.length) return;
  if (isEditableTarget(target)) return;
  if (!action) return;
  event.preventDefault();
  runShortcut(action);
}

function runShortcut(action) {
  switch (action) {
    case 'search':
      focusSearch();
      return;
    case 'nav.pending':
    case 'nav.projects':
    case 'nav.lists':
    case 'nav.settings':
      navigate(action.slice('nav.'.length));
      return;
    case 'back':
      goBack();
      return;
    case 'new.project':
      openProjectSheet(null, null);
      return;
    case 'new.subproject':
      openProjectSheet(null, route.name === 'project' ? route.id : null);
      return;
    case 'new.task':
      openNewTask(route.name === 'project' ? route.id : null);
      return;
    case 'save.task':
      if (sheets.length) saveSheetForm(sheets[sheets.length - 1].type);
      return;
    case 'edit':
      editCurrent();
      return;
    case 'new.list':
      openListSheet(null, null);
      return;
    case 'new.sublist':
      openListSheet(null, route.name === 'list' ? route.id : null);
      return;
    case 'expand.all':
      if (route.name === 'lists' || route.name === 'list') {
        data.lists
          .filter((list) => !list.parentId)
          .forEach((list) => ui.expandedLists.add(list.id));
      } else {
        data.projects
          .filter((project) => !project.parentId)
          .forEach((project) => ui.expandedProjects.add(project.id));
      }
      render({ preserveScroll: true });
      return;
    case 'collapse.all':
      if (route.name === 'lists' || route.name === 'list') ui.expandedLists.clear();
      else ui.expandedProjects.clear();
      render({ preserveScroll: true });
      return;
    case 'select.copy':
      copySelectedTasks('copy');
      return;
    case 'select.cut':
      copySelectedTasks('cut');
      return;
    case 'select.paste':
      pasteTasks();
      return;
    default:
      return;
  }
}

// Acciones

function editCurrent() {
  const selected = data.tasks.filter((task) => ui.selectedTasks.has(task.id));
  if (selected.length > 1) {
    showToast('Elegí una sola tarea para editarla.');
    return;
  }
  if (selected.length === 1) {
    ui.selectedTasks.clear();
    render({ preserveScroll: true });
    openTaskSheet(selected[0].id);
    return;
  }
  if (route.name === 'project' && findProject(route.id)) {
    openProjectSheet(route.id, null);
    return;
  }
  if (route.name === 'list' && findList(route.id)) {
    openListSheet(route.id, null);
    return;
  }
  showToast(
    route.name === 'pending'
      ? 'Elegí una tarea para editarla.'
      : 'No hay nada para editar acá.',
  );
}

function handleAction(action, element, event) {
  const id = element.dataset.id || null;
  switch (action) {
    case 'tab':
      if (element.dataset.tab === 'search') {
        openMobileSearch();
        return;
      }
      navigate(element.dataset.tab);
      return;
    case 'close-mobile-search':
      closeMobileSearch();
      return;
    case 'clear-mobile-search': {
      searchState.query = '';
      searchState.results = [];
      searchState.activeIndex = 0;
      updateMobileSearchUi();
      const input = mobileSearchRoot.querySelector('#mobile-search-input');
      if (input) input.focus();
      return;
    }
    case 'back':
      goBack();
      return;
    case 'close-sheet':
      popSheet();
      return;
    case 'new-task':
      openNewTask(null);
      return;
    case 'start-add-task':
      ui.addingProjectId = element.dataset.project;
      render({ preserveScroll: true });
      focusInline('task', element.dataset.project);
      return;
    case 'add-task-here':
      openNewTask(element.dataset.project);
      return;
    case 'search-open':
      openSearchResult(element);
      return;
    case 'open-project':
      navigate('project', id);
      return;
    case 'open-list':
      navigate('list', id);
      return;
    case 'toggle-expand-project':
      toggleSet(ui.expandedProjects, id);
      ui.inlineMenu = null;
      render({ preserveScroll: true });
      return;
    case 'collapse-project':
      ui.expandedProjects.delete(id);
      ui.inlineMenu = null;
      render({ preserveScroll: true });
      return;
    case 'expand-all-projects':
      data.projects
        .filter((project) => !project.parentId)
        .forEach((project) => ui.expandedProjects.add(project.id));
      ui.inlineMenu = null;
      render({ preserveScroll: true });
      return;
    case 'collapse-all-projects':
      ui.expandedProjects.clear();
      ui.inlineMenu = null;
      render({ preserveScroll: true });
      return;
    case 'toggle-expand-list':
      toggleSet(ui.expandedLists, id);
      render({ preserveScroll: true });
      return;
    case 'collapse-list':
      ui.expandedLists.delete(id);
      render({ preserveScroll: true });
      return;
    case 'expand-all-lists':
      data.lists
        .filter((list) => !list.parentId)
        .forEach((list) => ui.expandedLists.add(list.id));
      render({ preserveScroll: true });
      return;
    case 'collapse-all-lists':
      ui.expandedLists.clear();
      render({ preserveScroll: true });
      return;
    case 'toggle-collapse-list':
      toggleSet(ui.collapsedLists, id);
      render({ preserveScroll: true });
      return;
    case 'toggle-task':
      toggleTask(id);
      return;
    case 'open-task':
      // Con una selección activa, el click suma o quita tareas en vez de abrir
      // la hoja: así se arma la selección múltiple sin tocar casillas.
      if (ui.selectedTasks.size) {
        toggleTaskSelection(id);
        render({ preserveScroll: true });
        return;
      }
      openTaskSheet(id);
      return;
    case 'new-project':
      openProjectSheet(null, null);
      return;
    case 'project-menu':
      pushSheet({ type: 'project-menu', projectId: id });
      return;
    case 'open-priority-picker':
      openPriorityPicker(id);
      return;
    case 'open-status-picker':
      openStatusPicker(id);
      return;
    case 'toggle-inline-priority':
      toggleInlineMenu('priority', id);
      return;
    case 'toggle-inline-status':
      toggleInlineMenu('status', id);
      return;
    case 'choose-inline-priority':
      setProjectPriority(id, element.dataset.value || null);
      return;
    case 'choose-inline-status':
      setProjectStatus(id, element.dataset.value || 'Activo');
      return;
    case 'edit-project-objective':
      ui.objectiveEditing = id;
      ui.inlineMenu = null;
      render({ preserveScroll: true });
      focusObjectiveEditor();
      return;
    case 'cancel-objective':
      ui.objectiveEditing = null;
      render({ preserveScroll: true });
      return;
    case 'clear-selection':
      ui.selectedTasks.clear();
      render({ preserveScroll: true });
      return;
    case 'blocked-task': {
      const blocked = findTask(id);
      const dependency = taskBlocker(blocked, data.tasks, data.projects, data.lists);
      showToast(
        dependency ? taskBlockerMessage(dependency) : 'Esa tarea está bloqueada.',
      );
      return;
    }
    case 'copy-selected':
      copySelectedTasks('copy');
      return;
    case 'cut-selected':
      copySelectedTasks('cut');
      return;
    case 'paste-tasks':
      pasteTasks();
      return;
    case 'mark-project-done':
      setProjectStatus(id, 'Terminado');
      return;
    case 'new-list':
      openListSheet(null, null);
      return;
    case 'list-menu':
      pushSheet({ type: 'list-menu', listId: id });
      return;
    case 'toggle-item':
      toggleItem(id);
      return;
    case 'edit-item':
      openItemSheet(id);
      return;
    case 'add-item-focus': {
      const input = document.querySelector('.bottom-add input[name="title"]');
      if (input) {
        input.focus();
        input.scrollIntoView({ block: 'center', behavior: 'smooth' });
      }
      return;
    }
    case 'filter-open':
      pushSheet({ type: 'filters' });
      return;
    case 'filter-reset':
      resetFilters();
      return;
    case 'set-theme':
      settings.theme = element.dataset.theme;
      saveSettings(settings);
      applyTheme();
      render({ preserveScroll: true });
      return;
    case 'export-data':
      exportData();
      return;
    case 'import-data':
      importInput.click();
      return;
    case 'open-trash':
      navigate('trash');
      return;
    case 'restore-trash-entry':
      restoreTrashEntry(id);
      return;
    case 'delete-trash-entry':
      requestDeleteTrashEntry(id);
      return;
    case 'empty-trash':
      requestEmptyTrash();
      return;
    case 'edit-shortcut':
      ui.captureShortcut = element.dataset.shortcut || null;
      render({ preserveScroll: true });
      return;
    case 'reset-shortcuts':
      settings.shortcuts = { ...DEFAULT_SHORTCUTS };
      saveSettings(settings);
      ui.captureShortcut = null;
      render({ preserveScroll: true });
      showToast('Atajos restaurados.');
      return;
    case 'toast-action':
      if (toastAction) toastAction();
      hideToast();
      return;

    // Hojas de tarea, proyecto y lista

    case 'open-task-project':
      pushSheet({
        type: 'project-picker',
        title: 'Mover A Proyecto',
        purpose: 'task',
        currentId: currentDraft()?.projectId || null,
        help: 'La tarea se mueve con su historial y deja de aparecer en el proyecto anterior.',
      });
      return;
    case 'open-task-dependency': {
      const sheet = sheets[sheets.length - 1];
      const draft = sheet?.draft || {};
      let currentKind = null;
      let currentId = null;
      if (draft.dependsOn) {
        currentKind = 'task';
        currentId = draft.dependsOn;
      } else if (draft.dependsOnProject) {
        currentKind = 'project';
        currentId = draft.dependsOnProject;
      } else if (draft.dependsOnList) {
        currentKind = 'list';
        currentId = draft.dependsOnList;
      }
      pushSheet({
        type: 'task-picker',
        title: 'Depende De',
        taskId: sheet?.taskId || null,
        projectId: sheet?.draft?.projectId || null,
        currentKind,
        currentId,
        query: '',
      });
      return;
    }
    case 'open-project-parent': {
      const sheet = sheets[sheets.length - 1];
      pushSheet({
        type: 'project-picker',
        title: 'Proyecto Padre',
        purpose: 'project-parent',
        currentId: sheet?.draft?.parentId || null,
        excludeId: sheet?.projectId || null,
        onlyParents: !sheet?.projectId,
        allowNone: true,
        noneLabel: 'Sin Proyecto Padre',
      });
      return;
    }
    case 'open-list-project': {
      const sheet = sheets[sheets.length - 1];
      pushSheet({
        type: 'project-picker',
        title: 'Vincular A Proyecto',
        purpose: 'list-project',
        currentId: sheet?.draft?.projectId || null,
        allowNone: true,
        noneLabel: 'Sin Proyecto',
      });
      return;
    }
    case 'open-list-parent': {
      const sheet = sheets[sheets.length - 1];
      pushSheet({
        type: 'list-picker',
        title: 'Lista Padre',
        purpose: 'list-parent',
        currentId: sheet?.draft?.parentId || null,
        excludeId: sheet?.listId || null,
        onlyParents: !sheet?.listId,
        allowNone: true,
        noneLabel: 'Lista Principal',
      });
      return;
    }
    case 'remove-project-cover': {
      const sheet = sheets[sheets.length - 1];
      if (sheet && sheet.type === 'project') {
        sheet.draft.cover = null;
        sheet.error = null;
        renderOverlay();
      }
      return;
    }
    case 'pick-icon': {
      const sheet = sheets[sheets.length - 1];
      if (sheet && sheet.type === 'project') {
        sheet.draft.icon = element.dataset.icon || null;
        const emoji = overlayRoot.querySelector('input[name="iconEmoji"]');
        if (emoji) emoji.value = '';
        updateIconSelection();
      }
      return;
    }
    case 'set-task-priority':
      setDraftValue('priority', element.dataset.value || null);
      return;
    case 'set-task-state':
      setDraftValue('state', normalizeTaskState(element.dataset.value));
      return;
    case 'toggle-cover': {
      const project = findProject(id);
      if (!project) return;
      toggleSet(ui.openCovers, project.id);
      render({ preserveScroll: true });
      return;
    }
    case 'set-project-status-draft':
      setDraftValue('status', element.dataset.value);
      return;
    case 'set-project-priority-draft':
      setDraftValue('priority', element.dataset.value || null);
      return;
    case 'clear-task-date':
      setDraftValue('dueDate', '');
      return;
    case 'request-delete-task': {
      const taskId = sheets[sheets.length - 1]?.taskId || null;
      const task = taskId ? findTask(taskId) : null;
      openConfirm({
        title: 'Eliminar Tarea',
        message: task
          ? `¿Mover «${task.title}» a la papelera? Podés recuperarla durante ${TRASH_RETENTION_DAYS} días.`
          : `¿Mover esta tarea a la papelera? Podés recuperarla durante ${TRASH_RETENTION_DAYS} días.`,
        confirmLabel: 'Eliminar',
        tone: 'danger',
        onConfirm: () => {
          moveTaskToTrash(taskId);
          persist();
          closeAllSheets();
          render({ preserveScroll: true });
          showToast('Tarea movida a la papelera.');
        },
      });
      return;
    }
    case 'request-delete-project': {
      const sheet = sheets[sheets.length - 1];
      requestDeleteProject(sheet?.projectId);
      return;
    }
    case 'request-delete-list': {
      const sheet = sheets[sheets.length - 1];
      requestDeleteList(sheet?.listId);
      return;
    }
    case 'request-delete-item': {
      const sheet = sheets[sheets.length - 1];
      const found = sheet?.itemId ? findItemById(sheet.itemId) : null;
      openConfirm({
        title: 'Eliminar Ítem',
        message: found
          ? `¿Mover «${found.item.title}» a la papelera? Podés recuperarlo durante ${TRASH_RETENTION_DAYS} días.`
          : '¿Mover este ítem a la papelera?',
        confirmLabel: 'Eliminar',
        tone: 'danger',
        onConfirm: () => {
          moveItemToTrash(sheet.itemId);
          persist();
          closeAllSheets();
          render({ preserveScroll: true });
          showToast('Ítem movido a la papelera.');
        },
      });
      return;
    }

    // Menús

    case 'menu-edit-project':
      closeAllSheets();
      openProjectSheet(id, null);
      return;
    case 'menu-status-project':
      closeAllSheets();
      openStatusPicker(id);
      return;
    case 'menu-priority-project':
      closeAllSheets();
      openPriorityPicker(id);
      return;
    case 'menu-add-subproject':
      closeAllSheets();
      openProjectSheet(null, id);
      return;
    case 'menu-add-task':
      closeAllSheets();
      openNewTask(id);
      return;
    case 'menu-delete-project':
      closeAllSheets();
      requestDeleteProject(id);
      return;
    case 'menu-edit-list':
      closeAllSheets();
      openListSheet(id, null);
      return;
    case 'menu-add-sublist':
      closeAllSheets();
      openListSheet(null, id);
      return;
    case 'menu-add-item': {
      closeAllSheets();
      const input = document.querySelector('.bottom-add input[name="title"]');
      if (input) {
        input.focus();
        input.scrollIntoView({ block: 'center', behavior: 'smooth' });
      }
      return;
    }
    case 'menu-delete-list':
      closeAllSheets();
      requestDeleteList(id);
      return;

    // Pickers

    case 'choose-status':
      chooseStatus(element.dataset.value);
      return;
    case 'choose-priority':
      choosePriority(element.dataset.value || null);
      return;
    case 'choose-project':
      chooseProject(id);
      return;
    case 'choose-list':
      chooseList(id);
      return;
    case 'choose-task-dependency':
      chooseTaskDependency(id);
      return;
    case 'choose-project-dependency':
      chooseProjectDependency(id);
      return;
    case 'choose-list-dependency':
      chooseListDependency(id);
      return;
    case 'pick-emoji':
      applyEmojiSuggestion(Number(element.dataset.index) || 0);
      return;
    case 'choose-icon':
      return;
    case 'toggle-filter-status':
      toggleFilterValue('statuses', element.dataset.value);
      return;
    case 'toggle-filter-priority':
      toggleFilterValue('priorities', element.dataset.value || null);
      return;
    case 'reset-filters':
      resetFilters();
      return;

    // Confirmación

    case 'confirm-yes': {
      const sheet = sheets[sheets.length - 1];
      if (sheet && sheet.type === 'confirm') {
        sheets.pop();
        renderOverlay();
        if (typeof sheet.onConfirm === 'function') sheet.onConfirm();
      }
      return;
    }
    case 'confirm-secondary': {
      const sheet = sheets[sheets.length - 1];
      if (sheet && typeof sheet.onSecondary === 'function') sheet.onSecondary();
      return;
    }
    case 'confirm-no':
      popSheet();
      return;
    default:
      return;
  }
}

// Abrir hojas

function openTaskSheet(taskId, fallbackProjectId = null) {
  if (!data.projects.length) {
    showToast('Primero creá un proyecto para poder agregar tareas.');
    openProjectSheet(null, null);
    return;
  }
  const task = taskId ? findTask(taskId) : null;
  if (taskId && !task) {
    showToast('Esa tarea ya no existe.');
    return;
  }
  pushSheet({
    type: 'task',
    taskId: task ? task.id : null,
    draft: {
      title: task?.title || '',
      description: task?.description || '',
      location: task?.location || '',
      dueDate: task?.dueDate || '',
      priority: task?.priority || null,
      state: normalizeTaskState(task?.state),
      dependsOn: task?.dependsOn || null,
      dependsOnProject: task?.dependsOnProject || null,
      dependsOnList: task?.dependsOnList || null,
      projectId: task?.projectId || fallbackProjectId || data.projects[0]?.id || '',
    },
    error: null,
  });
}

function openNewTask(projectId) {
  openTaskSheet(null, projectId);
}

function openProjectSheet(projectId, parentId) {
  const project = projectId ? findProject(projectId) : null;
  if (projectId && !project) {
    showToast('Ese proyecto ya no existe.');
    return;
  }
  pushSheet({
    type: 'project',
    projectId: project ? project.id : null,
    draft: {
      title: project?.title || '',
      status: project?.status || 'Activo',
      priority: project?.priority || null,
      icon: project?.icon || null,
      description: project?.description || '',
      cover: project?.cover || null,
      parentId: project ? project.parentId || null : parentId || null,
    },
    error: null,
  });
}

function openListSheet(listId, parentId) {
  const list = listId ? findList(listId) : null;
  if (listId && !list) {
    showToast('Esa lista ya no existe.');
    return;
  }
  const parent = parentId ? findList(parentId) : null;
  pushSheet({
    type: 'list',
    listId: list ? list.id : null,
    draft: {
      title: list?.title || '',
      projectId: list ? list.projectId || null : parent?.projectId || null,
      parentId: list ? list.parentId || null : parentId || null,
    },
    error: null,
  });
}

function openItemSheet(itemId) {
  const found = findItemById(itemId);
  if (!found) {
    showToast('Ese ítem ya no existe.');
    return;
  }
  pushSheet({
    type: 'item',
    itemId,
    listId: found.list.id,
    draft: { title: found.item.title, done: Boolean(found.item.done) },
    error: null,
  });
}

function openStatusPicker(projectId) {
  if (!findProject(projectId)) return;
  pushSheet({ type: 'status-picker', projectId });
}

function openPriorityPicker(projectId) {
  if (!findProject(projectId)) return;
  pushSheet({ type: 'priority-picker', projectId });
}

function openConfirm(options) {
  pushSheet({ type: 'confirm', tone: 'neutral', ...options });
}

// Guardar hojas

function saveSheetForm(kind) {
  const sheet = sheets[sheets.length - 1];
  if (!sheet) return;
  try {
    if (kind === 'task') saveTaskSheet(sheet);
    else if (kind === 'project') saveProjectSheet(sheet);
    else if (kind === 'list') saveListSheet(sheet);
    else if (kind === 'item') saveItemSheet(sheet);
  } catch (error) {
    sheet.error = error.message || 'No pudimos guardar.';
    renderOverlay();
  }
}

function saveTaskSheet(sheet) {
  const draft = sheet.draft;
  const title = normalizeTitle(draft.title);
  const description = normalizeDescription(draft.description);
  const location = normalizeLocation(draft.location);
  const dueDate = draft.dueDate ? String(draft.dueDate) : null;
  const priority = draft.priority || null;
  const state = normalizeTaskState(draft.state);
  const dependsOn = draft.dependsOn || null;
  const dependsOnProject = draft.dependsOnProject || null;
  const dependsOnList = draft.dependsOnList || null;
  if (!draft.projectId || !findProject(draft.projectId)) {
    throw new DomainError('Elegí un proyecto para la tarea.');
  }
  if (dependsOn) {
    if (!findTask(dependsOn)) throw new DomainError('La tarea de la que depende ya no existe.');
    if (sheet.taskId && wouldCreateTaskCycle(sheet.taskId, dependsOn, data.tasks)) {
      throw new DomainError('Una tarea no puede depender de sí misma ni crear un círculo.');
    }
  }
  if (dependsOnProject && !findProject(dependsOnProject)) {
    throw new DomainError('El proyecto del que depende ya no existe.');
  }
  if (dependsOnList && !findList(dependsOnList)) {
    throw new DomainError('La lista de la que depende ya no existe.');
  }
  const timestamp = nowIso();
  if (sheet.taskId) {
    const task = findTask(sheet.taskId);
    if (!task) throw new DomainError('Esa tarea ya no existe.');
    task.title = title;
    task.description = description;
    task.location = location;
    task.dueDate = dueDate;
    task.priority = priority;
    task.state = state;
    task.dependsOn = dependsOn;
    task.dependsOnProject = dependsOnProject;
    task.dependsOnList = dependsOnList;
    task.projectId = draft.projectId;
    task.updatedAt = timestamp;
    persist();
    closeAllSheets();
    render({ preserveScroll: true });
    showToast('Tarea guardada.');
    return;
  }
  data.tasks.push({
    id: newId(),
    title,
    done: false,
    projectId: draft.projectId,
    dueDate,
    description,
    location,
    priority,
    state,
    dependsOn,
    dependsOnProject,
    dependsOnList,
    createdAt: timestamp,
    updatedAt: timestamp,
  });
  persist();
  closeAllSheets();
  ui.addingProjectId = null;
  render({ preserveScroll: true });
  showToast('Tarea agregada.');
}

function saveProjectSheet(sheet) {
  const draft = sheet.draft;
  const title = normalizeTitle(draft.title);
  const description = normalizeDescription(draft.description);
  const icon = normalizeIcon(draft.icon);
  const cover = normalizeCover(draft.cover);
  if (!PROJECT_STATUSES.some((status) => status.value === draft.status)) {
    throw new DomainError('Elegí un estado válido.');
  }
  const priority = draft.priority || null;
  if (priority && !PRIORITIES.some((entry) => entry.value === priority)) {
    throw new DomainError('Elegí una prioridad válida.');
  }
  let parentId = draft.parentId || null;
  if (parentId && !findProject(parentId)) throw new DomainError('Ese proyecto padre ya no existe.');

  if (parentId) {
    if (sheet.projectId) {
      if (parentId === sheet.projectId) throw new DomainError('Un proyecto no puede ser su propio padre.');
      if (!validProjectParents(sheet.projectId, data.projects).some((project) => project.id === parentId)) {
        throw new DomainError('Ese proyecto no puede ser el padre: se pasarían de tres niveles.');
      }
    } else {
      const depth = projectDepth(parentId, data.projects);
      if (depth < 0 || depth >= MAX_SUBPROJECT_DEPTH) {
        throw new DomainError('No se pueden anidar más de tres niveles de subproyectos.');
      }
    }
  }

  const timestamp = nowIso();
  if (sheet.projectId) {
    const project = findProject(sheet.projectId);
    if (!project) throw new DomainError('Ese proyecto ya no existe.');
    project.title = title;
    project.status = draft.status;
    project.priority = priority;
    project.icon = icon;
    project.description = description;
    project.cover = cover;
    project.parentId = parentId;
    project.updatedAt = timestamp;
    persist();
    closeAllSheets();
    render({ preserveScroll: true });
    showToast('Proyecto guardado.');
    return;
  }

  data.projects.push({
    id: newId(),
    title,
    status: draft.status,
    parentId,
    priority,
    icon,
    description,
    cover,
    createdAt: timestamp,
    updatedAt: timestamp,
  });
  persist();
  closeAllSheets();
  render({ preserveScroll: true });
  showToast('Proyecto creado.');
}

function saveListSheet(sheet) {
  const draft = sheet.draft;
  const title = normalizeTitle(draft.title);
  const projectId = draft.projectId || null;
  if (projectId && !findProject(projectId)) throw new DomainError('Ese proyecto ya no existe.');
  const parentId = draft.parentId || null;
  if (parentId && !findList(parentId)) throw new DomainError('Esa lista padre ya no existe.');

  if (parentId) {
    if (sheet.listId) {
      if (parentId === sheet.listId) throw new DomainError('Una lista no puede ser su propia padre.');
      if (!validListParents(sheet.listId, data.lists).some((list) => list.id === parentId)) {
        throw new DomainError('Esa lista no puede ser la padre: se pasarían de tres niveles.');
      }
    } else if (!canHaveSublist(parentId, data.lists)) {
      throw new DomainError('No se pueden anidar más de tres niveles de listas.');
    }
  }

  const timestamp = nowIso();
  if (sheet.listId) {
    const list = findList(sheet.listId);
    if (!list) throw new DomainError('Esa lista ya no existe.');
    if (list.parentId !== parentId) {
      list.parentId = parentId;
      list.position = nextChildPosition(parentId);
    }
    list.title = title;
    list.projectId = projectId;
    list.updatedAt = timestamp;
    persist();
    closeAllSheets();
    render({ preserveScroll: true });
    showToast('Lista guardada.');
    return;
  }

  data.lists.push({
    id: newId(),
    title,
    projectId,
    parentId,
    position: nextChildPosition(parentId),
    createdAt: timestamp,
    updatedAt: timestamp,
    items: [],
  });
  persist();
  closeAllSheets();
  render({ preserveScroll: true });
  showToast('Lista creada.');
}

function saveItemSheet(sheet) {
  const draft = sheet.draft;
  const title = normalizeTitle(draft.title, MAX_ITEM_TITLE_LENGTH);
  const found = findItemById(sheet.itemId);
  if (!found) throw new DomainError('Ese ítem ya no existe.');
  found.item.title = title;
  found.item.done = Boolean(draft.done);
  found.list.updatedAt = nowIso();
  persist();
  closeAllSheets();
  render({ preserveScroll: true });
  showToast('Ítem guardado.');
}

// Mutaciones

function toggleTask(taskId) {
  const task = findTask(taskId);
  if (!task) return;
  const blockedBy = taskBlockedBy(task, data.tasks, data.projects, data.lists);
  if (blockedBy) {
    showToast(taskBlockerMessage(blockedBy));
    return;
  }
  const done = !task.done;
  task.done = done;
  task.updatedAt = nowIso();
  persist();
  const row = document
    .querySelector(`[data-action="toggle-task"][data-id="${taskId}"]`)
    ?.closest('.task-row');
  if (row) {
    animateCompletion(row, done);
    setTimeout(() => render({ preserveScroll: true }), COMPLETION_TOTAL_MS);
  } else {
    render({ preserveScroll: true });
  }
}

function toggleItem(itemId) {
  const found = findItemById(itemId);
  if (!found) return;
  const done = !found.item.done;
  found.item.done = done;
  found.list.updatedAt = nowIso();
  persist();
  const row = document
    .querySelector(`[data-action="toggle-item"][data-id="${itemId}"]`)
    ?.closest('.item-row');
  if (row) {
    animateCompletion(row, done);
    setTimeout(() => render({ preserveScroll: true }), COMPLETION_TOTAL_MS);
  } else {
    render({ preserveScroll: true });
  }
}

// Anima el check y el tachado en la fila que ya está en pantalla. Después se
// vuelve a renderizar para que el progreso y los contadores queden al día.
function animateCompletion(row, done) {
  const check = row.querySelector('.task-check');
  if (check) {
    check.classList.toggle('is-checked', done);
    check.innerHTML = done ? icon('check', 'check-mark') : '';
  }
  row.classList.toggle('is-done', done);
  row.classList.add('is-completing');
  const title = row.querySelector('.task-title, .item-title');
  if (title) {
    title.querySelector('.strike-overlay')?.remove();
    if (done) {
      const overlay = document.createElement('span');
      overlay.className = 'strike-overlay';
      overlay.setAttribute('aria-hidden', 'true');
      overlay.textContent = title.textContent;
      title.appendChild(overlay);
    }
  }
  setTimeout(() => row.classList.remove('is-completing'), COMPLETION_TOTAL_MS);
  if (done) {
    // Se va desvaneciendo antes del re-render para que no desaparezca de golpe.
    setTimeout(() => row.classList.add('is-leaving'), COMPLETION_LEAVE_MS);
  }
}

function setProjectStatus(projectId, status) {
  const project = findProject(projectId);
  if (!project) return;
  project.status = status;
  project.updatedAt = nowIso();
  ui.inlineMenu = null;
  persist();
  closeAllSheets();
  render({ preserveScroll: true });
  const meta = PROJECT_STATUSES.find((entry) => entry.value === status);
  showToast(`Estado: ${meta ? meta.label : status}.`);
}

function setProjectPriority(projectId, priority) {
  const project = findProject(projectId);
  if (!project) return;
  project.priority = priority || null;
  project.updatedAt = nowIso();
  ui.inlineMenu = null;
  persist();
  closeAllSheets();
  render({ preserveScroll: true });
  const meta = priorityMeta(priority);
  showToast(meta ? `Prioridad: ${meta.label}.` : 'Prioridad quitada.');
}

function toggleInlineMenu(type, projectId) {
  const project = findProject(projectId);
  if (!project) return;
  const open = ui.inlineMenu?.type === type && ui.inlineMenu.projectId === projectId;
  ui.inlineMenu = open ? null : { type, projectId };
  render({ preserveScroll: true });
}

function toggleTaskSelection(taskId) {
  if (ui.selectedTasks.has(taskId)) ui.selectedTasks.delete(taskId);
  else ui.selectedTasks.add(taskId);
}

function focusObjectiveEditor() {
  requestAnimationFrame(() => {
    const textarea = document.querySelector('[data-objective-form] textarea[name="description"]');
    if (!textarea) return;
    textarea.focus();
    textarea.setSelectionRange(textarea.value.length, textarea.value.length);
  });
}

function saveObjectiveForm(form) {
  const project = findProject(form.dataset.id);
  if (!project) return;
  const textarea = form.querySelector('textarea[name="description"]');
  try {
    project.description = normalizeDescription(textarea ? textarea.value : '');
    project.updatedAt = nowIso();
    ui.objectiveEditing = null;
    persist();
    render({ preserveScroll: true });
    showToast(project.description ? 'Objetivo guardado.' : 'Objetivo quitado.');
  } catch (error) {
    showToast(error.message || 'No pudimos guardar el objetivo.');
  }
}

function chooseStatus(value) {
  const sheet = sheets[sheets.length - 1];
  if (!sheet || sheet.type !== 'status-picker') return;
  setProjectStatus(sheet.projectId, value);
}

function choosePriority(value) {
  const sheet = sheets[sheets.length - 1];
  if (!sheet || sheet.type !== 'priority-picker') return;
  setProjectPriority(sheet.projectId, value);
}

function chooseProject(projectId) {
  const picker = sheets[sheets.length - 1];
  if (!picker || picker.type !== 'project-picker') return;
  sheets.pop();
  const parent = sheets[sheets.length - 1];
  if (parent && parent.draft) {
    if (picker.purpose === 'task') parent.draft.projectId = projectId;
    else if (picker.purpose === 'project-parent') parent.draft.parentId = projectId || null;
    else if (picker.purpose === 'list-project') parent.draft.projectId = projectId || null;
    parent.error = null;
  }
  renderOverlay();
}

function chooseList(listId) {
  const picker = sheets[sheets.length - 1];
  if (!picker || picker.type !== 'list-picker') return;
  sheets.pop();
  const parent = sheets[sheets.length - 1];
  if (parent && parent.draft && picker.purpose === 'list-parent') {
    parent.draft.parentId = listId || null;
    parent.error = null;
  }
  renderOverlay();
}

function applyTaskDependency(parent, fields) {
  if (!parent || parent.type !== 'task' || !parent.draft) return;
  parent.draft.dependsOn = fields.dependsOn || null;
  parent.draft.dependsOnProject = fields.dependsOnProject || null;
  parent.draft.dependsOnList = fields.dependsOnList || null;
  parent.error = null;
}

function chooseTaskDependency(taskId) {
  const picker = sheets[sheets.length - 1];
  if (!picker || picker.type !== 'task-picker') return;
  if (taskId && (!findTask(taskId) || findTask(taskId).id === picker.taskId)) return;
  sheets.pop();
  applyTaskDependency(sheets[sheets.length - 1], { dependsOn: taskId });
  renderOverlay();
}

function chooseProjectDependency(projectId) {
  const picker = sheets[sheets.length - 1];
  if (!picker || picker.type !== 'task-picker') return;
  if (projectId && !findProject(projectId)) return;
  sheets.pop();
  applyTaskDependency(sheets[sheets.length - 1], { dependsOnProject: projectId });
  renderOverlay();
}

function chooseListDependency(listId) {
  const picker = sheets[sheets.length - 1];
  if (!picker || picker.type !== 'task-picker') return;
  if (listId && !findList(listId)) return;
  sheets.pop();
  applyTaskDependency(sheets[sheets.length - 1], { dependsOnList: listId });
  renderOverlay();
}

function requestDeleteProject(projectId) {
  const project = findProject(projectId);
  if (!project) return;
  const ids = subtreeIds(projectId, data.projects);
  const taskCount = data.tasks.filter((task) => ids.has(task.projectId)).length;
  const subprojects = ids.size - 1;
  const parts = [];
  if (subprojects > 0) parts.push(`${subprojects} ${subprojects === 1 ? 'subproyecto' : 'subproyectos'}`);
  if (taskCount > 0) parts.push(`${taskCount} ${taskCount === 1 ? 'tarea' : 'tareas'}`);
  const extra = parts.length ? ` También se van a mover ${parts.join(' y ')}.` : '';
  openConfirm({
    title: 'Eliminar Proyecto',
    message: `¿Mover «${project.title}» a la papelera?${extra} Las listas vinculadas quedan sueltas. Podés recuperarlo durante ${TRASH_RETENTION_DAYS} días.`,
    confirmLabel: 'Eliminar',
    tone: 'danger',
    onConfirm: () => {
      moveProjectToTrash(projectId);
      persist();
      closeAllSheets();
      render({ preserveScroll: true });
      showToast('Proyecto movido a la papelera.');
    },
  });
}

function requestDeleteList(listId) {
  const list = findList(listId);
  if (!list) return;
  const ids = listSubtree(listId);
  const itemCount = data.lists
    .filter((candidate) => ids.has(candidate.id))
    .reduce((sum, candidate) => sum + (candidate.items || []).length, 0);
  const extra = itemCount ? ` Se van a mover ${itemCount} ${itemCount === 1 ? 'ítem' : 'ítems'}.` : '';
  openConfirm({
    title: 'Eliminar Lista',
    message: `¿Mover «${list.title}» a la papelera?${extra} Podés recuperarla durante ${TRASH_RETENTION_DAYS} días.`,
    confirmLabel: 'Eliminar',
    tone: 'danger',
    onConfirm: () => {
      moveListToTrash(listId);
      persist();
      closeAllSheets();
      render({ preserveScroll: true });
      showToast('Lista movida a la papelera.');
    },
  });
}

function listSubtree(rootId) {
  const result = new Set();
  const pending = [rootId];
  while (pending.length) {
    const current = pending.shift();
    if (result.has(current)) continue;
    result.add(current);
    data.lists
      .filter((list) => list.parentId === current)
      .forEach((child) => pending.push(child.id));
  }
  return result;
}

function nextChildPosition(parentId) {
  let max = -1;
  data.lists
    .filter((list) => list.parentId === parentId)
    .forEach((list) => {
      max = Math.max(max, list.position ?? 0);
    });
  if (parentId) {
    const parent = findList(parentId);
    (parent?.items || []).forEach((item) => {
      max = Math.max(max, item.position ?? 0);
    });
  }
  return max + 1;
}

// Filtros

function toggleFilterValue(field, value) {
  const list = settings.filter[field];
  const index = list.findIndex((entry) => entry === value);
  if (index >= 0) list.splice(index, 1);
  else list.push(value);
  saveSettings(settings);
  render({ preserveScroll: true });
  renderOverlay();
}

function resetFilters() {
  settings.filter = { statuses: [...DEFAULT_STATUSES], priorities: [...ALL_PRIORITIES] };
  saveSettings(settings);
  render({ preserveScroll: true });
  renderOverlay();
  showToast('Filtros quitados.');
}

// Import / export

function exportData() {
  try {
    const text = encodeBackup(data);
    const blob = new Blob([text], { type: 'application/json;charset=utf-8' });
    const url = URL.createObjectURL(blob);
    const anchor = document.createElement('a');
    const name = `list-master-${localDate()}.json`;
    anchor.href = url;
    anchor.download = name;
    anchor.rel = 'noopener';
    document.body.appendChild(anchor);
    anchor.click();
    anchor.remove();
    setTimeout(() => URL.revokeObjectURL(url), 5000);
    showToast(`Listo, guardaste todo en ${name}.`);
  } catch (error) {
    console.error(error);
    showToast('No pudimos exportar. Probá de nuevo.');
  }
}

async function onImportFile() {
  const file = importInput.files && importInput.files[0];
  importInput.value = '';
  if (!file) return;
  let text;
  try {
    text = await file.text();
  } catch {
    showToast('No pudimos leer el archivo.');
    return;
  }
  let parsed;
  try {
    parsed = decodeBackup(text);
  } catch (error) {
    showToast(error.message || 'No pudimos importar. El archivo no parece un export de List Master.');
    return;
  }
  openConfirm({
    title: 'Importar JSON',
    message: `El archivo «${file.name}» tiene ${parsed.projects.length} ${parsed.projects.length === 1 ? 'proyecto' : 'proyectos'}, ${parsed.tasks.length} ${parsed.tasks.length === 1 ? 'tarea' : 'tareas'} y ${parsed.lists.length} ${parsed.lists.length === 1 ? 'lista' : 'listas'}. Importar reemplaza todo lo que tenés ahora.`,
    confirmLabel: 'Importar Igual',
    tone: 'danger',
    secondaryLabel: 'Exportar Primero',
    onSecondary: exportData,
    onConfirm: () => {
      data = normalizeData(parsed);
      persist({ immediate: true });
      ui.expandedProjects.clear();
      ui.expandedLists.clear();
      ui.collapsedLists.clear();
      closeAllSheets();
      navigate('pending');
      showToast('Importaste todo. Tus datos anteriores fueron reemplazados.');
    },
  });
}

// Tema y servicio

function normalizeSettings(raw) {
  const merged = cloneSettings(DEFAULT_SETTINGS);
  if (!raw || typeof raw !== 'object') return merged;
  if (['light', 'dark', 'system'].includes(raw.theme)) merged.theme = raw.theme;
  merged.showDoneTasks = Boolean(raw.showDoneTasks);
  merged.showDoneListItems = Boolean(raw.showDoneListItems);
  merged.showProjectCover = raw.showProjectCover !== false;
  const filter = raw.filter && typeof raw.filter === 'object' ? raw.filter : {};
  if (Array.isArray(filter.statuses)) {
    merged.filter.statuses = filter.statuses.filter((status) =>
      PROJECT_STATUSES.some((entry) => entry.value === status),
    );
  }
  if (Array.isArray(filter.priorities)) {
    merged.filter.priorities = filter.priorities.filter((priority) => ALL_PRIORITIES.includes(priority));
  }
  merged.shortcuts = normalizeShortcuts(raw.shortcuts);
  return merged;
}

function cloneSettings(source) {
  return {
    theme: source.theme,
    showDoneTasks: source.showDoneTasks,
    showDoneListItems: source.showDoneListItems,
    showProjectCover: source.showProjectCover !== false,
    filter: {
      statuses: [...source.filter.statuses],
      priorities: [...source.filter.priorities],
    },
    shortcuts: { ...(source.shortcuts || DEFAULT_SHORTCUTS) },
  };
}

function applyTheme() {
  const resolved =
    settings.theme === 'system'
      ? window.matchMedia('(prefers-color-scheme: dark)').matches
        ? 'dark'
        : 'light'
      : settings.theme;
  document.documentElement.dataset.theme = resolved;
  const meta = document.querySelector('meta[name="theme-color"]');
  if (meta) meta.setAttribute('content', resolved === 'dark' ? '#0B0B0B' : '#F7F7F7');
}

function registerServiceWorker() {
  if (!('serviceWorker' in navigator)) return;
  if (location.protocol !== 'https:' && location.hostname !== 'localhost' && location.hostname !== '127.0.0.1') {
    return;
  }
  navigator.serviceWorker.register('sw.js').catch((error) => {
    console.warn('No se pudo registrar el modo offline.', error);
  });
}

// Persistencia y utilidades

function persist({ immediate = false } = {}) {
  const saveError = () =>
    showToast(
      globalThis.LM_REMOTE
        ? 'No pudimos guardar en el celular.'
        : 'No pudimos guardar los datos en este iPhone.',
    );
  if (saveTimer) {
    clearTimeout(saveTimer);
    saveTimer = null;
  }
  if (immediate) {
    saveData(data).catch(saveError);
    return;
  }
  saveTimer = setTimeout(() => {
    saveTimer = null;
    saveData(data).catch(saveError);
  }, 120);
}

function findProject(id) {
  return data.projects.find((project) => project.id === id) || null;
}

function findTask(id) {
  return data.tasks.find((task) => task.id === id) || null;
}

function findList(id) {
  return data.lists.find((list) => list.id === id) || null;
}

function findItemById(itemId) {
  for (const list of data.lists) {
    const item = (list.items || []).find((candidate) => candidate.id === itemId);
    if (item) return { list, item };
  }
  return null;
}

function cloneValue(value) {
  if (value === undefined) return undefined;
  return JSON.parse(JSON.stringify(value));
}

function allUsedIds() {
  const used = new Set();
  data.projects.forEach((project) => used.add(project.id));
  data.tasks.forEach((task) => used.add(task.id));
  data.lists.forEach((list) => {
    used.add(list.id);
    (list.items || []).forEach((item) => used.add(item.id));
  });
  return used;
}

function normalizeData(raw) {
  const source = raw && typeof raw === 'object' ? raw : {};
  const normalized = {
    projects: Array.isArray(source.projects) ? source.projects : [],
    tasks: Array.isArray(source.tasks) ? source.tasks : [],
    lists: Array.isArray(source.lists) ? source.lists : [],
    trash: pruneTrash(source.trash),
  };
  normalized.tasks.forEach((task) => {
    if (!task || typeof task !== 'object') return;
    task.state = normalizeTaskState(task.state);
    task.description = task.description || '';
    task.location = task.location || '';
    task.dependsOn = task.dependsOn || null;
    task.dependsOnProject = task.dependsOnProject || null;
    task.dependsOnList = task.dependsOnList || null;
  });
  clearMissingTaskDependencies(normalized.tasks, normalized.projects, normalized.lists);
  return normalized;
}

// Papelera

function pushTrash(kind, title, payload) {
  const entry = {
    id: newId(),
    kind,
    title: String(title || 'Sin título'),
    deletedAt: nowIso(),
    payload: cloneValue(payload),
  };
  data.trash = pruneTrash([entry, ...(Array.isArray(data.trash) ? data.trash : [])]);
  return entry;
}

function moveTaskToTrash(taskId) {
  const task = findTask(taskId);
  if (!task) return;
  pushTrash('task', task.title, { task: cloneValue(task) });
  data.tasks = data.tasks.filter((candidate) => candidate.id !== taskId);
  clearMissingTaskDependencies(data.tasks, data.projects, data.lists);
  ui.selectedTasks.delete(taskId);
}

function moveProjectToTrash(projectId) {
  const project = findProject(projectId);
  if (!project) return;
  const ids = subtreeIds(projectId, data.projects);
  const projects = data.projects.filter((candidate) => ids.has(candidate.id));
  const tasks = data.tasks.filter((task) => ids.has(task.projectId));
  const linkedListIds = data.lists
    .filter((list) => list.projectId && ids.has(list.projectId))
    .map((list) => list.id);
  pushTrash('project', project.title, {
    rootId: project.id,
    projects: cloneValue(projects),
    tasks: cloneValue(tasks),
    linkedListIds,
  });
  data.projects = data.projects.filter((candidate) => !ids.has(candidate.id));
  data.tasks = data.tasks.filter((task) => !ids.has(task.projectId));
  data.lists.forEach((list) => {
    if (list.projectId && ids.has(list.projectId)) {
      list.projectId = null;
      list.updatedAt = nowIso();
    }
  });
  clearMissingTaskDependencies(data.tasks, data.projects, data.lists);
  tasks.forEach((task) => ui.selectedTasks.delete(task.id));
}

function moveListToTrash(listId) {
  const list = findList(listId);
  if (!list) return;
  const ids = listSubtree(listId);
  const lists = data.lists.filter((candidate) => ids.has(candidate.id));
  pushTrash('list', list.title, { rootId: list.id, lists: cloneValue(lists) });
  data.lists = data.lists.filter((candidate) => !ids.has(candidate.id));
  clearMissingTaskDependencies(data.tasks, data.projects, data.lists);
}

function moveItemToTrash(itemId) {
  const found = findItemById(itemId);
  if (!found) return;
  pushTrash('item', found.item.title, {
    listId: found.list.id,
    item: cloneValue(found.item),
  });
  found.list.items = (found.list.items || []).filter((item) => item.id !== itemId);
  found.list.updatedAt = nowIso();
}

function restoreTrashEntry(entryId) {
  const index = (data.trash || []).findIndex((entry) => entry.id === entryId);
  if (index < 0) return;
  const entry = data.trash[index];
  try {
    if (entry.kind === 'task') restoreTaskEntry(entry);
    else if (entry.kind === 'project') restoreProjectEntry(entry);
    else if (entry.kind === 'list') restoreListEntry(entry);
    else if (entry.kind === 'item') restoreItemEntry(entry);
    else throw new Error('Ese elemento no se puede restaurar.');
    data.trash.splice(index, 1);
    persist();
    render({ preserveScroll: true });
    showToast('Elemento restaurado.');
  } catch (error) {
    showToast(error.message || 'No pudimos restaurar ese elemento.');
  }
}

function restoreTaskEntry(entry) {
  const task = cloneValue(entry.payload?.task);
  if (!task || typeof task !== 'object') throw new Error('La tarea guardada está dañada.');
  if (!findProject(task.projectId)) {
    throw new Error('El proyecto de esa tarea ya no existe. Restaurá el proyecto primero.');
  }
  const used = allUsedIds();
  if (used.has(task.id)) task.id = newId();
  task.dependsOn = task.dependsOn && findTask(task.dependsOn) ? task.dependsOn : null;
  task.dependsOnProject =
    task.dependsOnProject && findProject(task.dependsOnProject) ? task.dependsOnProject : null;
  task.dependsOnList =
    task.dependsOnList && findList(task.dependsOnList) ? task.dependsOnList : null;
  task.state = normalizeTaskState(task.state);
  task.description = task.description || '';
  task.location = task.location || '';
  task.dueDate = task.dueDate || null;
  task.priority = task.priority || null;
  data.tasks.push(task);
}

function restoreProjectEntry(entry) {
  const payload = entry.payload || {};
  const projects = Array.isArray(payload.projects) ? payload.projects : [];
  if (!projects.length) throw new Error('El proyecto guardado está dañado.');
  const used = allUsedIds();
  const projectMap = new Map();
  const restoredProjects = projects.map((original) => {
    const project = cloneValue(original);
    if (!project || typeof project !== 'object') throw new Error('El proyecto guardado está dañado.');
    if (!project.id || used.has(project.id)) project.id = newId();
    used.add(project.id);
    projectMap.set(original.id, project.id);
    project.description = project.description || '';
    return project;
  });
  restoredProjects.forEach((project, position) => {
    const original = projects[position];
    project.parentId = original.parentId
      ? projectMap.get(original.parentId) || (findProject(original.parentId) ? original.parentId : null)
      : null;
  });

  const taskMap = new Map();
  const restoredTasks = (Array.isArray(payload.tasks) ? payload.tasks : []).map((original) => {
    const task = cloneValue(original);
    if (!task || typeof task !== 'object') throw new Error('Una tarea guardada está dañada.');
    const mappedProject = projectMap.get(task.projectId);
    const targetProjectId = mappedProject || (findProject(task.projectId) ? task.projectId : null);
    if (!targetProjectId) return null;
    if (!task.id || used.has(task.id)) task.id = newId();
    used.add(task.id);
    taskMap.set(original.id, task.id);
    task.projectId = targetProjectId;
    return task;
  }).filter(Boolean);
  restoredTasks.forEach((task) => {
    task.dependsOn = task.dependsOn
      ? taskMap.get(task.dependsOn) || (findTask(task.dependsOn) ? task.dependsOn : null)
      : null;
    task.dependsOnProject = task.dependsOnProject
      ? projectMap.get(task.dependsOnProject) ||
        (findProject(task.dependsOnProject) ? task.dependsOnProject : null)
      : null;
    task.dependsOnList =
      task.dependsOnList && findList(task.dependsOnList) ? task.dependsOnList : null;
    task.state = normalizeTaskState(task.state);
    task.description = task.description || '';
    task.location = task.location || '';
  });

  data.projects.push(...restoredProjects);
  data.tasks.push(...restoredTasks);
  const rootId = projectMap.get(payload.rootId) || restoredProjects[0].id;
  (Array.isArray(payload.linkedListIds) ? payload.linkedListIds : []).forEach((listId) => {
    const list = findList(listId);
    if (list) {
      list.projectId = rootId;
      list.updatedAt = nowIso();
    }
  });
  clearMissingTaskDependencies(data.tasks, data.projects, data.lists);
}

function restoreListEntry(entry) {
  const payload = entry.payload || {};
  const lists = Array.isArray(payload.lists) ? payload.lists : [];
  if (!lists.length) throw new Error('La lista guardada está dañada.');
  const used = allUsedIds();
  const listMap = new Map();
  const restoredLists = lists.map((original) => {
    const list = cloneValue(original);
    if (!list || typeof list !== 'object') throw new Error('La lista guardada está dañada.');
    if (!list.id || used.has(list.id)) list.id = newId();
    used.add(list.id);
    listMap.set(original.id, list.id);
    if (!findProject(list.projectId)) list.projectId = null;
    list.items = (Array.isArray(list.items) ? list.items : []).map((item) => {
      const copy = cloneValue(item);
      if (!copy.id || used.has(copy.id)) copy.id = newId();
      used.add(copy.id);
      return copy;
    });
    return list;
  });
  restoredLists.forEach((list, position) => {
    const original = lists[position];
    list.parentId = original.parentId
      ? listMap.get(original.parentId) || (findList(original.parentId) ? original.parentId : null)
      : null;
  });
  data.lists.push(...restoredLists);
  clearMissingTaskDependencies(data.tasks, data.projects, data.lists);
}

function restoreItemEntry(entry) {
  const list = findList(entry.payload?.listId);
  const item = cloneValue(entry.payload?.item);
  if (!list) throw new Error('La lista de ese ítem ya no existe.');
  if (!item || typeof item !== 'object') throw new Error('El ítem guardado está dañado.');
  const used = allUsedIds();
  if (!item.id || used.has(item.id)) item.id = newId();
  const items = list.items || (list.items = []);
  item.position = items.reduce((max, candidate) => Math.max(max, candidate.position ?? -1), -1) + 1;
  items.push(item);
  list.updatedAt = nowIso();
}

function requestDeleteTrashEntry(entryId) {
  const entry = data.trash.find((candidate) => candidate.id === entryId);
  if (!entry) return;
  openConfirm({
    title: 'Eliminar Para Siempre',
    message: `¿Borrar «${entry.title}» de la papelera? Esto no se puede deshacer.`,
    confirmLabel: 'Eliminar',
    tone: 'danger',
    onConfirm: () => {
      data.trash = data.trash.filter((candidate) => candidate.id !== entryId);
      persist();
      render({ preserveScroll: true });
      showToast('Eliminado para siempre.');
    },
  });
}

function requestEmptyTrash() {
  if (!data.trash.length) return;
  openConfirm({
    title: 'Vaciar Papelera',
    message: '¿Borrar todo lo que está en la papelera? Esto no se puede deshacer.',
    confirmLabel: 'Vaciar',
    tone: 'danger',
    onConfirm: () => {
      data.trash = [];
      persist();
      render({ preserveScroll: true });
      showToast('Papelera vaciada.');
    },
  });
}

// Cortar, copiar y pegar tareas seleccionadas

function copySelectedTasks(mode) {
  const selected = data.tasks.filter((task) => ui.selectedTasks.has(task.id));
  if (!selected.length) {
    showToast('Mantené presionada una tarea para seleccionarla.');
    return;
  }
  taskClipboard = {
    mode,
    sourceProjectId: selected[0].projectId,
    tasks: cloneValue(selected),
  };
  if (mode === 'cut') {
    const ids = new Set(selected.map((task) => task.id));
    const affected = data.tasks
      .filter((task) => task.dependsOn && ids.has(task.dependsOn))
      .map((task) => ({ id: task.id, dependsOn: task.dependsOn }));
    data.tasks = data.tasks.filter((task) => !ids.has(task.id));
    data.tasks.forEach((task) => {
      if (task.dependsOn && ids.has(task.dependsOn)) task.dependsOn = null;
    });
    ui.selectedTasks.clear();
    persist();
    render({ preserveScroll: true });
    showToast(`${selected.length} ${selected.length === 1 ? 'tarea cortada' : 'tareas cortadas'}.`, {
      actionLabel: 'Deshacer',
      onAction: () => {
        data.tasks.push(...cloneValue(selected));
        affected.forEach((entry) => {
          const task = findTask(entry.id);
          if (task) task.dependsOn = entry.dependsOn;
        });
        persist();
        render({ preserveScroll: true });
        showToast('Tareas restauradas.');
      },
    });
    return;
  }
  showToast(`${selected.length} ${selected.length === 1 ? 'tarea copiada' : 'tareas copiadas'}.`);
}

function pasteTasks() {
  if (!taskClipboard || !taskClipboard.tasks.length) {
    showToast('No hay tareas para pegar.');
    return;
  }
  const targetProjectId =
    route.name === 'project' && findProject(route.id)
      ? route.id
      : taskClipboard.sourceProjectId;
  if (!findProject(targetProjectId)) {
    showToast('Abrí un proyecto para pegar las tareas.');
    return;
  }
  const idMap = new Map();
  taskClipboard.tasks.forEach((task) => idMap.set(task.id, newId()));
  const timestamp = nowIso();
  const copies = taskClipboard.tasks.map((task) => ({
    ...cloneValue(task),
    id: idMap.get(task.id),
    projectId: targetProjectId,
    state: normalizeTaskState(task.state),
    dependsOn: task.dependsOn && idMap.has(task.dependsOn) ? idMap.get(task.dependsOn) : null,
    dependsOnProject:
      task.dependsOnProject && findProject(task.dependsOnProject) ? task.dependsOnProject : null,
    dependsOnList: task.dependsOnList && findList(task.dependsOnList) ? task.dependsOnList : null,
    createdAt: timestamp,
    updatedAt: timestamp,
  }));
  data.tasks.push(...copies);
  ui.selectedTasks = new Set(copies.map((task) => task.id));
  const wasCut = taskClipboard.mode === 'cut';
  if (wasCut) taskClipboard = null;
  persist();
  render({ preserveScroll: true });
  showToast(`${copies.length} ${copies.length === 1 ? 'tarea pegada' : 'tareas pegadas'}.`);
}

function currentDraft() {
  const sheet = sheets[sheets.length - 1];
  return sheet ? sheet.draft : null;
}

function toggleSet(set, value) {
  if (set.has(value)) set.delete(value);
  else set.add(value);
}

function setDraftValue(field, value) {
  const sheet = sheets[sheets.length - 1];
  if (!sheet || !sheet.draft) return;
  sheet.draft[field] = value;
  if (sheet.error) sheet.error = null;
  if (sheet.type === 'task' && field === 'dueDate') {
    updateTaskDateUi(sheet);
    return;
  }
  renderOverlay();
}

/** Actualiza la fecha visible sin destruir el input nativo (si no, el selector se cierra). */
function updateTaskDateUi(sheet) {
  const layer = overlayRoot.querySelector('.sheet-layer:last-child');
  if (!layer) return;
  const date = sheet.draft?.dueDate || '';
  const text = layer.querySelector('.date-text');
  if (text) {
    text.innerHTML = `${icon('calendar', 'tiny')}${escapeHtml(date ? formatLongDate(date) : 'Sin Fecha')}`;
    text.classList.toggle('muted', !date);
  }
  const clear = layer.querySelector('.clear-date');
  if (clear) clear.hidden = !date;
}

function updateIconSelection() {
  const sheet = sheets[sheets.length - 1];
  if (!sheet) return;
  const selected = sheet.draft.icon || '';
  overlayRoot.querySelectorAll('.icon-choice').forEach((button) => {
    const isSelected = (button.dataset.icon || '') === selected;
    button.classList.toggle('is-selected', isSelected);
    button.setAttribute('aria-pressed', isSelected ? 'true' : 'false');
  });
}

function focusInline(kind, ownerId) {
  requestAnimationFrame(() => {
    if (kind === 'task') {
      const form = document.querySelector(`[data-add-task][data-project="${cssEscape(ownerId)}"]`);
      form?.querySelector('input[name="title"]')?.focus();
    } else {
      const form = document.querySelector(`[data-add-item][data-list="${cssEscape(ownerId)}"]`);
      form?.querySelector('input[name="title"]')?.focus();
    }
  });
}

function cssEscape(value) {
  if (window.CSS && typeof window.CSS.escape === 'function') return window.CSS.escape(value);
  return String(value).replace(/["\\]/g, '\\$&');
}

function goBack() {
  if (route.name === 'project') {
    const project = findProject(route.id);
    if (project && project.parentId && findProject(project.parentId)) {
      navigate('project', project.parentId);
    } else {
      navigate('projects');
    }
    return;
  }
  if (route.name === 'list') {
    const list = findList(route.id);
    if (list && list.parentId && findList(list.parentId)) {
      navigate('list', list.parentId);
    } else {
      navigate('lists');
    }
    return;
  }
  if (route.name === 'trash') {
    navigate('settings');
    return;
  }
  if (route.name !== 'pending' && history.length > 1) history.back();
  else navigate('pending');
}

function showToast(message, { actionLabel = null, onAction = null, tone = 'neutral' } = {}) {
  hideToast();
  if (toastClearTimer) {
    clearTimeout(toastClearTimer);
    toastClearTimer = null;
  }
  toastAction = typeof onAction === 'function' ? onAction : null;
  toastRoot.innerHTML = `<div class="toast tone-${tone}" role="status">
    <span>${escapeHtml(message)}</span>
    ${actionLabel ? `<button type="button" class="toast-action" data-action="toast-action">${escapeHtml(actionLabel)}</button>` : ''}
  </div>`;
  requestAnimationFrame(() => toastRoot.querySelector('.toast')?.classList.add('is-visible'));
  toastTimer = setTimeout(hideToast, actionLabel ? 6500 : 4200);
}

function hideToast() {
  if (toastTimer) {
    clearTimeout(toastTimer);
    toastTimer = null;
  }
  toastAction = null;
  const toast = toastRoot.querySelector('.toast');
  if (toast) toast.classList.remove('is-visible');
  if (toastClearTimer) clearTimeout(toastClearTimer);
  toastClearTimer = setTimeout(() => {
    if (!toastRoot.querySelector('.toast.is-visible')) toastRoot.innerHTML = '';
    toastClearTimer = null;
  }, 220);
}

function localDate() {
  const today = new Date();
  return `${today.getFullYear()}-${String(today.getMonth() + 1).padStart(2, '0')}-${String(today.getDate()).padStart(2, '0')}`;
}

// Arrastrar para ordenar ítems y sublistas

function isDraggableRow(row) {
  return !(row.classList.contains('item-row') && row.classList.contains('is-done'));
}

// Selección por mantener presionado (escritorio). El click corto sigue
// abriendo la tarea; si ya hay selección, el click suma o quita.
function onLongPressStart(event) {
  if (event.button !== undefined && event.button !== 0) return;
  if (sheets.length) return;
  // En táctil manda el scroll: el gesto es solo para puntero fino.
  if (event.pointerType && event.pointerType !== 'mouse') return;
  const target = event.target instanceof Element ? event.target : null;
  if (!target) return;
  const row = target.closest('.task-row[data-task-id]');
  if (!row || row.classList.contains('is-dragging')) return;
  if (target.closest('.task-check, [data-drag-handle]')) return;
  cancelLongPress();
  longPressFired = false;
  longPress = {
    id: row.dataset.taskId,
    pointerId: event.pointerId,
    x: event.clientX,
    y: event.clientY,
    row,
    timer: setTimeout(() => {
      longPress = null;
      if (!row.isConnected) return;
      longPressFired = true;
      suppressClick = true;
      row.classList.remove('is-pressing');
      toggleTaskSelection(row.dataset.taskId);
      render({ preserveScroll: true });
    }, LONG_PRESS_MS),
  };
  row.classList.add('is-pressing');
}

function onLongPressMove(event) {
  if (!longPress) return;
  if (event.pointerId !== longPress.pointerId) return;
  if (Math.hypot(event.clientX - longPress.x, event.clientY - longPress.y) > 8) {
    cancelLongPress();
  }
}

function onLongPressEnd(event) {
  if (longPress && event && event.pointerId !== undefined && event.pointerId !== longPress.pointerId) {
    return;
  }
  cancelLongPress();
  if (!longPressFired) return;
  longPressFired = false;
  // El click llega justo después de soltar; si no llega, no dejamos el
  // bloqueo activo para siempre.
  setTimeout(() => {
    suppressClick = false;
  }, 400);
}

function cancelLongPress() {
  if (!longPress) return;
  clearTimeout(longPress.timer);
  longPress.row.classList.remove('is-pressing');
  longPress = null;
}

function onDragStart(event) {
  if (event.button !== undefined && event.button !== 0) return;
  const handle = event.target.closest('[data-drag-handle]');
  if (!handle) return;

  // Arrastrar una tarea la mueve a otro proyecto o subproyecto.
  const taskRow = handle.closest('.task-row[data-task-id]');
  if (taskRow) {
    event.preventDefault();
    const rect = taskRow.getBoundingClientRect();
    dragState = {
      kind: 'task',
      pointerId: event.pointerId,
      row: taskRow,
      taskId: taskRow.dataset.taskId,
      sourceProjectId: taskRow.dataset.projectId || null,
      startY: event.clientY,
      lastY: event.clientY,
      startX: event.clientX,
      lastX: event.clientX,
      offsetY: event.clientY - rect.top,
      dropProjectId: null,
      dropElement: null,
    };
    taskRow.classList.add('is-dragging');
    taskRow.style.setProperty('--drag-y', '0px');
    suppressClick = true;
    if (handle.setPointerCapture) {
      try {
        handle.setPointerCapture(event.pointerId);
      } catch {
        // Sin captura igual funciona con los listeners del documento.
      }
    }
    startDragAutoScroll();
    return;
  }

  const row = handle.closest('[data-reorder-id]');
  if (!row || !isDraggableRow(row)) return;
  const container = row.closest('[data-reorder-list], .sublist-children');
  if (!container) return;
  const rows = directReorderRows(container);
  const pendingRows = rows.filter(isDraggableRow);
  const index = pendingRows.indexOf(row);
  if (index < 0) return;
  const ownerId =
    container.dataset.reorderList || container.previousElementSibling?.dataset.reorderId || null;
  if (!ownerId) return;
  event.preventDefault();
  const rect = row.getBoundingClientRect();
  dragState = {
    kind: 'reorder',
    pointerId: event.pointerId,
    row,
    container,
    rows,
    pendingRows,
    index,
    ownerId,
    startY: event.clientY,
    lastY: event.clientY,
    startX: event.clientX,
    lastX: event.clientX,
    offsetY: event.clientY - rect.top,
    target: index,
    rowKind: row.classList.contains('item-row') ? 'item' : 'list',
    dropListId: null,
    dropElement: null,
  };
  row.classList.add('is-dragging');
  row.style.setProperty('--drag-y', '0px');
  suppressClick = true;
  if (handle.setPointerCapture) {
    try {
      handle.setPointerCapture(event.pointerId);
    } catch {
      // Sin captura igual funciona con los listeners del documento.
    }
  }
  startDragAutoScroll();
}

function onDragMove(event) {
  if (!dragState) return;
  if (event) {
    if (event.pointerId !== dragState.pointerId) return;
    event.preventDefault();
    dragState.lastY = event.clientY;
    dragState.lastX = event.clientX;
  }
  updateDragTarget();
}

function updateDragTarget() {
  if (!dragState) return;
  const y = dragState.lastY;
  const dy = y - dragState.startY;
  dragState.row.style.setProperty('--drag-y', `${dy}px`);
  if (dragState.kind === 'task') {
    updateTaskDropTarget();
    return;
  }
  const others = dragState.pendingRows.filter((row) => row !== dragState.row);
  let target = 0;
  others.forEach((row) => {
    const rect = row.getBoundingClientRect();
    if (y > rect.top + rect.height / 2) target += 1;
  });
  dragState.target = Math.max(0, Math.min(others.length, target));
  updateListDropTarget();
}

// Al arrastrar un ítem, las sublistas son destinos: soltarlo sobre una fila
// de sublista (o sobre sus hijos) lo mete ahí. Soltar sobre un ítem de otra
// lista lo devuelve a esa lista. La lista que ya lo contiene solo reordena.
function updateListDropTarget() {
  if (!dragState || dragState.kind !== 'reorder') return;
  if (dragState.rowKind !== 'item') return;
  const x = dragState.lastX;
  const y = dragState.lastY;
  const stack =
    typeof document.elementsFromPoint === 'function'
      ? document.elementsFromPoint(x, y)
      : [document.elementFromPoint(x, y)].filter(Boolean);
  let element = null;
  let listId = null;
  for (const candidate of stack) {
    if (!(candidate instanceof Element)) continue;
    if (dragState.row.contains(candidate)) continue;
    // Una sublista entera (fila e hijos) recibe el ítem.
    const block = candidate.closest('[data-drop-list]');
    if (block) {
      element = block;
      listId = block.dataset.dropList || null;
      break;
    }
    // Un ítem de otra lista apunta a la lista que lo contiene.
    const row = candidate.closest('.item-row[data-reorder-id]');
    if (row) {
      const container = row.closest('[data-reorder-list], .sublist-children');
      const owner =
        container?.dataset.reorderList ||
        container?.previousElementSibling?.dataset.reorderId ||
        null;
      if (owner) {
        element = row;
        listId = owner;
        break;
      }
    }
    // El espacio libre bajo los ítems de la lista raíz también es destino.
    const container = candidate.closest('[data-reorder-list]');
    if (container?.dataset.reorderList) {
      element = container;
      listId = container.dataset.reorderList;
      break;
    }
  }
  if (dragState.dropElement && dragState.dropElement !== element) {
    dragState.dropElement.classList.remove('is-drop-target');
  }
  if (element && listId && listId !== dragState.ownerId) {
    dragState.dropElement = element;
    dragState.dropListId = listId;
    element.classList.add('is-drop-target');
    return;
  }
  dragState.dropElement = null;
  dragState.dropListId = null;
}

function updateTaskDropTarget() {
  if (!dragState || dragState.kind !== 'task') return;
  const x = dragState.lastX;
  const y = dragState.lastY;
  const stack =
    typeof document.elementsFromPoint === 'function'
      ? document.elementsFromPoint(x, y)
      : [document.elementFromPoint(x, y)].filter(Boolean);
  let element = null;
  for (const candidate of stack) {
    if (!(candidate instanceof Element)) continue;
    if (dragState.row.contains(candidate)) continue;
    const drop = candidate.closest('[data-drop-project]');
    if (drop) {
      element = drop;
      break;
    }
  }
  if (dragState.dropElement && dragState.dropElement !== element) {
    dragState.dropElement.classList.remove('is-drop-target');
  }
  const projectId = element?.dataset.dropProject || null;
  if (element && projectId && projectId !== dragState.sourceProjectId) {
    dragState.dropElement = element;
    dragState.dropProjectId = projectId;
    element.classList.add('is-drop-target');
  } else {
    dragState.dropElement = null;
    dragState.dropProjectId = null;
  }
}

// Si el dedo se acerca al borde de la pantalla, la página se desplaza sola para
// poder soltar la fila donde uno quiere sin tener que soltarla antes.
function startDragAutoScroll() {
  if (dragScrollFrame) cancelAnimationFrame(dragScrollFrame);
  const step = () => {
    if (!dragState) {
      dragScrollFrame = null;
      return;
    }
    const y = dragState.lastY;
    const zone = 96;
    const max = 16;
    const height = window.innerHeight;
    let delta = 0;
    if (y < zone) {
      delta = -max * Math.pow((zone - y) / zone, 2);
    } else if (y > height - zone) {
      delta = max * Math.pow((y - (height - zone)) / zone, 2);
    }
    if (delta !== 0) {
      window.scrollBy(0, delta);
      updateDragTarget();
    }
    dragScrollFrame = requestAnimationFrame(step);
  };
  dragScrollFrame = requestAnimationFrame(step);
}

function stopDragAutoScroll() {
  if (dragScrollFrame) cancelAnimationFrame(dragScrollFrame);
  dragScrollFrame = null;
}

function onDragEnd(event) {
  if (!dragState || (event && event.pointerId !== dragState.pointerId)) return;
  const state = dragState;
  dragState = null;
  stopDragAutoScroll();
  state.row.classList.remove('is-dragging');
  state.row.style.removeProperty('--drag-y');
  if (state.dropElement) state.dropElement.classList.remove('is-drop-target');
  setTimeout(() => {
    suppressClick = false;
  }, 0);
  if (state.kind === 'task') {
    if (state.dropProjectId && state.dropProjectId !== state.sourceProjectId) {
      moveTaskToProject(state.taskId, state.dropProjectId);
    }
    return;
  }
  if (state.dropListId) {
    moveItemToSublist(state.row.dataset.reorderId, state.dropListId);
    return;
  }
  reorderListRows(state.ownerId, state.row.dataset.reorderId, state.target);
}

function onDragCancel() {
  if (!dragState) return;
  stopDragAutoScroll();
  dragState.row.classList.remove('is-dragging');
  dragState.row.style.removeProperty('--drag-y');
  if (dragState.dropElement) dragState.dropElement.classList.remove('is-drop-target');
  dragState = null;
  setTimeout(() => {
    suppressClick = false;
  }, 0);
}

function moveTaskToProject(taskId, projectId) {
  const task = findTask(taskId);
  const project = findProject(projectId);
  if (!task || !project) return;
  const previousProjectId = task.projectId;
  if (previousProjectId === projectId) return;
  task.projectId = projectId;
  task.updatedAt = nowIso();
  // La tarea movida tiene que quedar visible en la tarjeta del proyecto destino.
  let node = project;
  while (node) {
    ui.expandedProjects.add(node.id);
    node = node.parentId ? findProject(node.parentId) : null;
  }
  persist();
  render({ preserveScroll: true });
  showToast(`Tarea movida a «${project.title}».`, {
    actionLabel: 'Deshacer',
    onAction: () => {
      const moved = findTask(taskId);
      if (!moved) return;
      moved.projectId = previousProjectId;
      moved.updatedAt = nowIso();
      persist();
      render({ preserveScroll: true });
      showToast('Tarea devuelta.');
    },
  });
}

function directReorderRows(container) {
  const rows = [];
  for (const child of container.children) {
    if (child.matches('[data-reorder-id]')) {
      rows.push(child);
    } else if (child.classList.contains('sublist-block')) {
      const row = child.querySelector('[data-reorder-id]');
      if (row) rows.push(row);
    }
  }
  return rows;
}

function reorderListRows(ownerId, movingId, targetIndex) {
  const owner = findList(ownerId);
  if (!owner) return;
  const rows = [];
  data.lists
    .filter((list) => list.parentId === ownerId)
    .forEach((list) => rows.push({ kind: 'list', id: list.id, position: list.position ?? 0, list }));
  (owner.items || []).forEach((item) =>
    rows.push({ kind: 'item', id: item.id, position: item.position ?? 0, item }),
  );
  rows.sort((a, b) => {
    if (a.position !== b.position) return a.position - b.position;
    if (a.kind !== b.kind) return a.kind === 'item' ? -1 : 1;
    return a.id < b.id ? -1 : a.id > b.id ? 1 : 0;
  });

  // Solo se reordenan los hijos arrastrables (pendientes y sublistas). Los
  // ítems hechos conservan su lugar: se permutan los pendientes alrededor.
  const draggable = rows.filter((row) => row.kind !== 'item' || !row.item.done);
  const current = draggable.findIndex((row) => row.id === movingId);
  if (current < 0) return;
  const [moved] = draggable.splice(current, 1);
  draggable.splice(Math.max(0, Math.min(draggable.length, targetIndex)), 0, moved);
  const order = draggable.map((row) => row.id);
  const mergedIds = mergeReorder(
    rows.map((row) => row.id),
    order,
    order,
  );
  const byId = new Map(rows.map((row) => [row.id, row]));
  const merged = mergedIds.map((id) => byId.get(id)).filter(Boolean);

  const timestamp = nowIso();
  merged.forEach((row, index) => {
    if (row.kind === 'item') row.item.position = index;
    else {
      row.list.position = index;
      row.list.updatedAt = timestamp;
    }
  });
  owner.updatedAt = timestamp;
  persist();
  render({ preserveScroll: true });
}

// Arrastrar un ítem sobre una sublista lo mueve ahí. El ítem queda al final
// de la lista destino y el toast permite deshacer el movimiento.
function moveItemToSublist(itemId, targetListId) {
  const target = findList(targetListId);
  if (!target) return;
  const result = moveItemBetweenLists(data.lists, itemId, targetListId);
  if (!result) return;
  const timestamp = nowIso();
  const source = findList(result.sourceId);
  if (source) source.updatedAt = timestamp;
  target.updatedAt = timestamp;
  revealList(target);
  persist();
  render({ preserveScroll: true });
  showToast(`Ítem movido a «${target.title}».`, {
    actionLabel: 'Deshacer',
    onAction: () => {
      const destination = findList(result.targetId);
      const origin = findList(result.sourceId);
      if (!destination || !origin) return;
      const items = destination.items || [];
      const index = items.findIndex((item) => item.id === result.item.id);
      if (index < 0) return;
      items.splice(index, 1);
      result.item.position = result.previousPosition;
      (origin.items || (origin.items = [])).push(result.item);
      origin.updatedAt = nowIso();
      destination.updatedAt = nowIso();
      persist();
      render({ preserveScroll: true });
      showToast('Ítem devuelto.');
    },
  });
}

// Abre la lista destino y sus padres para que el ítem movido se vea al instante.
function revealList(list) {
  const visited = new Set();
  let node = list;
  while (node && !visited.has(node.id)) {
    visited.add(node.id);
    ui.expandedLists.add(node.id);
    ui.collapsedLists.delete(node.id);
    node = node.parentId ? findList(node.parentId) : null;
  }
}

boot();
