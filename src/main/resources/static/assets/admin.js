import { gridPath, saveGrid, showMessage } from './api.js';

const MAX_SLOTS = 60;
const form = document.querySelector('#grid-form');
const slots = document.querySelector('#slots');
const template = document.querySelector('#slot-template');
const addButton = document.querySelector('#add-slot');
const saveButton = document.querySelector('#save-grid');
const viewLink = document.querySelector('#view-grid');
const statusMessage = document.querySelector('#save-status');
const errorMessage = document.querySelector('#save-error');
let saving = false;

function refreshSlots() {
  const rows = [...slots.children];
  rows.forEach((row, index) => {
    const input = row.querySelector('.candidate-ids');
    const label = row.querySelector('.slot-label');
    input.id = `slot-${index + 1}`;
    label.htmlFor = input.id;
    label.textContent = `Posición ${index + 1}`;
    const up = row.querySelector('.move-up');
    const down = row.querySelector('.move-down');
    const remove = row.querySelector('.remove-slot');
    up.disabled = saving || index === 0;
    down.disabled = saving || index === rows.length - 1;
    remove.disabled = saving || rows.length === 1;
    up.setAttribute('aria-label', `Subir posición ${index + 1}`);
    down.setAttribute('aria-label', `Bajar posición ${index + 1}`);
    remove.setAttribute('aria-label', `Quitar posición ${index + 1}`);
  });
  addButton.disabled = saving || rows.length >= MAX_SLOTS;
}

function addSlot(focus = true) {
  if (slots.children.length >= MAX_SLOTS) {
    return;
  }
  const row = template.content.firstElementChild.cloneNode(true);
  row.querySelector('.move-up').addEventListener('click', () => {
    if (row.previousElementSibling) {
      slots.insertBefore(row, row.previousElementSibling);
      refreshSlots();
      row.querySelector('.candidate-ids').focus();
    }
  });
  row.querySelector('.move-down').addEventListener('click', () => {
    if (row.nextElementSibling) {
      slots.insertBefore(row.nextElementSibling, row);
      refreshSlots();
      row.querySelector('.candidate-ids').focus();
    }
  });
  row.querySelector('.remove-slot').addEventListener('click', () => {
    if (slots.children.length > 1) {
      const next = row.nextElementSibling || row.previousElementSibling;
      row.remove();
      refreshSlots();
      next.querySelector('.candidate-ids').focus();
    }
  });
  slots.append(row);
  refreshSlots();
  if (focus) {
    row.querySelector('.candidate-ids').focus();
  }
}

function definitionFromForm() {
  const definition = {
    name: document.querySelector('#grid-name').value,
    columns: Number(document.querySelector('#columns').value),
    slots: [...slots.querySelectorAll('.candidate-ids')].map(input => ({
      candidateProductIds: input.value.split(',').map(id => id.trim())
    }))
  };
  const from = document.querySelector('#publication-from').value.trim();
  const to = document.querySelector('#publication-to').value.trim();
  if (from || to) {
    definition.publication = {};
    if (from) {
      definition.publication.from = from;
    }
    if (to) {
      definition.publication.to = to;
    }
  }
  return definition;
}

function setSaving(value) {
  saving = value;
  form.setAttribute('aria-busy', String(value));
  form.querySelectorAll('input, select, button').forEach(element => {
    element.disabled = value;
  });
  refreshSlots();
  saveButton.textContent = value ? 'Guardando…' : 'Guardar definición';
}

addButton.addEventListener('click', () => addSlot());
addSlot(false);

form.addEventListener('submit', async event => {
  event.preventDefault();
  if (saving) {
    return;
  }
  showMessage(errorMessage, '');
  viewLink.hidden = true;
  const gridId = document.querySelector('#grid-id').value;
  const definition = definitionFromForm();
  setSaving(true);
  showMessage(statusMessage, 'Guardando definición…');
  try {
    const { status, body } = await saveGrid(gridId, definition);
    showMessage(statusMessage, status === 201
      ? `HTTP 201: parrilla ${body.id} creada.`
      : `HTTP 200: parrilla ${body.id} reemplazada.`);
    viewLink.href = gridPath(body.id);
    viewLink.hidden = false;
  } catch (error) {
    showMessage(statusMessage, '');
    showMessage(errorMessage, error.message);
  } finally {
    setSaving(false);
  }
});
