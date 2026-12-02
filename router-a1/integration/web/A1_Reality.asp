<!doctype html>
<html lang="ru">
<meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1">
<title>A1 VPN</title>
<link rel="stylesheet" href="/bootstrap/css/bootstrap.min.css">
<main class="container">
<h1>VLESS REALITY</h1>
<form id="reality-form" autocomplete="off">
<label for="reality-slot">Профиль</label>
<select id="reality-slot">
<option value="1">Профиль 1</option><option value="2">Профиль 2</option>
<option value="3">Профиль 3</option><option value="4">Профиль 4</option>
<option value="5">Профиль 5</option>
</select>
<label for="reality-profile">VLESS-ссылка или JSON</label>
<textarea id="reality-profile" rows="6" maxlength="16000" spellcheck="false" class="input-xxlarge"></textarea>
<div><label for="reality-subscription">HTTPS-подписка или список VLESS-ссылок</label>
<textarea id="reality-subscription" rows="2" maxlength="16000" spellcheck="false" class="input-xxlarge"></textarea>
<button type="button" class="btn" id="reality-load-subscription">Импортировать URL / открыть список</button>
<button type="submit" class="btn btn-primary" value="batch">Заменить список (до 5 серверов) и подключить</button>
<button type="submit" class="btn" value="subscription-refresh">Обновить подписку</button>
<button type="submit" class="btn" value="subscription-clear">Отвязать подписку</button>
<p id="reality-subscription-status" role="status"></p>
<label for="reality-subscription-choice" id="reality-choice-label" hidden>Совместимые серверы</label>
<select id="reality-subscription-choice" hidden></select></div>
<label><input id="reality-fragment" type="checkbox"> Фрагментация TLS ClientHello для VLESS-ссылки</label>
<button class="btn btn-primary" type="submit" value="save">Сохранить</button>
<button class="btn" type="submit" value="activate">Включить выбранный</button>
<button class="btn" type="submit" value="auto">Автоматический режим</button>
<button class="btn" type="submit" value="off">Выключить VPN</button>
<button class="btn" type="submit" value="delete">Удалить выбранный</button>
<h2>Домены через VPN</h2>
<label for="reality-domains">Один домен на строку</label>
<textarea id="reality-domains" rows="7" maxlength="2048" spellcheck="false" class="input-xxlarge"></textarea>
<button class="btn" type="submit" value="domains">Сохранить домены VPN</button>
<h2>Домены напрямую</h2>
<label for="reality-direct-domains">Явные исключения имеют приоритет над VPN</label>
<textarea id="reality-direct-domains" rows="7" maxlength="2048" spellcheck="false" class="input-xxlarge"></textarea>
<button class="btn" type="submit" value="direct-domains">Сохранить исключения</button>
</form>
<p id="reality-state" role="status"></p>
<p id="reality-result" role="status"></p>
<button type="button" class="btn" id="reality-diagnostics">Скачать обезличенную диагностику</button>
<p><a href="/vpncli.asp">Настройки VPN Padavan</a></p>
</main>
<script src="/a1-reality-profile.js"></script>
<script src="/a1-reality-form.js"></script>
</html>
