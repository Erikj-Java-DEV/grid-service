/** Shared, same-origin API access. Preserve the server's error information. */
async function requestGrid(gridId, options = {}, at = null) {
  const url = new URL(`/grids/${encodeURIComponent(gridId)}`, window.location.origin);
  if (at !== null) {
    url.searchParams.set('at', at);
  }
  let response;
  try {
    response = await fetch(url, {
      ...options,
      headers: { Accept: 'application/json', ...options.headers }
    });
  } catch {
    throw new Error('No se pudo conectar con el servicio. Inténtalo de nuevo.');
  }
  let body;
  try {
    body = await response.json();
  } catch {
    throw new Error(`HTTP ${response.status}: respuesta no válida del servicio.`);
  }
  if (!response.ok) {
    const info = typeof body?.info === 'string' ? body.info : 'Error del servicio';
    throw new Error(`HTTP ${response.status}: ${info}`);
  }
  return { status: response.status, body };
}

export function saveGrid(gridId, definition) {
  return requestGrid(gridId, {
    method: 'PUT',
    headers: { 'Content-Type': 'application/json' },
    body: JSON.stringify(definition)
  });
}

export function getGrid(gridId, at) {
  return requestGrid(gridId, { cache: 'no-store' }, at);
}

export function gridPath(gridId, at = null) {
  const url = new URL(`/grid/${encodeURIComponent(gridId)}`, window.location.origin);
  if (at !== null) {
    url.searchParams.set('at', at);
  }
  return url.pathname + url.search;
}

export function showMessage(element, message) {
  element.textContent = message;
  element.hidden = message.length === 0;
}
