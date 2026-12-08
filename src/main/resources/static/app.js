'use strict';

// Mirrors the server's rules to decide what to offer. The server still enforces them.
const MIN_BATTERY = 25;
const NEXT_STEPS = {
  IDLE: [['LOADING', 'Start loading']],
  LOADING: [['LOADED', 'Mark loaded'], ['IDLE', 'Cancel load']],
  LOADED: [['DELIVERING', 'Start delivery'], ['IDLE', 'Cancel load']],
  DELIVERING: [['DELIVERED', 'Confirm delivered']],
  DELIVERED: [['RETURNING', 'Start return']],
  RETURNING: [['IDLE', 'Back at base']],
};

const byId = (id) => document.getElementById(id);
let selected = null; // txref of the box shown in the details panel

/** Creates an element. Text is always added as text, never parsed as HTML. */
function el(tag, props = {}, ...children) {
  const node = Object.assign(document.createElement(tag), props);
  node.append(...children);
  return node;
}

async function api(method, path, body) {
  let response;
  try {
    response = await fetch('/api/boxes' + path, {
      method,
      headers: body ? { 'Content-Type': 'application/json' } : {},
      body: body ? JSON.stringify(body) : undefined,
    });
  } catch {
    throw new Error('Cannot reach the server. Check your connection and try again.');
  }
  const data = await response.json().catch(() => null);
  if (!response.ok) {
    throw new Error(describeProblem(data) || `Request failed (${response.status})`);
  }
  return data;
}

function describeProblem(problem) {
  if (!problem) return '';
  if (!problem.errors) return problem.detail;
  return Object.entries(problem.errors)
    .map(([field, text]) => {
      const label = field.replace(/^items\[(\d+)\]\./, (_, i) => `Item ${Number(i) + 1} `);
      return `${label}: ${text}`;
    })
    .join('. ');
}

function showMessage(text, isError = false) {
  const message = byId('message');
  message.textContent = text;
  message.className = isError ? 'error' : 'success';
  message.hidden = false;
}

const clearMessage = () => { byId('message').hidden = true; };
const stateBadge = (state) => el('span', { className: `badge ${state}`, textContent: state });

function meter(label, value, max, low = false) {
  return el('div', { className: 'meter' },
    el('span', { textContent: label }),
    el('progress', { value, max, className: low ? 'low' : '', ariaLabel: label }));
}

function boxMeters(box) {
  const low = box.batteryCapacity < MIN_BATTERY;
  return [
    meter(`Battery ${box.batteryCapacity}%${low ? ' (too low to load)' : ''}`, box.batteryCapacity, 100, low),
    meter(`Load ${box.loadedWeight}g of ${box.weightLimit}g`, box.loadedWeight, box.weightLimit),
  ];
}

async function refreshList() {
  const availableOnly = byId('available-only').checked;
  const boxes = await api('GET', availableOnly ? '?available=true' : '');
  byId('boxes').replaceChildren(...boxes.map((box) => {
    const card = el('button', { type: 'button', className: 'card', onclick: () => select(box.txref) },
      el('span', { className: 'card-title' }, el('strong', { textContent: box.txref }), stateBadge(box.state)),
      ...boxMeters(box));
    card.setAttribute('aria-pressed', String(box.txref === selected));
    return el('li', {}, card);
  }));
  const empty = byId('boxes-empty');
  empty.textContent = availableOnly ? 'No boxes are available for loading.' : 'No boxes yet. Create one to start.';
  empty.hidden = boxes.length > 0;
}

async function select(txref) {
  selected = txref;
  clearMessage();
  try {
    await refresh();
    if (window.matchMedia('(max-width: 800px)').matches) {
      byId('details').scrollIntoView({ behavior: 'smooth' });
    }
  } catch (error) {
    showMessage(error.message, true);
  }
}

async function refresh() {
  await refreshList();
  if (!selected) return;
  const txref = selected;
  const path = '/' + encodeURIComponent(txref);
  const [box, items] = await Promise.all([api('GET', path), api('GET', path + '/items')]);
  if (txref === selected) renderDetails(box, items); // ignore a reply for a box no longer selected
}

function renderDetails(box, items) {
  const canLoad = box.state === 'IDLE' || box.state === 'LOADING';
  const low = box.batteryCapacity < MIN_BATTERY;

  const itemsView = items.length === 0
    ? el('p', { className: 'muted', textContent: 'The box is empty.' })
    : el('table', {},
        el('thead', {}, row('th', 'Name', 'Code', 'Weight')),
        el('tbody', {}, ...items.map((item) => row('td', item.name, item.code, `${item.weight}g`))));

  const steps = NEXT_STEPS[box.state].map(([target, label]) => {
    const button = el('button', { type: 'button', textContent: label, onclick: () => changeState(box, target, button) });
    button.disabled = (target === 'LOADING' && low) || (target === 'LOADED' && items.length === 0);
    return button;
  });

  const parts = [
    el('div', { className: 'card-title' }, el('h2', { textContent: box.txref }), stateBadge(box.state)),
    ...boxMeters(box),
    el('div', { className: 'actions' }, ...steps),
    el('h3', { textContent: 'Items on board' }),
    itemsView,
  ];
  if (canLoad && low) {
    parts.push(el('p', { className: 'error', textContent:
      `Battery is ${box.batteryCapacity}%. At least ${MIN_BATTERY}% is needed to load this box.` }));
  } else if (canLoad) {
    parts.push(el('h3', { textContent: 'Add items' }), loadForm(box));
  }
  byId('details').replaceChildren(...parts);
}

function row(cell, ...values) {
  return el('tr', {}, ...values.map((value) => el(cell, { textContent: value })));
}

function loadForm(box) {
  const rows = el('div');
  const total = el('p', { className: 'total' });
  const submit = el('button', { type: 'submit', className: 'primary', textContent: 'Load box' });

  const updateTotal = () => {
    const weight = [...rows.querySelectorAll('[name=weight]')].reduce((sum, i) => sum + (Number(i.value) || 0), 0);
    const over = weight > box.remainingCapacity;
    total.textContent = over
      ? `${weight}g is ${weight - box.remainingCapacity}g more than the box can take`
      : `Adding ${weight}g, ${box.remainingCapacity - weight}g will be left`;
    total.classList.toggle('over', over);
    submit.disabled = over;
  };

  const addRow = () => {
    const remove = el('button', { type: 'button', textContent: 'Remove', onclick: () => {
      if (rows.children.length > 1) line.remove();
      updateTotal();
    } });
    const code = el('input', { name: 'code', required: true, maxLength: 100, pattern: '[A-Z0-9_]+',
      title: 'Capital letters, numbers and _ only', autocomplete: 'off' });
    code.oninput = () => { code.value = code.value.toUpperCase(); };
    const line = el('fieldset', { className: 'item-row' },
      el('label', {}, 'Name', el('input', { name: 'name', required: true, maxLength: 100,
        pattern: '[A-Za-z0-9_\\-]+', title: 'Letters, numbers, - and _ only (no spaces)', autocomplete: 'off' })),
      el('label', {}, 'Code', code),
      el('label', {}, 'Grams', el('input', { name: 'weight', type: 'number', required: true, min: '1', step: '1',
        oninput: updateTotal })),
      remove);
    rows.append(line);
  };

  const form = el('form', {},
    rows,
    total,
    el('div', { className: 'actions' },
      el('button', { type: 'button', textContent: 'Add another item', onclick: addRow }),
      submit));

  form.onsubmit = async (event) => {
    event.preventDefault();
    const items = [...rows.children].map((line) => ({
      name: line.querySelector('[name=name]').value,
      code: line.querySelector('[name=code]').value,
      weight: Number(line.querySelector('[name=weight]').value),
    }));
    // On failure the form is left as it is, so nothing typed is lost
    await act(submit, () => api('POST', `/${encodeURIComponent(box.txref)}/items`, { items }),
      `Loaded ${items.length} item(s) into ${box.txref}`);
  };

  addRow();
  updateTotal();
  return form;
}

async function changeState(box, target, button) {
  if (target === 'IDLE' && box.loadedWeight > 0
      && !window.confirm(`Cancel the load and remove all items from ${box.txref}?`)) {
    return;
  }
  await act(button, () => api('PATCH', `/${encodeURIComponent(box.txref)}/state`, { state: target }),
    `${box.txref} is now ${target}`);
}

/** Runs a change, blocking double clicks, then reloads what is on screen. */
async function act(button, change, successText) {
  button.disabled = true;
  clearMessage();
  try {
    await change();
    await refresh();
    showMessage(successText);
  } catch (error) {
    showMessage(error.message, true);
    button.disabled = false;
  }
}

byId('new-box').onclick = () => {
  byId('create-form').reset();
  byId('create-error').hidden = true;
  byId('create-dialog').showModal();
};
byId('create-cancel').onclick = () => byId('create-dialog').close();

byId('create-form').onsubmit = async (event) => {
  event.preventDefault();
  const fields = new FormData(event.target);
  const submit = event.submitter;
  submit.disabled = true;
  try {
    const box = await api('POST', '', {
      txref: fields.get('txref'),
      weightLimit: Number(fields.get('weightLimit')),
      batteryCapacity: Number(fields.get('batteryCapacity')),
    });
    byId('create-dialog').close();
    byId('available-only').checked = false;
    await select(box.txref);
    showMessage(`Created ${box.txref}`);
  } catch (error) {
    const problem = byId('create-error');
    problem.textContent = error.message;
    problem.hidden = false;
  } finally {
    submit.disabled = false;
  }
};

const reload = () => refresh().catch((error) => showMessage(error.message, true));
byId('available-only').onchange = reload;
byId('refresh').onclick = () => { clearMessage(); reload(); };
reload();
