// Ubicación de una tarea: sugerencias con Nominatim y una vista previa del
// lugar elegido. La vista previa es local (pin + nombre + enlace): no pide
// mosaicos a OpenStreetMap, así que no depende de su política de uso ni deja
// recuadros rotos cuando el servicio bloquea al navegador.

const SEARCH_URL = 'https://nominatim.openstreetmap.org/search';
const MAX_LABEL = 200;

async function searchPlaces(query, signal) {
  const url = `${SEARCH_URL}?format=jsonv2&limit=5&accept-language=es&q=${encodeURIComponent(query)}`;
  const response = await fetch(url, {
    signal,
    cache: 'no-store',
    headers: { Accept: 'application/json' },
  });
  if (!response.ok) return [];
  const payload = await response.json();
  if (!Array.isArray(payload)) return [];
  const seen = new Set();
  return payload
    .map((item) => ({
      label: String(item.display_name || '').trim(),
      lat: Number(item.lat),
      lon: Number(item.lon),
    }))
    .filter((place) => {
      if (!place.label || !Number.isFinite(place.lat) || !Number.isFinite(place.lon)) return false;
      if (seen.has(place.label)) return false;
      seen.add(place.label);
      return true;
    });
}

function pinIcon() {
  return '<svg class="icon" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path d="M12 21s-6.5-5.6-6.5-10.4a6.5 6.5 0 0 1 13 0C18.5 15.4 12 21 12 21z"/><circle cx="12" cy="10.5" r="2.4"/></svg>';
}

function externalIcon() {
  return '<svg class="icon" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round" aria-hidden="true"><path d="M14 4h6v6"/><path d="m20 4-9 9"/><path d="M18 14v5a1 1 0 0 1-1 1H5a1 1 0 0 1-1-1V7a1 1 0 0 1 1-1h5"/></svg>';
}

/**
 * Pinta una tarjeta con el lugar y un enlace a OpenStreetMap. No usa mosaicos:
 * es instantánea, funciona sin conexión y no queda con imágenes rotas.
 */
function renderMap(container, place) {
  const lat = Number(place.lat).toFixed(6);
  const lon = Number(place.lon).toFixed(6);
  const card = document.createElement('a');
  card.className = 'location-map-card';
  card.href = `https://www.openstreetmap.org/?mlat=${lat}&mlon=${lon}#map=17/${lat}/${lon}`;
  card.target = '_blank';
  card.rel = 'noopener noreferrer';
  card.setAttribute('aria-label', `Abrir ${place.label} en OpenStreetMap`);

  const pin = document.createElement('span');
  pin.className = 'location-map-pin';
  pin.innerHTML = pinIcon();
  pin.setAttribute('aria-hidden', 'true');

  const main = document.createElement('span');
  main.className = 'location-map-main';

  const label = document.createElement('span');
  label.className = 'location-map-label';
  label.textContent = place.label;

  const hint = document.createElement('span');
  hint.className = 'location-map-hint';
  hint.innerHTML = `${externalIcon()}<span>Abrir en mapas</span>`;

  main.append(label, hint);
  card.append(pin, main);
  container.replaceChildren(card);
}

/**
 * Engancha el campo de ubicación de la hoja de tarea: pide sugerencias al
 * escribir y pinta la vista previa del lugar elegido. [onPick] avisa el texto
 * final para que el borrador de la hoja quede sincronizado.
 */
export function attachLocationField(root, onPick) {
  const input = root.querySelector('[data-location-input]');
  const suggestions = root.querySelector('[data-location-suggestions]');
  const map = root.querySelector('[data-location-map]');
  if (!input || !suggestions || !map) return;

  let timer = null;
  let controller = null;

  const clearSuggestions = () => {
    suggestions.innerHTML = '';
    suggestions.hidden = true;
  };

  const clearMap = () => {
    map.innerHTML = '';
  };

  const showMap = (place) => {
    renderMap(map, place);
  };

  const choose = (place) => {
    const label = place.label.slice(0, MAX_LABEL);
    input.value = label;
    clearSuggestions();
    showMap({ ...place, label });
    if (typeof onPick === 'function') onPick(label);
  };

  input.addEventListener('input', () => {
    clearSuggestions();
    clearMap();
    clearTimeout(timer);
    if (controller) controller.abort();
    const query = input.value.trim();
    if (query.length < 3) return;
    controller = new AbortController();
    const { signal } = controller;
    timer = setTimeout(async () => {
      let results = [];
      try {
        results = await searchPlaces(query, signal);
      } catch {
        return;
      }
      if (signal.aborted || input.value.trim() !== query) return;
      if (!results.length) return;
      suggestions.hidden = false;
      results.forEach((place) => {
        const button = document.createElement('button');
        button.type = 'button';
        button.className = 'location-suggestion';
        button.textContent = place.label;
        button.addEventListener('click', () => choose(place));
        suggestions.appendChild(button);
      });
    }, 550);
  });

  // Una tarea que ya tenía ubicación muestra la vista previa al abrirse.
  const initial = input.value.trim();
  if (initial.length >= 3) {
    controller = new AbortController();
    searchPlaces(initial, controller.signal)
      .then((results) => {
        if (results[0] && input.value.trim() === initial) showMap(results[0]);
      })
      .catch(() => {
        // Sin conexión: se deja el campo como está.
      });
  }
}
