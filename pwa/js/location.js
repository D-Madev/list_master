// Ubicación de una tarea: sugerencias con Nominatim y una vista previa con
// mosaicos de OpenStreetMap. Sólo funciona con internet; si no hay red no se
// muestra nada y el campo se puede escribir a mano como siempre.

const SEARCH_URL = 'https://nominatim.openstreetmap.org/search';
const TILE_URL = 'https://tile.openstreetmap.org';
const ZOOM = 17;
const MAX_LABEL = 200;

function tileX(lon, zoom) {
  return ((lon + 180) / 360) * 2 ** zoom;
}

function tileY(lat, zoom) {
  const clamped = Math.max(-85.05112878, Math.min(85.05112878, lat));
  const radians = (clamped * Math.PI) / 180;
  return ((1 - Math.log(Math.tan(radians) + 1 / Math.cos(radians)) / Math.PI) / 2) * 2 ** zoom;
}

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

function renderMap(container, place) {
  const width = container.clientWidth || 320;
  const height = container.clientHeight || 150;
  const tileSize = Math.max(110, Math.round(width / 2.4));
  const scale = tileSize / 256;
  const centerX = tileX(place.lon, ZOOM) * 256;
  const centerY = tileY(place.lat, ZOOM) * 256;
  const baseX = Math.floor(tileX(place.lon, ZOOM));
  const baseY = Math.floor(tileY(place.lat, ZOOM));
  const limit = 2 ** ZOOM;

  let tilesLoaded = 0;
  const totalTiles = 9; // 3x3 grid

  for (let dx = -1; dx <= 1; dx += 1) {
    for (let dy = -1; dy <= 1; dy += 1) {
      const x = baseX + dx;
      const y = baseY + dy;
      if (x < 0 || y < 0 || x >= limit || y >= limit) continue;
      const image = document.createElement('img');
      image.className = 'location-tile';
      image.src = `${TILE_URL}/${ZOOM}/${x}/${y}.png`;
      image.alt = '';
      image.decoding = 'async';
      image.loading = 'lazy';
      image.referrerPolicy = 'no-referrer';
      image.style.width = `${tileSize}px`;
      image.style.height = `${tileSize}px`;
      image.style.left = `${((x * 256 - centerX) * scale + width / 2).toFixed(1)}px`;
      image.style.top = `${((y * 256 - centerY) * scale + height / 2).toFixed(1)}px`;
      image.onerror = () => {
        // Este mosaico falló; después de un breve delay mostraremos un aviso
        image.dataset.failed = 'true';
      };
      image.onload = () => {
        tilesLoaded++;
      };
      container.appendChild(image);
    }
  }

  // After a short delay, if some tiles still haven't loaded, show a fallback
  setTimeout(() => {
    const allFailed = container.querySelectorAll('.location-tile[data-failed="true"]').length === totalTiles;
    if (allFailed || container.querySelectorAll('.location-tile[data-failed="true"]').length > 4) {
      // Limpiar mosaicos fallidos y mostrar un mensaje simple
      container.innerHTML = '<div style="position:absolute; inset:0; display:flex; align-items:center; justify-content:center; color:var(--text-tertiary); font-size:12px;">Sin conexión de mapas</div>';
    }
  }, 3000);

  const pin = document.createElement('span');
  pin.className = 'location-pin';
  pin.setAttribute('aria-hidden', 'true');
  container.appendChild(pin);
}

/**
 * Engancha el campo de ubicación de la hoja de tarea: pide sugerencias al
 * escribir y pinta el mapa del lugar elegido. [onPick] avisa el texto final
 * para que el borrador de la hoja quede sincronizado.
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
    // La atribución deja el recuadro con contenido: así se puede medir el
    // ancho real antes de ubicar los mosaicos.
    map.innerHTML = '<span class="location-credit">© OpenStreetMap</span>';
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

  // Una tarea que ya tenía ubicación muestra el mapa al abrirse.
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
