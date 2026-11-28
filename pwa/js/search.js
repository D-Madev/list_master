// Búsqueda global del escritorio. Devuelve proyectos, tareas, listas e ítems
// con el camino completo para que el resultado se lea como una ruta:
// "Proyecto › Casa › Tarea › Comprar foco".

import { escapeHtml } from './icons.js';

const KIND_ORDER = { project: 0, list: 1, task: 2, item: 3 };

/** Minúsculas y sin acentos, conservando un mapa al texto original. */
function foldWithMap(text) {
  const source = String(text ?? '');
  let folded = '';
  const map = [];
  for (let index = 0; index < source.length; index += 1) {
    const chunk = source[index]
      .normalize('NFD')
      .replace(/[\u0300-\u036f]/g, '')
      .toLowerCase();
    for (let part = 0; part < chunk.length; part += 1) {
      folded += chunk[part];
      map.push(index);
    }
  }
  return { folded, map };
}

export function foldText(text) {
  return foldWithMap(text).folded;
}

/** 0 = exacto, 1 = empieza igual, 2 = empieza una palabra, 3 = aparece. */
export function searchScore(text, query) {
  const title = foldText(text).trim();
  const needle = foldText(query).trim();
  if (!needle) return Infinity;
  if (title === needle) return 0;
  if (title.startsWith(needle)) return 1;
  if (title.split(/[\s\-_/]+/).some((word) => word.startsWith(needle))) return 2;
  if (title.includes(needle)) return 3;
  return Infinity;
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

/**
 * Arma los resultados ordenados por coincidencia. El límite es sólo visual:
 * el buscador vuelve a calcular cuando se sigue escribiendo.
 */
export function buildSearchResults(data, query, { limit = 12 } = {}) {
  const needle = String(query ?? '').trim();
  if (!needle) return [];
  const projects = Array.isArray(data?.projects) ? data.projects : [];
  const tasks = Array.isArray(data?.tasks) ? data.tasks : [];
  const lists = Array.isArray(data?.lists) ? data.lists : [];
  const projectIndex = new Map(projects.map((project) => [project.id, project]));
  const listIndex = new Map(lists.map((list) => [list.id, list]));
  const results = [];

  for (const project of projects) {
    const score = searchScore(project.title, needle);
    if (score === Infinity) continue;
    results.push({
      kind: 'project',
      id: project.id,
      parentId: null,
      title: project.title,
      score,
      segments: projectSegments(project, projectIndex),
    });
  }

  for (const list of lists) {
    const score = searchScore(list.title, needle);
    if (score === Infinity) continue;
    results.push({
      kind: 'list',
      id: list.id,
      parentId: null,
      title: list.title,
      score,
      segments: listSegments(list, listIndex),
    });
  }

  for (const task of tasks) {
    const score = searchScore(task.title, needle);
    if (score === Infinity) continue;
    const project = projectIndex.get(task.projectId);
    if (!project) continue;
    results.push({
      kind: 'task',
      id: task.id,
      parentId: project.id,
      title: task.title,
      score,
      segments: [
        ...projectSegments(project, projectIndex, { value: false }),
        { label: 'Tarea' },
        { text: task.title, value: true },
      ],
    });
  }

  for (const list of lists) {
    for (const item of list.items || []) {
      const score = searchScore(item.title, needle);
      if (score === Infinity) continue;
      results.push({
        kind: 'item',
        id: item.id,
        parentId: list.id,
        title: item.title,
        score,
        segments: [
          ...listSegments(list, listIndex, { value: false }),
          { label: 'Ítem' },
          { text: item.title, value: true },
        ],
      });
    }
  }

  results.sort(
    (a, b) =>
      a.score - b.score ||
      KIND_ORDER[a.kind] - KIND_ORDER[b.kind] ||
      a.title.localeCompare(b.title, 'es', { sensitivity: 'base' }),
  );
  return results.slice(0, limit);
}
