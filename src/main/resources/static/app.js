const byId = id => document.getElementById(id);

async function api(path, body) {
  const options = body === undefined ? {} : {
    method: 'POST', headers: {'Content-Type': 'application/json'}, body: JSON.stringify(body)
  };
  const response = await fetch('/api' + path, options);
  const data = await response.json();
  if (!response.ok) throw new Error(data.message || `Request failed (${response.status})`);
  return data;
}

function showMessage(message, error = false) {
  byId('message').textContent = message;
  byId('message').classList.toggle('error', error);
}

// Use textContent instead of HTML so product descriptions are displayed safely.
function appendCell(row, value) {
  const cell = row.insertCell();
  cell.textContent = value;
  return cell;
}

function fillSelect(select, items, key, label) {
  const selected = select.value;
  select.replaceChildren();
  for (const item of items) {
    select.add(new Option(`${item[key]} — ${item[label]}`, item[key]));
  }
  if (items.some(item => item[key] === selected)) select.value = selected;
}

function emptyRow(body, columns, message) {
  const cell = body.insertRow().insertCell();
  cell.colSpan = columns;
  cell.textContent = message;
}

async function refresh() {
  const [inventory, tasks, products, locations] = await Promise.all([
    api('/inventory'), api('/pick-tasks'), api('/products'), api('/locations')
  ]);
  for (const key of ['onHand', 'reserved', 'available']) {
    byId(key).textContent = inventory.reduce((sum, item) => sum + item[key], 0).toLocaleString();
  }
  byId('openTasks').textContent = tasks.filter(task => task.status === 'OPEN').length;

  const stockBody = byId('inventory');
  stockBody.replaceChildren();
  for (const stock of inventory) {
    const row = stockBody.insertRow();
    [stock.sku, stock.productName, stock.locationCode, stock.onHand, stock.reserved, stock.available]
      .forEach(value => appendCell(row, value));
  }
  if (!inventory.length) emptyRow(stockBody, 6, 'No inventory yet. Receive some stock to get started.');

  const taskBody = byId('tasks');
  taskBody.replaceChildren();
  for (const task of tasks) {
    const row = taskBody.insertRow();
    [task.id, task.sku, task.locationCode, task.quantity].forEach(value => appendCell(row, value));
    appendCell(row, task.status).className = 'status ' + task.status;
    const actions = row.insertCell();
    if (task.status === 'OPEN') {
      for (const action of ['complete', 'cancel']) {
        const button = document.createElement('button');
        button.textContent = action === 'complete' ? 'Complete' : 'Cancel';
        button.className = 'small' + (action === 'cancel' ? ' secondary' : '');
        button.addEventListener('click', async () => {
          button.disabled = true;
          try {
            await api(`/pick-tasks/${task.id}/${action}`, {});
            showMessage(`Task ${task.id} ${action === 'complete' ? 'completed' : 'cancelled'}.`);
            await refresh();
          } catch (error) { showMessage(error.message, true); }
          finally { button.disabled = false; }
        });
        actions.append(button);
      }
    } else { actions.textContent = '—'; }
  }
  if (!tasks.length) emptyRow(taskBody, 6, 'No picking tasks yet.');

  for (const formId of ['receiveForm', 'pickForm']) {
    const form = byId(formId);
    fillSelect(form.elements.sku, products, 'sku', 'name');
    fillSelect(form.elements.locationCode, locations, 'code', 'description');
  }
}

function connectForm(id, endpoint, successMessage) {
  const form = byId(id);
  form.addEventListener('submit', async event => {
    event.preventDefault();
    const data = Object.fromEntries(new FormData(form));
    if ('quantity' in data) data.quantity = Number(data.quantity);
    const button = form.querySelector('button');
    button.disabled = true;
    try {
      await api(endpoint, data);
      if (form.elements.quantity) form.elements.quantity.value = '';
      else form.reset();
      showMessage(successMessage);
      await refresh();
    } catch (error) { showMessage(error.message, true); }
    finally { button.disabled = false; }
  });
}

connectForm('receiveForm', '/inventory/receive', 'Stock received.');
connectForm('pickForm', '/pick-tasks', 'Picking task created.');
connectForm('productForm', '/products', 'Product added.');
connectForm('locationForm', '/locations', 'Location added.');
byId('refresh').addEventListener('click', () => refresh().then(() => showMessage('Inventory refreshed.')).catch(error => showMessage(error.message, true)));
refresh().catch(error => showMessage('Could not load warehouse data: ' + error.message, true));
