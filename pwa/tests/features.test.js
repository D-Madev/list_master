import assert from 'node:assert/strict';
import test from 'node:test';

import { decodeBackup, encodeBackup } from '../js/backup.js';
import {
  TASK_STATES,
  clearMissingTaskDependencies,
  normalizeTaskState,
  taskBlocker,
  taskBlockerMessage,
  taskBlockedBy,
  taskStateMeta,
} from '../js/domain.js';
import { isSafeUrl, richTextHtml } from '../js/links.js';

const AT = '2026-01-01T10:00:00.000Z';

function task(id, overrides = {}) {
  return {
    id,
    title: `Tarea ${id}`,
    done: false,
    projectId: 'p1',
    dueDate: null,
    description: '',
    location: '',
    priority: null,
    state: 'pendiente',
    dependsOn: null,
    dependsOnProject: null,
    dependsOnList: null,
    createdAt: AT,
    updatedAt: AT,
    ...overrides,
  };
}

test('los estados de ejecución se normalizan y tienen metadatos', () => {
  assert.deepEqual(
    TASK_STATES.map((state) => state.value),
    ['pendiente', 'en_curso', 'en_pausa'],
  );
  assert.equal(normalizeTaskState('en_curso'), 'en_curso');
  assert.equal(normalizeTaskState('en_pausa'), 'en_pausa');
  assert.equal(normalizeTaskState('desconocido'), 'pendiente');
  assert.equal(normalizeTaskState(undefined), 'pendiente');
  assert.equal(taskStateMeta('en_pausa').label, 'En Pausa');
  assert.equal(taskStateMeta('otro').value, 'pendiente');
});

test('un proyecto bloquea salvo que esté Terminado', () => {
  const projects = [
    { id: 'p1', title: 'Casa', status: 'Activo' },
    { id: 'done', title: 'Viejo', status: 'Terminado' },
    { id: 'cancel', title: 'Cancelado', status: 'Cancelado' },
  ];
  const blocked = task('t1', { dependsOnProject: 'p1' });
  const blocker = taskBlocker(blocked, [], projects, []);
  assert.equal(blocker.kind, 'project');
  assert.equal(blocker.title, 'Casa');
  assert.match(taskBlockerMessage(blocker), /Terminado/);
  assert.equal(taskBlocker(task('t2', { dependsOnProject: 'done' }), [], projects, []), null);
  // Sólo Terminado habilita; Cancelado sigue bloqueando.
  assert.equal(taskBlocker(task('t3', { dependsOnProject: 'cancel' }), [], projects, []).kind, 'project');
  // Si el proyecto fue eliminado, la dependencia no bloquea.
  assert.equal(taskBlocker(task('t4', { dependsOnProject: 'missing' }), [], projects, []), null);
  // Una tarea hecha nunca se muestra bloqueada.
  assert.equal(taskBlocker(task('t5', { done: true, dependsOnProject: 'p1' }), [], projects, []), null);
});

test('una lista bloquea si está vacía o incompleta y se libera completa', () => {
  const lists = [
    {
      id: 'l1',
      title: 'Compras',
      parentId: null,
      items: [
        { id: 'i1', title: 'Pan', done: true },
        { id: 'i2', title: 'Leche', done: false },
      ],
    },
    {
      id: 'l2',
      title: 'Vacía',
      parentId: null,
      items: [],
    },
  ];
  const blocked = task('t1', { dependsOnList: 'l1' });
  const blocker = taskBlocker(blocked, [], [], lists);
  assert.equal(blocker.kind, 'list');
  assert.match(taskBlockerMessage(blocker), /completás todos/);
  assert.equal(taskBlocker(task('t2', { dependsOnList: 'l2' }), [], [], lists).kind, 'list');

  lists[0].items[1].done = true;
  assert.equal(taskBlocker(blocked, [], [], lists), null);
  // Lista eliminada: no bloquea.
  assert.equal(taskBlocker(task('t3', { dependsOnList: 'missing' }), [], [], lists), null);
});

test('las dependencias nuevas se limpian cuando el destino desaparece', () => {
  const tasks = [
    task('a', { dependsOn: 'b', dependsOnProject: 'p1', dependsOnList: 'l1' }),
    task('b'),
  ];
  const projects = [{ id: 'p1', title: 'Casa', status: 'Activo' }];
  const lists = [{ id: 'l1', title: 'Compras', items: [] }];
  clearMissingTaskDependencies(tasks, [], []);
  assert.equal(tasks[0].dependsOn, 'b');
  assert.equal(tasks[0].dependsOnProject, null);
  assert.equal(tasks[0].dependsOnList, null);
  tasks[0].dependsOnProject = 'p1';
  tasks[0].dependsOnList = 'l1';
  clearMissingTaskDependencies(tasks, projects, lists);
  assert.equal(tasks[0].dependsOnProject, 'p1');
  assert.equal(tasks[0].dependsOnList, 'l1');
  // Sin listas de proyectos/listas pasadas, esos campos no se tocan (compatibilidad).
  tasks[0].dependsOnProject = 'missing';
  clearMissingTaskDependencies(tasks);
  assert.equal(tasks[0].dependsOnProject, 'missing');
});

test('el texto enriquecido convierte links seguros en anclas azules y escapa el resto', () => {
  assert.equal(isSafeUrl('https://ejemplo.com/a'), true);
  assert.equal(isSafeUrl('http://ejemplo.com'), true);
  assert.equal(isSafeUrl('javascript:alert(1)'), false);
  assert.equal(isSafeUrl('data:text/html,hola'), false);

  const html = richTextHtml('Mirá [la guía](https://ejemplo.com/guia) o https://ejemplo.com. <b>x</b>');
  assert.match(html, /<a class="rich-link" href="https:\/\/ejemplo\.com\/guia" target="_blank" rel="noopener noreferrer">la guía<\/a>/);
  assert.match(html, /<a class="rich-link" href="https:\/\/ejemplo\.com" target="_blank" rel="noopener noreferrer">https:\/\/ejemplo\.com<\/a>\./);
  assert.match(html, /&lt;b&gt;x&lt;\/b&gt;/);
  assert.doesNotMatch(html, /<b>/);
});

test('los links con paréntesis y signos finales se recortan bien', () => {
  const wiki = richTextHtml('Ver https://es.wikipedia.org/wiki/Perro_(animal).');
  assert.match(wiki, /href="https:\/\/es\.wikipedia\.org\/wiki\/Perro_\(animal\)"/);
  assert.match(wiki, /<\/a>\.$/);

  const unsafe = richTextHtml('[malo](javascript:alert(1))');
  assert.doesNotMatch(unsafe, /<a /);
  assert.match(unsafe, /\[malo\]/);

  const labeled = richTextHtml('[sin url](http://)');
  assert.doesNotMatch(labeled, /href="http:\/\/"/);
});

test('backup conserva estado y dependencias nuevas y tolera archivos viejos', () => {
  const p1 = crypto.randomUUID();
  const l1 = crypto.randomUUID();
  const a = crypto.randomUUID();
  const b = crypto.randomUUID();
  const tasks = [
    task(a, { projectId: p1, state: 'en_curso', dependsOnProject: p1, dependsOnList: l1 }),
    task(b, { projectId: p1, dependsOn: a, state: 'en_pausa' }),
  ];
  const data = {
    projects: [
      { id: p1, title: 'Casa', status: 'Activo', parentId: null, priority: null, icon: null, cover: null, createdAt: AT, updatedAt: AT },
    ],
    tasks,
    lists: [
      {
        id: l1,
        title: 'Compras',
        projectId: null,
        parentId: null,
        position: 0,
        createdAt: AT,
        updatedAt: AT,
        items: [],
      },
    ],
  };
  const raw = JSON.parse(encodeBackup(data));
  const rawA = raw.tareas.find((entry) => entry.id === a);
  const rawB = raw.tareas.find((entry) => entry.id === b);
  assert.equal(rawA.estado, 'en_curso');
  assert.equal(rawA.depende_de_proyecto, p1);
  assert.equal(rawA.depende_de_lista, l1);
  assert.equal(rawB.estado, 'en_pausa');

  const decoded = decodeBackup(JSON.stringify(raw));
  const decodedA = decoded.tasks.find((entry) => entry.id === a);
  const decodedB = decoded.tasks.find((entry) => entry.id === b);
  assert.equal(decodedA.state, 'en_curso');
  assert.equal(decodedB.dependsOn, a);
  assert.equal(decodedA.dependsOnProject, p1);
  assert.equal(decodedA.dependsOnList, l1);

  // Archivo viejo sin campos nuevos: defaults seguros.
  const old = JSON.parse(JSON.stringify(raw));
  old.tareas.forEach((entry) => {
    delete entry.estado;
    delete entry.depende_de;
    delete entry.depende_de_proyecto;
    delete entry.depende_de_lista;
  });
  const oldDecoded = decodeBackup(JSON.stringify(old));
  oldDecoded.tasks.forEach((entry) => {
    assert.equal(entry.state, 'pendiente');
    assert.equal(entry.dependsOn, null);
    assert.equal(entry.dependsOnProject, null);
    assert.equal(entry.dependsOnList, null);
  });

  const badState = JSON.parse(JSON.stringify(raw));
  badState.tareas[0].estado = 'volando';
  assert.throws(() => decodeBackup(JSON.stringify(badState)), /estado inválido/);

  const missingProject = JSON.parse(JSON.stringify(raw));
  missingProject.tareas[0].depende_de_proyecto = crypto.randomUUID();
  assert.throws(() => decodeBackup(JSON.stringify(missingProject)), /proyecto que no existe/);

  const missingList = JSON.parse(JSON.stringify(raw));
  missingList.tareas[0].depende_de_lista = crypto.randomUUID();
  assert.throws(() => decodeBackup(JSON.stringify(missingList)), /lista que no existe/);
});
