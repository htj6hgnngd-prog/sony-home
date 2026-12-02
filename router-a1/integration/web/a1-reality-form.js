'use strict';

const form = document.getElementById('reality-form');
const input = document.getElementById('reality-profile');
const result = document.getElementById('reality-result');
const state = document.getElementById('reality-state');
const slots = document.getElementById('reality-slot');
const domains = document.getElementById('reality-domains');
const directDomains = document.getElementById('reality-direct-domains');
const buttons = [...form.querySelectorAll('button')];
document.getElementById('reality-diagnostics').addEventListener('click', async (event) => {
  const button = event.currentTarget;
  button.disabled = true;
  try {
    const report = await request('diagnostics', '');
    const url = URL.createObjectURL(new Blob([report + '\n'], {type: 'text/plain;charset=utf-8'}));
    const link = document.createElement('a');
    link.href = url;
    link.download = 'a1-diagnostics.txt';
    document.body.append(link);
    link.click();
    link.remove();
    setTimeout(() => URL.revokeObjectURL(url), 60000);
  } catch { result.textContent = 'Не удалось получить диагностику. Войдите в панель через локальный HTTPS.'; }
  finally { button.disabled = false; }
});
function profileRecord(p) {
  return [p.node, p.port, p.sni, p.public_key, p.short_id, p.flow, p.fragment ? '1' : '0', p.uuid].join('\n') + '\n';
}

async function request(path, body) {
  const response = await fetch('/a1_reality_' + path + '.cgi', {
    method: 'POST',
    credentials: 'same-origin',
    cache: 'no-store',
    headers: {'Content-Type': 'text/plain', 'X-A1-Reality': 'profile'},
    body
  });
  const reply = (await response.text()).trimEnd();
  if (!response.ok) throw new Error('Войдите в панель Padavan из локальной сети по HTTPS.');
  return reply;
}

async function refresh(includeDomains = false) {
  const status = await request('status', '');
  const lines = status.split('\n');
  const [active, token, mode] = lines.shift().split(' ');
  const saved = new Set();
  while (lines.length && lines[0]) saved.add(lines.shift());
  for (const option of slots.options) {
    option.textContent = 'Профиль ' + option.value +
      (option.value === active ? ' · выбран' : saved.has(option.value) ? ' · сохранён' : ' · пуст');
  }
  const [vpnList, directList, subscriptionToken] = lines.slice(1).join('\n').split('\n\n');
  const subscriptionLabels = {none:'Подписка не привязана.', saved:'Подписка сохранена, ожидается обновление.', pending:'Обновление поставлено в очередь.', updating:'Роутер загружает подписку.', ok:'Подписка обновлена.', fetch_error:'Не удалось загрузить подписку (HTTPS, DNS или сеть). Прежние профили сохранены.', parse_error:'В подписке нет поддерживаемых профилей. Прежние профили сохранены.', save_error:'Не удалось применить подписку. Прежние профили сохранены.'};
  document.getElementById('reality-subscription-status').textContent = subscriptionLabels[subscriptionToken] ?? '';
  if (includeDomains) {
    domains.value = vpnList ?? '';
    directDomains.value = directList ?? '';
  }
  const labels = {
    idle: 'VPN выключен.',
    retry: 'Клиент запускается или ждёт повторной попытки.',
    running: 'Клиент запущен. Выполняется проверка туннеля.',
    connected: 'VPN подключён: контрольный HTTPS-запрос через туннель прошёл.',
    degraded: 'Контрольные запросы через VPN не прошли. Прямой интернет доступен.',
    unknown: 'Состояние VPN неизвестно: проверка не дала достаточных данных.',
    policy_error: 'Маршрутизация не загрузилась. Клиент ждёт повторной попытки.'
  };
  state.textContent = (labels[token] ?? 'Состояние клиента неизвестно.') + (mode === 'auto' ? ' Автоматический режим.' : '');
}

const subscription = document.getElementById('reality-subscription');
const subscriptionChoices = document.getElementById('reality-subscription-choice');
const subscriptionLoad = document.getElementById('reality-load-subscription');
let subscriptionProfiles = [];
function importError(error) {
  const line = /^Unsupported subscription line (\d+)$/.exec(error.message);
  if (line) return 'Строка ' + line[1] + ': формат сервера или его параметры не поддерживаются. Профили не изменены.';
  if (error.message === 'Subscription has too many lines' ||
      error.message === 'Subscription has too many profiles' ||
      error.message === 'Subscription is too large' ||
      error.message === 'Unsupported subscription')
    return 'Список слишком велик: до 256 строк и 32 профилей, не более 64 КиБ. Профили не изменены.';
  return 'Некорректная HTTPS-подписка или список не содержит совместимых профилей.';
}

subscriptionLoad.addEventListener('click', async () => {
  subscriptionLoad.disabled = true;
  subscriptionChoices.hidden = true;
  const label = document.getElementById('reality-choice-label');
  label.hidden = true;
  subscriptionProfiles = [];
  subscriptionChoices.replaceChildren();
  try {
    const supplied = subscription.value.trim();
    if (supplied.startsWith('https://')) {
      if (await request('save', 'subscribe 0\n' + supplied + '\n') !== 'OK') throw new Error('Invalid URL');
      subscription.value = '';
      result.textContent = 'Роутер самостоятельно загрузит и проверит подписку. Прежние профили сохраняются до успешного импорта.';
      await refresh();
      return;
    }
    subscriptionProfiles = parseRealitySubscription(supplied);
    for (const [index, profile] of subscriptionProfiles.entries())
      subscriptionChoices.add(new Option(profile.label, String(index)));
    subscriptionChoices.hidden = false;
    label.hidden = false;
    input.value = subscriptionProfiles[0].link;
    subscription.value = '';
    result.textContent = 'Выберите сервер и сохраните его в один из пяти профилей.';
  } catch (error) {
    result.textContent = importError(error);
  } finally {
    subscriptionLoad.disabled = false;
  }
});

subscriptionChoices.addEventListener('change', () => {
  input.value = subscriptionProfiles[Number(subscriptionChoices.value)]?.link ?? '';
});

form.addEventListener('submit', async (event) => {
  event.preventDefault();
  const action = event.submitter?.value ?? 'save';
  for (const button of buttons) button.disabled = true;
  try {
    let body;
    if (action === 'subscription-refresh' || action === 'subscription-clear') {
      if (action === 'subscription-clear' && !window.confirm('Отвязать подписку, сохранив серверы?')) return;
      body = action + ' 0\n';
    } else if (action === 'batch' && subscription.value.trim().startsWith('https://')) {
      body = 'subscribe 0\n' + subscription.value.trim() + '\n';
    } else if (action === 'batch') {
      let profiles = subscriptionProfiles;
      if (!profiles.length) profiles = parseRealitySubscription(subscription.value);
      const records = [...new Set(profiles.map(item => profileRecord(parseRealityInput(item.link))))];
      if (!records.length) throw new Error('Empty list');
      const count = Math.min(5, records.length);
      if (!window.confirm('Заменить сохранённые профили? Будет импортировано ' + count +
          ' из ' + records.length + ' совместимых уникальных серверов.')) return;
      body = 'batch 0\n' + count + '\n' + records.slice(0, count).join('');
    } else if (action === 'save') {
      const p = parseRealityInput(input.value, document.getElementById('reality-fragment').checked);
      body = 'save ' + slots.value + '\n' + profileRecord(p);
    } else if (action === 'domains' || action === 'direct-domains') {
      body = action + ' 0\n' + (action === 'domains' ? domains : directDomains).value.trim().toLowerCase() + '\n';
    } else if (action === 'delete') {
      if (!window.confirm('Удалить выбранный профиль?')) return;
      body = 'delete ' + slots.value + '\n';
    } else {
      body = (action === 'auto' ? 'auto ' : 'select ') + (action === 'off' ? '0' : slots.value) + '\n';
    }
    const reply = await request('save', body);
    if (reply === 'INVALID') {
      result.textContent = 'Проверьте параметры профиля, домены или номер выбранного профиля.';
      return;
    }
    if (reply !== 'OK') {
      result.textContent = 'Ошибка сохранения или обновления DNS. Проверьте состояние и повторите.';
      return;
    }
    if (action === 'save' || action === 'batch') input.value = '';
    if (action === 'batch') { subscription.value = ''; subscriptionProfiles = []; subscriptionChoices.replaceChildren(); subscriptionChoices.hidden = true; document.getElementById('reality-choice-label').hidden = true; }
    result.textContent = action === 'save'
      ? 'Профиль сохранён. Чтобы включить VPN, выберите «Включить выбранный».'
      : 'Настройки приняты. Изменение подключения может занять до 15 секунд.';
    await refresh(action === 'domains' || action === 'direct-domains');
  } catch (error) {
    result.textContent = error.message === 'Войдите в панель Padavan из локальной сети по HTTPS.'
      ? error.message : importError(error);
  } finally {
    for (const button of buttons) button.disabled = false;
  }
});

refresh(true).catch(error => { state.textContent = error.message; });
setInterval(() => {
  if (!document.hidden) refresh().catch(() => { state.textContent = 'Панель роутера недоступна.'; });
}, 15000);
