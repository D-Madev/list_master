// Búsqueda global del escritorio. Devuelve proyectos, tareas, listas e ítems
// con el camino completo para que el resultado se lea como una ruta:
// "Proyecto › Casa › Tarea › Comprar foco".

import { escapeHtml } from './icons.js';

const KIND_ORDER = { project: 0, list: 1, task: 2, item: 3 };
const MARKS = /[\u0300-\u036f]/g;

/** Minúsculas y sin acentos, conservando un mapa al texto original. */
function foldWithMap(text) {
  const source = String(text ?? '');
  const chars = [];
  const map = [];
  for (let index = 0; index < source.length; index += 1) {
    const code = source.charCodeAt(index);
    // El camino rápido ASCII evita normalizar y limpiar acentos en cada letra.
    const chunk =
      code < 128
        ? code >= 65 && code <= 90
          ? String.fromCharCode(code + 32)
          : source[index]
        : source[index].normalize('NFD').replace(MARKS, '').toLowerCase();
    for (let part = 0; part < chunk.length; part += 1) {
      chars.push(chunk[part]);
      map.push(index);
    }
  }
  return { folded: chars.join(''), map };
}

export function foldText(text) {
  return foldWithMap(text).folded;
}

function startsWord(title, needle) {
  let index = title.indexOf(needle);
  while (index >= 0) {
    if (index === 0) return true;
    const previous = title[index - 1];
    if (previous === ' ' || previous === '-' || previous === '_' || previous === '/') {
      return true;
    }
    index = title.indexOf(needle, index + 1);
  }
  return false;
}

/** 0 = exacto, 1 = empieza igual, 2 = empieza una palabra, 3 = aparece. */
function scoreFolded(title, needle) {
  if (!needle) return Infinity;
  if (title === needle) return 0;
  if (title.startsWith(needle)) return 1;
  if (startsWord(title, needle)) return 2;
  if (title.includes(needle)) return 3;
  return Infinity;
}

export function searchScore(text, query) {
  return scoreFolded(foldText(text).trim(), foldText(query).trim());
}

/** Marca las coincidencias sin romper mayúsculas ni acentos. */
export function highlightHtml(text, query) {
  const source = String(text ?? '');
  const needle = foldText(query).trim();
  if (!needle) return escapeHtml(source);
  const { folded, map } = foldWithMap(source);
  const ranges = [];
  let from = 0;
  while (from <= folded.length) {
    const at = folded.indexOf(needle, from);
    if (at < 0) break;
    const start = map[at];
    const end = map[at + needle.length - 1] + 1;
    if (end > start) ranges.push([start, end]);
    from = at + needle.length;
  }
  if (!ranges.length) return escapeHtml(source);
  let html = '';
  let cursor = 0;
  for (const [start, end] of ranges) {
    if (start < cursor) continue;
    html += escapeHtml(source.slice(cursor, start));
    html += `<mark>${escapeHtml(source.slice(start, end))}</mark>`;
    cursor = end;
  }
  html += escapeHtml(source.slice(cursor));
  return html;
}

function ancestorsOf(item, index) {
  const chain = [];
  const seen = new Set([item.id]);
  let current = index.get(item.parentId);
  while (current && !seen.has(current.id)) {
    chain.unshift(current);
    seen.add(current.id);
    current = index.get(current.parentId);
  }
  return chain;
}

function projectSegments(project, projectIndex, { value = true } = {}) {
  const segments = [{ label: 'Proyecto' }];
  for (const ancestor of ancestorsOf(project, projectIndex)) {
    segments.push({ text: ancestor.title });
  }
  segments.push({ text: project.title, value });
  return segments;
}

function listSegments(list, listIndex, { value = true } = {}) {
  const segments = [{ label: 'Lista' }];
  for (const ancestor of ancestorsOf(list, listIndex)) {
    segments.push({ text: ancestor.title });
  }
  segments.push({ text: list.title, value });
  return segments;
}

function buildEntries(data) {
  const projects = Array.isArray(data?.projects) ? data.projects : [];
  const tasks = Array.isArray(data?.tasks) ? data.tasks : [];
  const lists = Array.isArray(data?.lists) ? data.lists : [];
  const projectIndex = new Map(projects.map((project) => [project.id, project]));
  const listIndex = new Map(lists.map((list) => [list.id, list]));
  const entries = [];

  for (const project of projects) {
    entries.push({
      kind: 'project',
      id: project.id,
      parentId: null,
      title: project.title,
      foldedTitle: foldText(project.title).trim(),
      segments: projectSegments(project, projectIndex),
    });
  }

  for (const list of lists) {
    entries.push({
      kind: 'list',
      id: list.id,
      parentId: null,
      title: list.title,
      foldedTitle: foldText(list.title).trim(),
      segments: listSegments(list, listIndex),
    });
  }

  for (const task of tasks) {
    const project = projectIndex.get(task.projectId);
    if (!project) continue;
    entries.push({
      kind: 'task',
      id: task.id,
      parentId: project.id,
      title: task.title,
      foldedTitle: foldText(task.title).trim(),
      segments: [
        ...projectSegments(project, projectIndex, { value: false }),
        { label: 'Tarea' },
        { text: task.title, value: true },
      ],
    });
  }

  for (const list of lists) {
    for (const item of list.items || []) {
      entries.push({
        kind: 'item',
        id: item.id,
        parentId: list.id,
        title: item.title,
        foldedTitle: foldText(item.title).trim(),
        segments: [
          ...listSegments(list, listIndex, { value: false }),
          { label: 'Ítem' },
          { text: item.title, value: true },
        ],
      });
    }
  }

  return entries;
}

/**
 * Índice armado una sola vez por versión de los datos. Al escribir sólo se
 * recorre y se puntúa; títulos, caminos y normalización ya están listos.
 */
export function createSearchIndex(data, { limit = 12 } = {}) {
  const entries = buildEntries(data);

  return {
    search(query, { limit: queryLimit = limit } = {}) {
      const needle = foldText(query).trim();
      if (!needle) return [];
      const matches = [];
      for (const entry of entries) {
        const score = scoreFolded(entry.foldedTitle, needle);
        if (score !== Infinity) matches.push({ entry, score });
      }
      matches.sort(
        (a, b) =>
          a.score - b.score ||
          KIND_ORDER[a.entry.kind] - KIND_ORDER[b.entry.kind] ||
          (a.entry.foldedTitle < b.entry.foldedTitle
            ? -1
            : a.entry.foldedTitle > b.entry.foldedTitle
              ? 1
              : 0),
      );
      return matches.slice(0, queryLimit).map(({ entry, score }) => ({
        kind: entry.kind,
        id: entry.id,
        parentId: entry.parentId,
        title: entry.title,
        score,
        segments: entry.segments,
      }));
    },
  };
}

/**
 * Mantiene la API simple para tests y llamadas sueltas; la UI reutiliza el
 * índice para no recalcular todo en cada tecla.
 */
export function buildSearchResults(data, query, { limit = 12 } = {}) {
  return createSearchIndex(data, { limit }).search(query, { limit });
}
