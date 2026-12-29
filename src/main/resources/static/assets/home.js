import { gridPath } from './api.js';

const form = document.querySelector('#search-form');
form.addEventListener('submit', event => {
  event.preventDefault();
  const gridId = document.querySelector('#grid-id').value;
  const at = document.querySelector('#preview-at').value.trim();
  window.location.assign(gridPath(gridId, at || null));
});
