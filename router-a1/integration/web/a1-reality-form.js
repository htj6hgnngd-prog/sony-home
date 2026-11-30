'use strict';

const form = document.getElementById('reality-form');
const input = document.getElementById('reality-profile');
const result = document.getElementById('reality-result');
const submit = form.querySelector('button');

form.addEventListener('submit', async (event) => {
  event.preventDefault();
  submit.disabled = true;
  try {
    const profile = parseRealityInput(input.value, document.getElementById('reality-fragment').checked);
    const body = [
      profile.node, profile.port, profile.sni, profile.public_key, profile.short_id,
      profile.flow, profile.fragment ? '1' : '0', profile.uuid
    ].join('\n') + '\n';
    const response = await fetch('/a1_reality_save.cgi', {
      method: 'POST',
      credentials: 'same-origin',
      cache: 'no-store',
      headers: {'Content-Type': 'text/plain', 'X-A1-Reality': 'profile'},
      body
    });
    if (!response.ok || (await response.text()).trim() !== 'OK') throw new Error();
    input.value = '';
    result.textContent = 'Профиль сохранён. Подключение может занять до 15 секунд.';
  } catch {
    result.textContent = 'Профиль не принят. Проверьте формат и состояние HTTPS в LAN.';
  } finally {
    submit.disabled = false;
  }
});
