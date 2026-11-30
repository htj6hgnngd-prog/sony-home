<!doctype html>
<html lang="ru">
<meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1">
<title>A1 VPN</title>
<link rel="stylesheet" href="/bootstrap/css/bootstrap.min.css">
<main class="container">
<h1>VLESS REALITY</h1>
<p>Вставьте VLESS-ссылку или JSON Happ. Успешный импорт заменит сохранённый профиль.</p>
<form id="reality-form" autocomplete="off">
<label for="reality-profile">Профиль VPN</label>
<textarea id="reality-profile" rows="8" maxlength="16000" spellcheck="false" class="input-xxlarge" required></textarea>
<label><input id="reality-fragment" type="checkbox"> Фрагментация TLS ClientHello (для VLESS-ссылки)</label>
<button class="btn btn-primary" type="submit">Сохранить</button>
</form>
<p id="reality-result" role="status"></p>
<p><a href="/vpncli.asp">Настройки VPN Padavan</a></p>
</main>
<script src="/a1-reality-profile.js"></script>
<script src="/a1-reality-form.js"></script>
</html>
