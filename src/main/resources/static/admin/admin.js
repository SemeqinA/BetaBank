const state = { me: null, users: [], accounts: [], csrf: null };
const byId = (id) => document.getElementById(id);
const money = (value) => new Intl.NumberFormat('ru-RU', { style: 'currency', currency: 'RUB' }).format(Number(value));

function element(tag, className, text) {
  const node = document.createElement(tag);
  if (className) node.className = className;
  if (text !== undefined) node.textContent = text;
  return node;
}

function notice(message, error = false) {
  const box = byId('page-message');
  box.textContent = message;
  box.classList.toggle('error', error);
  box.hidden = !message;
  if (message) box.scrollIntoView({ behavior: 'smooth', block: 'nearest' });
}

async function api(path, options = {}) {
  const response = await fetch(path, { credentials: 'same-origin', ...options });
  if (response.status === 401) {
    window.location.assign('/login');
    throw new Error('Требуется вход в систему');
  }
  const data = await response.json().catch(() => null);
  if (!response.ok) throw new Error(data?.message || `Ошибка запроса: ${response.status}`);
  return data;
}

function writeOptions(select, options, selected) {
  select.replaceChildren();
  for (const [value, label] of options) {
    const option = element('option', '', label);
    option.value = value;
    if (value === selected) option.selected = true;
    select.append(option);
  }
}

function renderUsers() {
  const tbody = byId('user-rows');
  tbody.replaceChildren();
  for (const user of state.users) {
    const row = element('tr');
    const identity = element('td');
    identity.append(element('strong', '', user.fullName), element('small', '', user.login));
    const role = element('td', '', user.role === 'ADMIN' ? 'Администратор' : 'Клиент');
    const status = element('td');
    status.append(element('span', `status-pill ${user.enabled ? '' : 'off'}`, user.enabled ? 'Активен' : 'Отключён'));
    const action = element('td');
    const button = element('button', 'table-action', user.enabled ? 'Отключить' : 'Включить');
    button.type = 'button';
    button.disabled = user.id === state.me.id;
    button.title = button.disabled ? 'Текущую учётную запись нельзя отключить' : '';
    button.addEventListener('click', async () => {
      button.disabled = true;
      try {
        await api(`/api/admin/users/${user.id}/enabled`, {
          method: 'PATCH',
          headers: { 'Content-Type': 'application/json', [state.csrf.headerName]: state.csrf.token },
          body: JSON.stringify({ enabled: !user.enabled })
        });
        await refresh();
        notice(`Пользователь ${user.login} ${user.enabled ? 'отключён' : 'включён'}.`);
      } catch (error) { notice(error.message, true); button.disabled = false; }
    });
    action.append(button);
    row.append(identity, role, status, action);
    tbody.append(row);
  }
}

function renderAccounts() {
  const tbody = byId('account-rows');
  tbody.replaceChildren();
  for (const account of state.accounts) {
    const row = element('tr');
    const number = element('td');
    number.append(element('strong', '', account.accountNumber));
    const owner = element('td', '', account.ownerLogin);
    const balance = element('td', '', money(account.balance));
    const status = element('td');
    const select = element('select', 'table-select');
    select.setAttribute('aria-label', `Состояние счёта ${account.accountNumber}`);
    writeOptions(select, [['ACTIVE', 'Активен'], ['BLOCKED', 'Заблокирован'], ['CLOSED', 'Закрыт']], account.status);
    status.append(select);
    const action = element('td');
    const save = element('button', 'table-action', 'Сохранить');
    save.type = 'button';
    save.disabled = true;
    select.addEventListener('change', () => { save.disabled = select.value === account.status; });
    save.addEventListener('click', async () => {
      save.disabled = true;
      try {
        await api(`/api/admin/accounts/${account.id}/status`, {
          method: 'PATCH',
          headers: { 'Content-Type': 'application/json', [state.csrf.headerName]: state.csrf.token },
          body: JSON.stringify({ status: select.value })
        });
        await refresh();
        notice(`Состояние счёта ${account.accountNumber} изменено.`);
      } catch (error) { notice(error.message, true); save.disabled = false; }
    });
    action.append(save);
    row.append(number, owner, balance, status, action);
    tbody.append(row);
  }
}

function renderOwnerOptions() {
  const select = byId('account-owner');
  const current = select.value;
  const clients = state.users.filter((user) => user.role === 'CLIENT' && user.enabled);
  writeOptions(select, clients.map((user) => [String(user.id), `${user.fullName} (${user.login})`]), current);
  byId('create-account-form').querySelector('button[type=submit]').disabled = !clients.length;
}

async function refresh() {
  const [me, users, accounts, csrf] = await Promise.all([
    api('/api/me'), api('/api/admin/users'), api('/api/admin/accounts'), api('/api/csrf')
  ]);
  state.me = me;
  state.users = users;
  state.accounts = accounts;
  state.csrf = csrf;
  byId('admin-name').textContent = me.fullName;
  byId('user-count').textContent = String(users.length);
  byId('account-count').textContent = String(accounts.length);
  byId('active-account-count').textContent = String(accounts.filter((account) => account.status === 'ACTIVE').length);
  renderUsers();
  renderAccounts();
  renderOwnerOptions();
}

byId('create-user-form').addEventListener('submit', async (event) => {
  event.preventDefault();
  const form = event.currentTarget;
  const button = form.querySelector('button[type=submit]');
  button.disabled = true;
  try {
    const user = await api('/api/admin/users', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json', [state.csrf.headerName]: state.csrf.token },
      body: JSON.stringify({
        fullName: byId('new-full-name').value.trim(),
        login: byId('new-login').value.trim(),
        password: byId('new-password').value
      })
    });
    form.reset();
    await refresh();
    byId('account-owner').value = String(user.id);
    notice(`Клиент ${user.login} создан. Теперь можно открыть ему счёт.`);
  } catch (error) { notice(error.message, true); }
  finally { button.disabled = false; }
});

byId('create-account-form').addEventListener('submit', async (event) => {
  event.preventDefault();
  const form = event.currentTarget;
  const button = form.querySelector('button[type=submit]');
  const amount = byId('opening-balance').value.trim().replace(',', '.');
  if (!/^\d+(\.\d{1,2})?$/.test(amount)) return notice('Укажите неотрицательный остаток с точностью до копеек.', true);
  button.disabled = true;
  try {
    const account = await api('/api/admin/accounts', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json', [state.csrf.headerName]: state.csrf.token },
      body: JSON.stringify({
        ownerId: Number(byId('account-owner').value),
        accountNumber: byId('new-account-number').value.trim(),
        openingBalance: amount
      })
    });
    form.reset();
    await refresh();
    notice(`Счёт ${account.accountNumber} создан для ${account.ownerLogin}.`);
  } catch (error) { notice(error.message, true); }
  finally { button.disabled = false; }
});

byId('refresh-button').addEventListener('click', () => refresh().then(() => notice('Данные обновлены.')).catch((error) => notice(error.message, true)));
byId('logout-button').addEventListener('click', async () => {
  try {
    await fetch('/logout', { method: 'POST', credentials: 'same-origin', headers: { [state.csrf.headerName]: state.csrf.token } });
  } finally { window.location.assign('/login'); }
});
refresh().catch((error) => notice(error.message, true));
