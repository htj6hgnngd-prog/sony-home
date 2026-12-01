import fs from 'node:fs';
import path from 'node:path';
import assert from 'node:assert/strict';
const root=path.resolve(process.argv[2]||'.');
const dict={
  "Home holds nine apps. Remove one first.": "На главном экране не более девяти приложений. Уберите одно.",
  "Home needs one app": "Оставьте хотя бы одно приложение",
  "Misty coast": "Туманный берег",
  "Fixed": "Без смены",
  "Each time Home opens": "При каждом открытии",
  "Every 5 minutes": "Каждые 5 минут",
  "Every 15 minutes": "Каждые 15 минут",
  "Every hour": "Каждый час",
  "Background": "Фон",
  "Layout": "Компоновка",
  "Apps": "Приложения",
  "Font": "Шрифт",
  "Home controls": "Управление",
  "Focus": "Выделение",
  "Material": "Материал",
  "24-hour": "24 часа",
  "12-hour": "12 часов",
  "Built-in": "Встроенные",
  "Dark": "Тёмный",
  "Light": "Светлый",
  "Photo": "Фото",
  "List": "Список",
  "Dock": "Панель",
  "Type": "Текст",
  "Glass": "Стекло",
  "Soft": "Мягкий",
  "Frost": "Матовый",
  "Clear tint": "Прозрачный",
  "Icons": "Иконки",
  "Icons and text": "Иконки и текст",
  "Text": "Текст",
  "Photo mode": "Фоторежим",
  "All apps": "Все приложения",
  "Arrange": "Упорядочить",
  "Settings": "Настройки",
  "Couldn’t save. Nothing changed.": "Не удалось сохранить. Изменений нет.",
  "Nothing to undo": "Нечего отменять",
  "Undo ": "Отменить ",
  "Undone: ": "Отменено: ",
  "Remove ": "Убрать ",
  "Restore ": "Вернуть ",
  "Add ": "Добавить ",
  " from Home": " с главного экрана",
  " to Home": " на главный экран",
  "Closed ": "Закрыто: ",
  "Back": "Назад",
  "The TV could not open this screen.": "Не удалось открыть этот экран.",
  "Could not read installed apps.": "Не удалось прочитать список приложений.",
  "Try again": "Повторить",
  "Apps on Home": "Приложения на главном",
  " is in Recently removed. OK puts it back.": " — в списке недавно убранных. OK возвращает.",
  " is on Home, position ": " — на главном экране, позиция ",
  " moved to position ": " — перемещено на позицию ",
  "Typography": "Типографика",
  " app": " прил.",
  " apps": " прил.",
  "TV settings": "Настройки ТВ",
  "Rotation": "Смена фото",
  "Remote buttons": "Кнопки пульта",
  "Both": "Оба",
  "Background type": "Тип фона",
  "Photo source": "Источник фото",
  "Bing photos appear after the first download.": "Фото Bing появятся после загрузки.",
  "Wallpaper": "Обои",
  "Choose Photo to use wallpaper and rotation.": "Выберите фон «Фото» для смены обоев.",
  "App display": "Вид приложений",
  "Clock": "Часы",
  "Focus style": "Стиль выделения",
  "Materials are available with a Photo background.": "Материалы доступны с фоном «Фото».",
  "Choose Glass focus or the Dock layout to use materials.": "Выберите стекло или панель для использования материалов.",
  "Choose Photo in Background to use rotation.": "Выберите фон «Фото» для смены обоев.",
  "Timed changes pause while Settings or another panel is open.": "Смена фото приостановлена, пока открыто меню.",
  "Picture, sound, network and inputs": "Изображение, звук, сеть и входы",
  "Previous launcher": "Предыдущий лаунчер",
  "Open the home screen you used before CleanFrame TV": "Открыть прежний главный экран",
  " button opens an app": " кнопка настроена",
  " buttons open apps": " кнопок настроено",
  "Open apps with buttons like Mi or Netflix": "Запуск приложений кнопками пульта",
  "Turn on remote buttons": "Включить кнопки пульта",
  "In Accessibility, turn on CleanFrame TV remote buttons": "Включите управление CleanFrame в специальных возможностях",
  "Assigned": "Назначено",
  "Opens ": "Открывает ",
  "More": "Ещё",
  "Add a button": "Добавить кнопку",
  "Press a button, then pick what it opens": "Нажмите кнопку и выберите приложение",
  "Wallpaper rotation": "Смена обоев",
  "Accessibility settings": "Специальные возможности",
  "Press a remote button": "Нажмите кнопку пульта",
  "Press the button you want to use, such as Mi or Netflix.": "Нажмите кнопку, которую хотите назначить.",
  "Arrows, OK, Back, Home, volume and power keep their jobs. Back cancels.": "Стрелки, OK, Назад, Home, громкость и питание не изменяются. Назад отменяет.",
  "Cancel": "Отмена",
  "Button ": "Кнопка ",
  "Not saved. OK tries again.": "Не сохранено. OK — повторить.",
  "Home is full": "Главный экран заполнен",
  "Add app": "Добавить приложение",
  "Choose what ": "Выберите, что кнопка ",
  " opens": " открывает",
  "Loading installed apps…": "Загрузка приложений…",
  "No installed apps found.": "Приложения не найдены.",
  "OK assigns it. Back keeps the current choice.": "OK назначает. Назад сохраняет прежний выбор.",
  " stays installed.": " остаётся установленным.",
  "Moving ": "Перемещение: ",
  ". OK places it, Back puts it back.": ". OK подтверждает, Назад отменяет.",
  "Undo": "Отменить",
  "Done": "Готово",
  " of ": " из ",
  "Remove from Home": "Убрать с главного",
  "Recently removed": "Недавно убранные",
  "Other installed apps": "Другие приложения",
  "Add to Home": "На главный экран",
  "No apps on Home": "На главном нет приложений",
  "Add apps": "Добавить приложения",
  "Not on Home": "Не на главном",
  "Then scroll": "Прокрутите ниже",
  "Open selected group": "Открыть раздел",
  "On Home": "На главном",
  "Loading ": "Загрузка: ",
  "your choice": "выбранного варианта",
  "Back cancels this change.": "Назад отменяет изменение.",
  "Couldn’t save this change.": "Не удалось сохранить изменение.",
  "Couldn’t load ": "Не удалось загрузить: ",
  "Couldn’t load this appearance.": "Не удалось загрузить оформление.",
  " Your current choice is kept.": " Текущий вариант сохранён.",
  "Return to ": "Вернуться: ",
  "Retry this change": "Повторить изменение",
  "Apply selected setting": "Применить настройку",
  "Choose a wallpaper": "Выбрать обои",
  "Choose a rotation interval": "Выбрать интервал",
  "Assign remote buttons": "Назначить кнопки",
  "Then press the remote button": "Затем нажмите кнопку пульта",
  "Change or remove this button": "Изменить или убрать назначение",
  "Open Accessibility settings": "Открыть специальные возможности",
  "Open on the TV": "Открыть на ТВ",
  "Preparing ": "Подготовка: ",
  "Applying ": "Применение: ",
  "Applied": "Применено",
  "Preview": "Предпросмотр",
  "Couldn’t save ": "Не удалось сохранить: ",
  "Return to Background": "Вернуться к фону",
  "Retry this photo": "Повторить загрузку фото",
  "Apply selected photo": "Применить фото",
  "Preview: opening apps needs the TV.": "Запуск доступен на телевизоре.",
  "The TV did not respond. Please try again.": "Телевизор не ответил. Повторите.",
  "This app is not installed.": "Приложение не установлено.",
  "Preview: closing apps needs the TV.": "Закрытие доступно на телевизоре.",
  "Preview: remote buttons need the TV.": "Назначение кнопок доступно на телевизоре.",
  "Unreadable app catalogue": "Не удалось прочитать каталог приложений",
  "This input is not available.": "Вход недоступен.",
  "Inputs can’t be closed.": "Вход нельзя закрыть.",
  "Turn on CleanFrame TV remote buttons in Accessibility settings first.": "Включите управление CleanFrame в специальных возможностях.",
  "This button can’t be assigned.": "Эту кнопку нельзя назначить."
};
const walls={
  "Misty coast": "Туманный берег",
  "Quiet cove": "Тихая бухта",
  "Forest mist": "Лесной туман",
  "Mountain valley": "Горная долина",
  "Desert stars": "Звёзды пустыни",
  "Blue peaks": "Синие вершины",
  "Bridge at dusk": "Мост в сумерках",
  "Sunlit ridges": "Солнечные хребты",
  "Golden hour": "Золотой час",
  "Sunlit summits": "Солнечные вершины",
  "Gold Coast dusk": "Сумерки на Золотом берегу",
  "Sydney Harbour": "Сиднейская гавань",
  "Amber hills": "Янтарные холмы",
  "Mint wave": "Мятная волна",
  "Alpine glow": "Альпийское сияние"
};
const file=p=>path.join(root,p);
const read=p=>fs.readFileSync(file(p),'utf8');
const put=(p,s)=>fs.writeFileSync(file(p),s);
function exact(s,a,b){assert.ok(s.includes(a),'Missing upstream anchor: '+a.slice(0,100));return s.split(a).join(b);}
function translate(s){
  for(const [a,b] of Object.entries(dict).sort((a,b)=>b[0].length-a[0].length)){
    // Only quoted labels and fragments, never action IDs, class names or package names.
    s=s.split("'"+a+"'").join("'"+b+"'");
    s=s.split('"'+a+'"').join('"'+b+'"');
    s=s.split('>'+a+'<').join('>'+b+'<');
  }
  return s;
}
let main=read('app/main.js');
main=exact(main,"font: pick(modern.font, LOOK_VALUES.font, 'manrope')","font: pick(modern.font, LOOK_VALUES.font, 'geist')");
main=exact(main,"var html = '<span class=\"clock\">' + clockHtml() + '</span>';","var html = '<span class=\"clock\">' + (S.photoMode ? clockText() : clockHtml()) + '</span>';\n    if (S.photoMode) {\n      var now = new Date();\n      var months = ['января','февраля','марта','апреля','мая','июня','июля','августа','сентября','октября','ноября','декабря'];\n      var days = ['Воскресенье','Понедельник','Вторник','Среда','Четверг','Пятница','Суббота'];\n      html += '<span class=\"photo-date\">' + days[now.getDay()] + ', ' + now.getDate() + ' ' + months[now.getMonth()] + '</span>';\n      setHTML(caption, html); return;\n    }");
main=exact(main,"return h + ':' + (m < 10 ? '0' : '') + m;","return (S.c && S.c.clock === '24' && h < 10 ? '0' : '') + h + ':' + (m < 10 ? '0' : '') + m;");
main=translate(main);
for(const [a,b] of Object.entries(dict)){
  if(a.length>=8) { main=main.split('>'+a+' ').join('>'+b+' '); }
}
main=main.replace('>On Home <','>На главном <').replace("'On Home <","'На главном <").replace('>Loading ', '>Загрузка: ');
put('app/main.js',main);
let device=read('app/device.js');
device=exact(device,"{ id: 'nintendoswitch', name: 'Nintendo Switch', input: /switch/i }","{ id: 'nintendoswitch', name: 'Nintendo Switch', input: /switch/i },\n    { id: 'browser', name: 'Браузер', packages: ['com.phlox.tvwebbrowser'] }");
device=exact(device,"/* No known brand installed:","// Preserve RUTUBE native icon and actual package ID.\n    var rt = list.filter(function (a) { return a.appId === 'ru.rutube.app.tv' || a.appId === 'ru.rutube.app'; })[0];\n    if (rt && !out.some(function(a){return a.appId===rt.appId;})) out.push({id:rt.appId,name:rt.name,mark:false,appId:rt.appId,icon:typeof rt.icon==='string'?rt.icon:''});\n    /* No known brand installed:");
device=exact(device,"appId: a.appId, name: a.name, brand: brandOf[a.appId]","appId: a.appId, name: a.appId === 'com.phlox.tvwebbrowser' ? 'Браузер' : a.name, brand: brandOf[a.appId]");
put('app/device.js',translate(device));
put('app/assets/icons/browser.svg','<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 24 24" fill="none" stroke="#fff" stroke-width="1.7" stroke-linecap="round"><title>Браузер</title><circle cx="12" cy="12" r="10"/><ellipse cx="12" cy="12" rx="4.6" ry="10"/><path d="M2 12h20M4.6 6.5h14.8M4.6 17.5h14.8"/></svg>\n');
let metrics=read('app/assets/icons/metrics.js');metrics=exact(metrics,'window.FrameIconMetrics = {','window.FrameIconMetrics = {"browser":{"n":240,"x":11,"y":11,"w":218,"h":218,"fill":0.32},');put('app/assets/icons/metrics.js',metrics);
let catalog=read('app/assets/wallpapers/catalog.js');for(const [a,b] of Object.entries(walls))catalog=exact(catalog,'"name": "'+a+'"','"name": "'+b+'"');put('app/assets/wallpapers/catalog.js',catalog);
let html=read('app/index.html');html=exact(html,'lang="en-AU"','lang="ru"');html=exact(html,'aria-label="Home controls"','aria-label="Управление"');html=exact(html,'aria-label="TV stage, 1920 by 1080. Click it, then use the arrow keys, Enter for OK and Escape for Back."','aria-label="Главный экран. Стрелки для перемещения, OK для выбора, Назад для возврата."');put('app/index.html',html);
let css=read('app/style.css');
css += '\n/* Russian adaptation: photo mode only. Keep every other layout untouched. */\n.stage.is-photo-mode .caption{left:50%;right:auto;top:50%;width:1600px;max-width:none;transform:translate(-50%,-50%);align-items:center;text-align:center;gap:14px;pointer-events:none}\n.stage.is-photo-mode .home .caption .clock{position:static;font-size:270px;line-height:1.04;font-weight:300;letter-spacing:-.04em;opacity:1;color:#fff;text-shadow:0 2px 9px rgba(0,0,0,.24);font-family:var(--font-display-family),Manrope,sans-serif}\n.stage.is-photo-mode .photo-date{color:#fff;font-size:44px;font-weight:400;line-height:1.25;font-family:var(--font-ui-family),Manrope,sans-serif;text-shadow:0 1px 5px rgba(0,0,0,.24)}\n.stage.is-photo-mode.bg-light .home .caption .clock,.stage.is-photo-mode.bg-light .photo-date{color:#222;text-shadow:none}\n.stage.is-photo-mode .photo-caption{display:none}\n';
put('app/style.css',css);
const native='android/app/src/main/java/io/github/mdrzn/cleanframetv/';
for(const p of ['Bridge.kt','AndroidCatalog.kt'])put(native+p,translate(read(native+p)));
let res=read('android/app/src/main/res/values/strings.xml');
res=exact(res,'CleanFrame TV remote buttons','Кнопки пульта CleanFrame TV');res=exact(res,'Opens the app you assigned when you press a remote button such as the Netflix or Mi key. It only acts on the buttons you assign; every other key press passes through unchanged and nothing is stored or sent anywhere.','Открывает выбранное приложение при нажатии назначенной кнопки пульта. Остальные кнопки работают как обычно. Данные не сохраняются и не отправляются.');res=exact(res,'>CleanFrame TV<','>CleanFrame TV RU<');put('android/app/src/main/res/values/strings.xml',res);
let gradle=read('android/app/build.gradle.kts');
gradle=exact(gradle,'applicationId = "io.github.mdrzn.cleanframetv"','applicationId = "io.github.mdrzn.cleanframetv.ru"');gradle=exact(gradle,'versionCode = 2','versionCode = 3');gradle=exact(gradle,'versionName = "0.2.0"','versionName = "0.2.1-ru"');put('android/app/build.gradle.kts',gradle);
// Namespace stays unchanged, so make component names explicit for the parallel package.
let manifest=read('android/app/src/main/AndroidManifest.xml');manifest=exact(manifest,'android:name=".HomeActivity"','android:name="io.github.mdrzn.cleanframetv.HomeActivity"');manifest=exact(manifest,'android:name=".KeyRemapService"','android:name="io.github.mdrzn.cleanframetv.KeyRemapService"');put('android/app/src/main/AndroidManifest.xml',manifest);
console.log('CleanFrame Russian source adaptation applied.');
