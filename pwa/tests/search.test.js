import assert from 'node:assert/strict';
import test from 'node:test';

import {
  buildSearchResults,
  createSearchIndex,
  foldText,
  highlightHtml,
  searchScore,
} from '../js/search.js';

const AT = '2026-01-01T10:00:00.000Z';

function project(id, overrides = {}) {
  return {
    id,
    title: id,
    status: 'Activo',
    parentId: null,
    priority: null,
    icon: null,
    createdAt: AT,
    updatedAt: AT,
    ...overrides,
  };
}

function task(id, projectId, overrides = {}) {
  return {
    id,
    title: id,
    done: false,
    projectId,
    dueDate: null,
    description: '',
    priority: null,
    location: '',
    createdAt: AT,
    updatedAt: AT,
    ...overrides,
  };
}

function list(id, overrides = {}) {
  return {
    id,
    title: id,
    parentId: null,
    projectId: null,
    items: [],
    createdAt: AT,
    updatedAt: AT,
    ...overrides,
  };
}

function item(id, title) {
  return { id, title, done: false, position: 0 };
}

test('foldText ignora mayúsculas y acentos', () => {
  assert.equal(foldText('Café MOLIDO'), 'cafe molido');
  assert.equal(foldText('Ñandú'), 'nandu');
});

test('searchScore prioriza coincidencia exacta y al inicio', () => {
  assert.equal(searchScore('Casa', 'casa'), 0);
  assert.equal(searchScore('Casa de campo', 'casa'), 1);
  assert.equal(searchScore('Mi Casa', 'casa'), 2);
  assert.equal(searchScore('La casa azul', 'casa'), 2);
  assert.equal(searchScore('Anticasa', 'casa'), 3);
  assert.equal(searchScore('Trabajo', 'casa'), Infinity);
});

test('highlightHtml marca sin perder mayúsculas ni acentos', () => {
  assert.equal(highlightHtml('Café molido', 'cafe'), '<mark>Café</mark> molido');
  assert.equal(
    highlightHtml('Comprar café', 'CAFÉ'),
    'Comprar <mark>café</mark>',
  );
  assert.equal(highlightHtml('Sin coincidencia', 'zzz'), 'Sin coincidencia');
});

test('highlightHtml escapa el texto y las coincidencias', () => {
  assert.equal(
    highlightHtml('<b>Casa</b>', 'casa'),
    '&lt;b&gt;<mark>Casa</mark>&lt;/b&gt;',
  );
});

test('buildSearchResults devuelve el camino de proyectos y tareas', () => {
  const data = {
    projects: [
      project('casa', { title: 'Casa' }),
      project('cocina', { title: 'Cocina', parentId: 'casa' }),
    ],
    tasks: [
      task('foco', 'cocina', { title: 'Comprar foco' }),
      task('otra', 'casa', { title: 'Pintar la pared' }),
    ],
    lists: [],
  };

  const results = buildSearchResults(data, 'comprar');
  assert.equal(results.length, 1);
  assert.equal(results[0].kind, 'task');
  assert.equal(results[0].parentId, 'cocina');
  assert.deepEqual(
    results[0].segments.map((segment) => segment.label ?? segment.text),
    ['Proyecto', 'Casa', 'Cocina', 'Tarea', 'Comprar foco'],
  );
});

test('buildSearchResults incluye listas e ítems con su ruta', () => {
  const data = {
    projects: [],
    tasks: [],
    lists: [
      list('compras', {
        title: 'Compras',
        items: [item('harina', 'Harina')],
      }),
      list('super', {
        title: 'Supermercado',
        parentId: 'compras',
        items: [item('leche', 'Leche')],
      }),
    ],
  };

  const results = buildSearchResults(data, 'leche');
  assert.equal(results.length, 1);
  assert.equal(results[0].kind, 'item');
  assert.equal(results[0].parentId, 'super');
  assert.deepEqual(
    results[0].segments.map((segment) => segment.label ?? segment.text),
    ['Lista', 'Compras', 'Supermercado', 'Ítem', 'Leche'],
  );
});

test('buildSearchResults ordena por tipo y no devuelve nada sin consulta', () => {
  const data = {
    projects: [project('p1', { title: 'Casa' })],
    tasks: [task('t1', 'p1', { title: 'Casa' })],
    lists: [list('l1', { title: 'Casa', items: [item('i1', 'Casa')] })],
  };

  const results = buildSearchResults(data, 'casa');
  assert.deepEqual(
    results.map((result) => result.kind),
    ['project', 'list', 'task', 'item'],
  );
  assert.deepEqual(buildSearchResults(data, '   '), []);
});

test('el índice reutilizable responde igual en consultas sucesivas', () => {
  const data = {
    projects: [project('p1', { title: 'Diseño Web' })],
    tasks: [task('t1', 'p1', { title: 'Revisar señal' })],
    lists: [list('l1', { title: 'Compras', items: [item('i1', 'Leche')] })],
  };
  const index = createSearchIndex(data);

  assert.equal(index.search('diseno')[0].kind, 'project');
  assert.equal(index.search('senal')[0].kind, 'task');
  assert.equal(index.search('leche')[0].kind, 'item');
  assert.deepEqual(index.search('   '), []);
});

test('buildSearchResults respeta el límite', () => {
  const data = {
    projects: Array.from({ length: 20 }, (_, index) =>
      project(`p${index}`, { title: `Casa ${index}` }),
    ),
    tasks: [],
    lists: [],
  };

  assert.equal(buildSearchResults(data, 'casa').length, 12);
  assert.equal(buildSearchResults(data, 'casa', { limit: 3 }).length, 3);
});
