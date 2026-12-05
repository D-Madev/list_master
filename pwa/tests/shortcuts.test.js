import assert from 'node:assert/strict';
import test from 'node:test';

import {
  DEFAULT_SHORTCUTS,
  SHORTCUT_ACTIONS,
  assignShortcut,
  comboFromEvent,
  comboIsValid,
  eventMatchesCombo,
  findShortcutAction,
  formatCombo,
  normalizeShortcuts,
} from '../js/shortcuts.js';

function keyEvent(key, modifiers = {}) {
  return {
    key,
    ctrlKey: false,
    metaKey: false,
    altKey: false,
    shiftKey: false,
    ...modifiers,
  };
}

test('los atajos por defecto cubren navegación, creación y selección', () => {
  const ids = SHORTCUT_ACTIONS.map((action) => action.id);
  for (const id of ['search', 'back', 'new.task', 'nav.projects', 'select.copy', 'save.task', 'edit']) {
    assert.ok(ids.includes(id));
    assert.equal(typeof DEFAULT_SHORTCUTS[id], 'string');
  }
});

test('editar lo abierto se dispara con F2', () => {
  const shortcuts = normalizeShortcuts(null);
  assert.equal(DEFAULT_SHORTCUTS.edit, 'F2');
  assert.equal(findShortcutAction(shortcuts, keyEvent('F2')), 'edit');
  assert.equal(findShortcutAction(shortcuts, keyEvent('F2', { ctrlKey: true })), null);
});

test('guardar tarea se puede disparar con Ctrl o ⌘ + Enter', () => {
  const shortcuts = normalizeShortcuts(null);
  assert.equal(
    findShortcutAction(shortcuts, keyEvent('Enter', { ctrlKey: true })),
    'save.task',
  );
  assert.equal(
    findShortcutAction(shortcuts, keyEvent('Enter', { metaKey: true })),
    'save.task',
  );
});

test('normalizar completa los atajos que faltan y respeta los vacíos', () => {
  const normalized = normalizeShortcuts({ search: 'Ctrl+P', back: '' });
  assert.equal(normalized.search, 'Ctrl+P');
  assert.equal(normalized.back, '');
  assert.equal(normalized['new.task'], DEFAULT_SHORTCUTS['new.task']);
  assert.equal(normalizeShortcuts(null)['nav.settings'], DEFAULT_SHORTCUTS['nav.settings']);
});

test('una combinación del evento se puede guardar y comparar', () => {
  const combo = comboFromEvent(keyEvent('n', { altKey: true }));
  assert.equal(combo, 'Alt+N');
  assert.equal(comboIsValid(combo), true);
  assert.equal(eventMatchesCombo(keyEvent('n', { altKey: true }), combo), true);
  assert.equal(eventMatchesCombo(keyEvent('n'), combo), false);
  assert.equal(eventMatchesCombo(keyEvent('N', { altKey: true, shiftKey: true }), combo), false);
  assert.equal(comboFromEvent(keyEvent('Control')), '');
});

test('Mod acepta Ctrl y ⌘, y las teclas especiales se muestran legibles', () => {
  assert.equal(eventMatchesCombo(keyEvent('k', { ctrlKey: true }), 'Mod+K'), true);
  assert.equal(eventMatchesCombo(keyEvent('k', { metaKey: true }), 'Mod+K'), true);
  assert.equal(eventMatchesCombo(keyEvent('k', { ctrlKey: true, shiftKey: true }), 'Mod+K'), false);
  assert.equal(eventMatchesCombo(keyEvent('ArrowLeft', { altKey: true }), 'Alt+ArrowLeft'), true);
  assert.equal(formatCombo('Alt+ArrowLeft'), 'Alt + ←');
  assert.equal(formatCombo('Mod+K', 'mac'), '⌘K');
  assert.equal(formatCombo(''), 'Sin atajo');
});

test('asignar un atajo libera la combinación que tenía otro', () => {
  const next = assignShortcut(normalizeShortcuts(null), 'new.task', DEFAULT_SHORTCUTS['new.project']);
  assert.equal(next['new.task'], DEFAULT_SHORTCUTS['new.project']);
  assert.equal(next['new.project'], '');
  assert.equal(findShortcutAction(next, keyEvent('n', { altKey: true })), 'new.task');
});
