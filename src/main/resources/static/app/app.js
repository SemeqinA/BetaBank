const state = { me: null, accounts: [], transfers: [], csrf: null, pending: null };
const byId = (id) => document.getElementById(id);
const rubles = (value) => new Intl.NumberFormat('ru-RU', { style: 'currency', currency: 'RUB' }).format(Number(value));
const dateTime = (value) => new Intl.DateTimeFormat('ru-RU', { dateStyle: 'medium', timeStyle: 'short' }).format(new Date(value));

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

function setNotice(element, message, isError = false) {
  element.textContent = message;
  element.classList.toggle('error', isError);
  element.hidden = !message;
}

function accountLabel(account) {
  return `${account.accountNumber.slice(0, 4)} •••• ${account.accountNumber.slice(-4)}`;
}

function renderAccounts() {
  const list = byId('account-list');
  const select = byId('source-account');
  list.replaceChildren();
  select.replaceChildren();
  byId('account-count').textContent = String(state.accounts.length);
  const total = state.accounts.reduce((sum, account) => sum + Number(account.balance), 0);
  byId('total-balance').textContent = rubles(total);

  if (!state.accounts.length) {
    const empty = document.createElement('p');
    empty.className = 'empty-state';
    empty.textContent = 'Счетов пока нет.';
    list.append(empty);
  }

  for (const account of state.accounts) {
    const card = document.createElement('article');
    card.className = 'account-card';
    const top = document.createElement('div');
    top.className = 'account-top';
    const label = document.createElement('span');
    label.className = 'account-label';
    label.textContent = 'Текущий счёт · RUB';
    const status = document.createElement('span');
    status.className = `status ${account.status.toLowerCase()}`;
    status.textContent = account.status === 'ACTIVE' ? 'Активен' : account.status === 'BLOCKED' ? 'Заблокирован' : 'Закрыт';
    top.append(label, status);

    const balance = document.createElement('strong');
    balance.className = 'account-balance';
    balance.textContent = rubles(account.balance);
    const number = document.createElement('p');
    number.className = 'account-number';
    number.textContent = accountLabel(account);
    number.title = account.accountNumber;
    const actions = document.createElement('div');
    actions.className = 'account-actions';
    const copy = document.createElement('button');
    copy.type = 'button';
    copy.textContent = 'Скопировать номер';
    copy.addEventListener('click', async () => {
      try {
        await navigator.clipboard.writeText(account.accountNumber);
        copy.textContent = 'Скопировано';
        setTimeout(() => { copy.textContent = 'Скопировать номер'; }, 1800);
      } catch { setNotice(byId('page-error'), 'Не удалось скопировать номер счёта.', true); }
    });
    actions.append(copy);
    if (account.status === 'ACTIVE') {
      const receive = document.createElement('button');
      receive.type = 'button';
      receive.textContent = 'Перевести сюда';
      receive.addEventListener('click', () => {
        byId('target-account').value = account.accountNumber;
        byId('transfer').scrollIntoView({ behavior: 'smooth' });
        byId('amount').focus({ preventScroll: true });
      });
      actions.append(receive);
      const option = document.createElement('option');
      option.value = String(account.id);
      option.textContent = `${accountLabel(account)} — ${rubles(account.balance)}`;
      select.append(option);
    }
    card.append(top, balance, number, actions);
    list.append(card);
  }
  byId('transfer-button').disabled = !select.options.length;
}

function renderHistory() {
  const list = byId('history-list');
  list.replaceChildren();
  if (!state.transfers.length) {
    const empty = document.createElement('p');
    empty.className = 'empty-state';
    empty.textContent = 'Операций пока нет. Первый перевод появится здесь.';
    list.append(empty);
    return;
  }
  for (const transfer of state.transfers) {
    const item = document.createElement('article');
    item.className = 'history-item';
    const rejected = transfer.status === 'REJECTED';
    const incoming = transfer.direction === 'INCOMING';
    const icon = document.createElement('span');
    icon.className = `history-icon ${rejected ? 'rejected' : incoming ? 'incoming' : ''}`;
    icon.textContent = rejected ? '!' : incoming ? '↙' : '↗';
    const info = document.createElement('div');
    info.className = 'history-info';
    const title = document.createElement('strong');
    title.textContent = rejected ? 'Перевод отклонён' : incoming ? 'Входящий перевод' : 'Исходящий перевод';
    const detail = document.createElement('small');
    const relatedId = incoming ? transfer.sourceAccountId : transfer.targetAccountId;
    const related = state.accounts.find((account) => account.id === relatedId);
    detail.textContent = `${dateTime(transfer.createdAt)} · ${related ? accountLabel(related) : `Счёт #${relatedId}`}`;
    info.append(title, detail);
    const amount = document.createElement('div');
    amount.className = `history-amount ${rejected ? 'rejected' : incoming ? 'incoming' : ''}`;
    amount.textContent = `${rejected ? '' : incoming ? '+' : '−'}${rubles(transfer.amount)}`;
    const status = document.createElement('small');
    status.textContent = rejected ? (transfer.rejectionReason === 'Insufficient funds' ? 'Недостаточно средств' : 'Отклонён') : 'Выполнен';
    amount.append(status);
    item.append(icon, info, amount);
    list.append(item);
  }
}

async function refresh() {
  const [me, accounts, transfers, csrf] = await Promise.all([
    api('/api/me'), api('/api/accounts'), api('/api/transfers'), api('/api/csrf')
  ]);
  state.me = me;
  state.accounts = accounts;
  state.transfers = transfers;
  state.csrf = csrf;
  byId('user-name').textContent = me.fullName;
  renderAccounts();
  renderHistory();
  setNotice(byId('page-error'), '');
}

async function submitTransfer(event) {
  event.preventDefault();
  const sourceAccountId = Number(byId('source-account').value);
  const targetAccountNumber = byId('target-account').value.trim();
  const amount = byId('amount').value.trim().replace(',', '.');
  const message = byId('transfer-message');
  if (!/^\d{20}$/.test(targetAccountNumber)) return setNotice(message, 'Номер счёта должен содержать 20 цифр.', true);
  if (!/^\d+(\.\d{1,2})?$/.test(amount) || Number(amount) <= 0) return setNotice(message, 'Укажите положительную сумму с точностью до копеек.', true);
  const signature = `${sourceAccountId}|${targetAccountNumber}|${amount}`;
  if (state.pending?.signature !== signature) state.pending = { signature, key: crypto.randomUUID() };
  const button = byId('transfer-button');
  button.disabled = true;
  button.textContent = 'Выполняем перевод...';
  setNotice(message, '');
  try {
    const result = await api('/api/transfers', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json', [state.csrf.headerName]: state.csrf.token },
      body: JSON.stringify({ sourceAccountId, targetAccountNumber, amount, idempotencyKey: state.pending.key })
    });
    state.pending = null;
    await refresh();
    if (result.status === 'COMPLETED') {
      byId('amount').value = '';
      setNotice(message, `Перевод на ${rubles(result.amount)} выполнен.`);
    } else {
      setNotice(message, result.rejectionReason === 'Insufficient funds' ? 'Недостаточно средств для перевода.' : 'Перевод отклонён: счёт недоступен.', true);
    }
  } catch (error) {
    setNotice(message, `${error.message}. Повторите запрос с теми же данными, чтобы проверить результат.`, true);
  } finally {
    button.disabled = !byId('source-account').options.length;
    button.innerHTML = 'Перевести деньги <span aria-hidden="true">→</span>';
  }
}

byId('transfer-form').addEventListener('submit', submitTransfer);
byId('refresh-button').addEventListener('click', () => refresh().catch((error) => setNotice(byId('page-error'), error.message, true)));
byId('logout-button').addEventListener('click', async () => {
  try {
    await fetch('/logout', { method: 'POST', credentials: 'same-origin', headers: { [state.csrf.headerName]: state.csrf.token } });
  } finally { window.location.assign('/login'); }
});
refresh().catch((error) => setNotice(byId('page-error'), error.message, true));
