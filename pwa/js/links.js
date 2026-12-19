// Vínculos en descripciones: `[texto](https://…)` o una URL pegada suelta.
// Solo se permiten http(s) para que el resultado sea seguro sin sanitizador.

import { escapeHtml } from './icons.js';

const TOKEN =
  /\[([^\]\n]+)\]\((https?:\/\/[^\s)]+)\)|(https?:\/\/[^\s<>"']+)/gi;

export function isSafeUrl(value) {
  try {
    const url = new URL(String(value));
    return url.protocol === 'http:' || url.protocol === 'https:';
  } catch {
    return false;
  }
}

function trimUrl(raw) {
  let url = raw;
  let trailing = '';
  while (url.length > 1) {
    const last = url[url.length - 1];
    if ('.,;:!?'.includes(last)) {
      trailing = last + trailing;
      url = url.slice(0, -1);
      continue;
    }
    if (last === ')') {
      const opens = (url.match(/\(/g) || []).length;
      const closes = (url.match(/\)/g) || []).length;
      if (closes > opens) {
        trailing = last + trailing;
        url = url.slice(0, -1);
        continue;
      }
    }
    break;
  }
  return { url, trailing };
}

function anchor(url, label) {
  return `<a class="rich-link" href="${escapeHtml(url)}" target="_blank" rel="noopener noreferrer">${escapeHtml(label)}</a>`;
}

/** Texto plano escapado con los enlaces como anclas azules clickeables. */
export function richTextHtml(value) {
  const text = String(value ?? '');
  let html = '';
  let last = 0;
  let match;
  TOKEN.lastIndex = 0;
  while ((match = TOKEN.exec(text))) {
    html += escapeHtml(text.slice(last, match.index));
    if (match[1] !== undefined) {
      const label = match[1].trim() || match[2];
      html += isSafeUrl(match[2]) ? anchor(match[2], label) : escapeHtml(match[0]);
    } else {
      const { url, trailing } = trimUrl(match[3]);
      html += isSafeUrl(url) ? anchor(url, url) : escapeHtml(match[0]);
      html += escapeHtml(trailing);
    }
    last = TOKEN.lastIndex;
  }
  html += escapeHtml(text.slice(last));
  return html;
}
