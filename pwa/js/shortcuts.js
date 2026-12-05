// Atajos de teclado de la versión de escritorio. Las combinaciones se guardan
// como texto ("Alt+N", "Mod+K") para poder mostrarlas y editarlas desde Ajustes.

export const SHORTCUT_ACTIONS = [
  { id: 'search', label: 'Buscar', group: 'Navegación', fallback: 'Mod+K' },
  { id: 'nav.pending', label: 'Ir a Pendientes', group: 'Navegación', fallback: 'Alt+1' },
  { id: 'nav.projects', label: 'Ir a Proyectos', group: 'Navegación', fallback: 'Alt+2' },
  { id: 'nav.lists', label: 'Ir a Listas', group: 'Navegación', fallback: 'Alt+3' },
  { id: 'nav.settings', label: 'Ir a Ajustes', group: 'Navegación', fallback: 'Alt+4' },
  { id: 'back', label: 'Volver a la lista anterior', group: 'Navegación', fallback: 'Alt+ArrowLeft' },
  { id: 'new.project', label: 'Nuevo proyecto', group: 'Crear', fallback: 'Alt+N' },
  { id: 'new.subproject', label: 'Nuevo subproyecto', group: 'Crear', fallback: 'Alt+P' },
  { id: 'new.task', label: 'Nueva tarea', group: 'Crear', fallback: 'Alt+T' },
  { id: 'new.list', label: 'Nueva lista', group: 'Crear', fallback: 'Alt+Shift+N' },
  { id: 'new.sublist', label: 'Nueva sublista', group: 'Crear', fallback: 'Alt+L' },
  { id: 'save.task', label: 'Guardar tarea', group: 'Formularios', fallback: 'Mod+Enter' },
  { id: 'edit', label: 'Editar lo abierto', group: 'Edición', fallback: 'F2' },
  { id: 'expand.all', label: 'Expandir todo', group: 'Vista', fallback: 'Alt+E' },
  { id: 'collapse.all', label: 'Colapsar todo', group: 'Vista', fallback: 'Alt+C' },
  { id: 'select.copy', label: 'Copiar tareas seleccionadas', group: 'Selección', fallback: 'Mod+C' },
  { id: 'select.cut', label: 'Cortar tareas seleccionadas', group: 'Selección', fallback: 'Mod+X' },
  { id: 'select.paste', label: 'Pegar tareas', group: 'Selección', fallback: 'Mod+V' },
];

const MODIFIERS = new Set(['Mod', 'Ctrl', 'Meta', 'Alt', 'Shift']);
const KEY_ALIASES = {
  control: 'Ctrl',
  ctrl: 'Ctrl',
  cmd: 'Meta',
  command: 'Meta',
  meta: 'Meta',
  option: 'Alt',
  alt: 'Alt',
  shift: 'Shift',
  arrowleft: 'ArrowLeft',
  arrowright: 'ArrowRight',
  arrowup: 'ArrowUp',
  arrowdown: 'ArrowDown',
  escape: 'Escape',
  esc: 'Escape',
  enter: 'Enter',
  tab: 'Tab',
  space: 'Space',
  backspace: 'Backspace',
  delete: 'Delete',
  home: 'Home',
  end: 'End',
  pageup: 'PageUp',
  pagedown: 'PageDown',
};

export const DEFAULT_SHORTCUTS = Object.fromEntries(
  SHORTCUT_ACTIONS.map((action) => [action.id, action.fallback]),
);

export function shortcutLabel(actionId) {
  return SHORTCUT_ACTIONS.find((action) => action.id === actionId)?.label || actionId;
}

export function normalizeShortcuts(raw) {
  const source = raw && typeof raw === 'object' ? raw : {};
  const result = {};
  for (const action of SHORTCUT_ACTIONS) {
    const value = source[action.id];
    result[action.id] = typeof value === 'string' ? value : action.fallback;
  }
  return result;
}

export function normalizeKey(key) {
  if (!key) return '';
  if (key === ' ') return 'Space';
  const alias = KEY_ALIASES[String(key).toLowerCase()];
  if (alias) return alias;
  if (String(key).length === 1) return String(key).toUpperCase();
  return key;
}

/** Convierte un evento de teclado en la combinación que se guarda en Ajustes. */
export function comboFromEvent(event) {
  const key = normalizeKey(event.key);
  if (!key || MODIFIERS.has(key)) return '';
  const parts = [];
  if (event.ctrlKey) parts.push('Ctrl');
  if (event.metaKey) parts.push('Meta');
  if (event.altKey) parts.push('Alt');
  if (event.shiftKey) parts.push('Shift');
  parts.push(key);
  return parts.join('+');
}

export function comboIsValid(combo) {
  if (!combo) return false;
  const parts = String(combo).split('+').filter(Boolean);
  if (!parts.length) return false;
  const key = parts[parts.length - 1];
  const hasModifier = parts.slice(0, -1).some((part) => MODIFIERS.has(part));
  if (hasModifier) return true;
  return /^F\d{1,2}$/.test(key) || ['Escape', 'Delete', 'Backspace'].includes(key);
}

function parseCombo(combo) {
  const parts = String(combo || '').split('+').filter(Boolean);
  const key = parts.pop() || '';
  return {
    key: normalizeKey(key),
    mod: parts.includes('Mod'),
    ctrl: parts.includes('Ctrl'),
    meta: parts.includes('Meta'),
    alt: parts.includes('Alt'),
    shift: parts.includes('Shift'),
  };
}

/** Compara el evento con una combinación guardada. "Mod" es Ctrl o ⌘. */
export function eventMatchesCombo(event, combo) {
  if (!combo) return false;
  const expected = parseCombo(combo);
  if (normalizeKey(event.key) !== expected.key) return false;
  const ctrl = Boolean(event.ctrlKey);
  const meta = Boolean(event.metaKey);
  if (expected.mod) {
    if (!ctrl && !meta) return false;
  } else if (ctrl !== expected.ctrl || meta !== expected.meta) {
    return false;
  }
  return Boolean(event.altKey) === expected.alt && Boolean(event.shiftKey) === expected.shift;
}

export function shortcutFor(shortcuts, actionId) {
  return shortcuts?.[actionId] || '';
}

export function findShortcutAction(shortcuts, event) {
  for (const action of SHORTCUT_ACTIONS) {
    if (eventMatchesCombo(event, shortcuts?.[action.id])) return action.id;
  }
  return null;
}

/** Al asignar un atajo se libera el que lo tuviera, para no tener dos iguales. */
export function assignShortcut(shortcuts, actionId, combo) {
  const next = { ...shortcuts };
  for (const action of SHORTCUT_ACTIONS) {
    if (action.id !== actionId && next[action.id] === combo) next[action.id] = '';
  }
  next[actionId] = combo || '';
  return next;
}

export function formatCombo(combo, platform = 'other') {
  if (!combo) return 'Sin atajo';
  const mac = platform === 'mac';
  const pretty = {
    ArrowLeft: '←',
    ArrowRight: '→',
    ArrowUp: '↑',
    ArrowDown: '↓',
    Escape: 'Esc',
    Space: 'Espacio',
    Delete: 'Supr',
    Backspace: 'Retroceso',
    Enter: 'Enter',
    Tab: 'Tab',
  };
  return combo
    .split('+')
    .filter(Boolean)
    .map((part) => {
      if (part === 'Mod') return mac ? '⌘' : 'Ctrl';
      if (part === 'Ctrl') return mac ? '⌃' : 'Ctrl';
      if (part === 'Meta') return mac ? '⌘' : 'Meta';
      if (part === 'Alt') return mac ? '⌥' : 'Alt';
      if (part === 'Shift') return mac ? '⇧' : 'Shift';
      return pretty[part] || part;
    })
    .join(mac ? '' : ' + ');
}

export function isMacPlatform() {
  if (typeof navigator === 'undefined') return false;
  return /Mac|iPhone|iPad|iPod/.test(navigator.platform || navigator.userAgent || '');
}
