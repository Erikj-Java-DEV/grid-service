import { getGrid, showMessage } from './api.js';

const name = document.querySelector('#grid-name');
const meta = document.querySelector('#grid-meta');
const statusMessage = document.querySelector('#grid-status');
const errorMessage = document.querySelector('#grid-error');
const products = document.querySelector('#products');

function formatPrice(price, currency) {
  try {
    return new Intl.NumberFormat('es-ES', { style: 'currency', currency }).format(price);
  } catch {
    return `${price} ${currency}`;
  }
}

function productImage(product) {
  const media = document.createElement('div');
  media.className = 'product-media';
  const placeholder = document.createElement('span');
  placeholder.textContent = 'Imagen no disponible';
  media.append(placeholder);
  const source = product.media?.[0];
  if (!source) {
    return media;
  }
  let url;
  try {
    url = new URL(source);
  } catch {
    return media;
  }
  if (url.protocol !== 'https:' && url.protocol !== 'http:') {
    return media;
  }
  const image = document.createElement('img');
  image.alt = product.name;
  image.loading = 'lazy';
  image.referrerPolicy = 'no-referrer';
  image.addEventListener('load', () => {
    placeholder.hidden = true;
    image.classList.add('loaded');
  }, { once: true });
  image.addEventListener('error', () => {
    image.remove();
    placeholder.hidden = false;
  }, { once: true });
  media.append(image);
  image.src = url.href;
  return media;
}

/**
 * @param {{product: {name: string, media: string[], price: number, currency: string}, availability: string}} item
 * @returns {HTMLElement}
 */
function productCard(item) {
  const product = item.product;
  const card = document.createElement('article');
  card.className = 'product-card';
  card.append(productImage(product));
  const details = document.createElement('div');
  details.className = 'product-details';
  const title = document.createElement('h2');
  title.textContent = product.name;
  const price = document.createElement('p');
  price.className = 'price';
  price.textContent = formatPrice(product.price, product.currency);
  details.append(title, price);
  if (item.availability === 'UNKNOWN') {
    const availability = document.createElement('p');
    availability.className = 'availability';
    availability.textContent = 'Stock sin confirmar';
    details.append(availability);
  }
  card.append(details);
  return card;
}

async function loadGrid() {
  try {
    const gridId = decodeURIComponent(window.location.pathname.split('/')[2] || '');
    const at = new URLSearchParams(window.location.search).get('at');
    const { body: grid } = await getGrid(gridId, at);
    name.textContent = grid.name;
    const productCount = grid.items.length;
    const unresolvedCount = grid.unresolvedSlots;
    const productLabel = productCount === 1 ? 'producto' : 'productos';
    const slotLabel = unresolvedCount === 1 ? 'posición' : 'posiciones';
    showMessage(meta, `${productCount} ${productLabel} · ${unresolvedCount} ${slotLabel} sin resolver`);
    products.style.setProperty('--columns', String(grid.columns));
    products.replaceChildren(...grid.items.map(productCard));
    showMessage(statusMessage, grid.items.length === 0 ? 'No hay productos disponibles para esta parrilla.' : '');
  } catch (error) {
    showMessage(statusMessage, '');
    showMessage(errorMessage, error.message);
  } finally {
    products.setAttribute('aria-busy', 'false');
  }
}

await loadGrid();
