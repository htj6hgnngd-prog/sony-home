# Padavan V2 — аудит и план допуска (2026-12-02)

Базовый снимок исходников: 704442af85574432499944f68261cb5713981a5e. Только ASUS RT-N11P A1 / MT7620N / 32 МиБ RAM / 8 МиБ SPI NOR. Не изменять main, Flower Glass, другие аппаратные ревизии. Цель: один проверенный TRX, управление с iPhone, импорт 1–5 совместимых профилей или подписки, автономная маршрутизация и выбор сервера.

## Воспроизводимые свидетельства
- [Текущая интегрированная сборка](https://github.com/htj6hgnngd-prog/sony-home/actions/runs/46785289437): preflight и MIPS-клиент success; полный build в процессе на момент аудита. Артефакт 15558862417 — только клиент, не TRX.
- [Failover CI](https://github.com/htj6hgnngd-prog/sony-home/actions/runs/46785289523): success на том же SHA.
- [Предыдущая интегрированная сборка](https://github.com/htj6hgnngd-prog/sony-home/actions/runs/46777650152): success на 666f70a, артефакт 15555828206 — тестовый кандидат, не релиз.
- [Базовый Padavan](https://github.com/htj6hgnngd-prog/sony-home/actions/runs/46782283902): success, артефакт 15558023332 не является доказательством интеграции VPN V2.
- Preflight 143133683682: 12 decision tests; runtime, routing (4), health (5), profile rollback/privacy, migration, subscription (4), worker, HTTPS bootstrap, 10 endpoint guard cases, 22 parser + 5 Happ/FinalMask + 5 subscription checks, TRX integrity, kernel netns TPROXY/TLS/no-listener. Это программные испытания, не физический A1.
- Предыдущий QEMU результат (Linux 6.6 Malta) 1152 КиБ VmHWM клиента, не всей системы; 92 МиБ/мин не является измерением MT7620N. См. PROGRESS.md.

## Матрица требований
| Область | Состояние / пробел |
|---|---|
| VLESS TCP/RAW REALITY, Firefox, Vision/пустой flow, FinalMask | Код и тесты; реальный провайдер и Linux 3.4 на A1 не проверены |
| 5 слотов, ручной выбор, JSON/URI, HTTPS/Base64 списки | Код и тесты, атомарный rollback; неподдерживаемые записи отклоняют импорт |
| Обновление подписки | 6 ч, принудительно, CA/DNS pin, отсутствие flash-записей при неизменном списке; реальная подписка не проверена |
| Failover по отказу | Watchdog и runtime decision интегрированы; при неизвестном WAN/DNS/TLS/часах не считать отказом сервера |
| Failover по скорости | decision.sh реализует 3 медленных измерения, 25% улучшение или достижение цели, cooldown; a1-reality sample допускает лишь down/healthy/unknown, rate=0, target=8000. Измерение и передача speed не интегрированы |
| Маршрутизация | TPROXY IPv4 TCP, отдельные списки, Telegram CIDR; UDP и IPv6 не проксируются, известные назначения блокируются от прямого выхода. CDN/IP и DoH ограничивают полноту классификации |
| HTTPS, миграция, диагностика | Код и тесты; Safari предупреждает о self-signed сертификате, первоначальный HTTP до синхронизации времени, реальный браузер/аппарат не проверены |
| Сохранение | Профили 0600, автоматический выбор в RAM; проверка сохранения после настоящего отключения питания требуется |
| Wi-Fi, локализация, UX | Проверить фактические defaults/миграцию, вход, роутер без WAN, отображение пяти слотов, режимы, ошибки, Safari; полная русификация не доказана |
| Ресурсы и откат | TRX CRC/модель/граница SquashFS проверяемы; необходима физическая проверка полного RAM/CPU и безопасный recovery. Wi-Fi/iPhone recovery не подтверждён |

## Последовательность
1. Дать сборке исходников 704442a завершиться; скачать только интегрированный артефакт, сверить SHA, размер <= 0x770000, CRC, точную модель, границу и содержимое SquashFS, наличие всех последних компонентов. При ошибке исправлять её, не менять заведомо рабочие компоненты.
2. Скорость: до изменений добавить красные регрессии из контракта ниже, затем интегрировать измерение/decision; не отменять текущий build изменениями в watched paths.
3. UDP: установить совместимость клиента и сервера с UDP-транспортом, оценить RAM/flash; если не поддерживается, явно описать ограничение и не выдавать блокирование UDP за VPN. Проверить Telegram calls, DNS и fallback YouTube QUIC -> TCP.
4. Проверить маршрутизацию и UX: YouTube/Telegram/Instagram через VPN, Rutube и обычные сайты напрямую; Safari, профиль, обновление, перезагрузка, ошибки; исключения, DNS cache, отсутствие прямой утечки классифицированных адресов.
5. Интеграционный CI + packed TRX; аппаратный контроль ресурсов и реального трафика, разрыв WAN/серверов, восстановление питания, 24–72 ч нагрузки. Никаких секретов в git/CI.
6. Допуск только при наличии проверенного способа возврата с доступным оборудованием. Заводской образ и текущие настройки сохраняются; ASUS документирует проводной LAN. Не обещать Wi-Fi recovery и не выдавать тестовый образ за final.

## Контракт следующей реализации: скорость (тесты до кода)
Точки изменения: integration/a1-health (TLS probe), integration/a1-reality (sample/watch), failover/decision.sh (только если тест выявит дефект), failover/test_health.py, test_runtime.py, test_policy.py, test_health_netns.py. Сначала подтвердить возможности встроенного curl/BusyBox, ресурсный бюджет, публичный HTTPS endpoint с ограниченным телом и ожидаемым HTTP статусом; текущие HEAD probes не измеряют скорость. Не использовать прямой WAN/ICMP как измерение VPN. Не запускать пять процессов.

Acceptance cases:
- bounded streamed HTTPS body через действующий TPROXY source 127.0.0.2, CA+hostname; строгий лимит байтов и времени, без редиректов/сохранения тела; частичная/нулевая/невалидная выборка -> unknown, не 0 kbit/s;
- реальный transport rate вычисляется из полученных байтов и elapsed, handshake/latency отдельно; проверять source route/guard перед и после, не допускать прямой WAN;
- under low RAM, busy link, отсутствующей policy, WAN/DNS/TLS fault: пропустить elective speed test, не переключать сервер; health и hard-down работают независимо;
- auto sample speed carries validated kbit/s, active slot and matching generation; manual/off, subscription change and stale samples never change selected profile;
- 3 consecutive valid slow samples -> one trial; >= target or >=25% improvement -> keep; insufficient improvement -> return; unknown trial -> bounded timeout without fabricated sample; hard outage overrides trial hold; cooldown preserved;
- one server -> no switch; all unavailable -> bounded retry; no automatic flash writes; no throughput test while manual/off; no extra VPN process; report selected slot/reason without secrets;
- netns test proves probe actually traverses transparent listener and direct leak blocked; physical test calibrates target, overhead and playback impact. 8000 kbit/s in current sample is a placeholder not a verified target for A1.

Документ — рабочий аудит, не свидетельство выполнения оставшихся acceptance cases. Не отменяет текущий CI: путь router-a1/V2-ACCEPTANCE.md не совпадает с push paths интегрированной/базовой/decision сборок.

## Персональный образ: предустановка VPN (дополнение требований)
- Отдельный локальный этап персонализации проверенного TRX, без публикации UUID, URL подписки, профилей или персонального образа в Git/CI. Публичный образ не содержит секретов.
- Профили проверять строгим парсером и native --check-config, затем реальным проксированным HTTPS; не подменять gRPC/XHTTP/Hysteria2 на TCP и не менять fingerprint или FinalMask без отдельного теста. Из полученного набора шести профилей один соответствует текущему формату, один TCP требует дополнительной совместимости, четыре используют неподдерживаемый транспорт. Это статическая классификация, не доказательство доступности.
- На первом запуске персонального образа, если пользовательская конфигурация отсутствует, атомарно импортировать проверенный набор через существующий механизм batch/save и включить auto; сохранить существующие настройки при обновлении. Не перезаписывать позднейшие ручные изменения или удалённые пользователем профили на каждой загрузке. Предусмотреть отдельный явный сценарий для миграции старых профилей и отказа от персональных defaults.
- Тесты: пустое хранилище, повторная загрузка, имеющиеся профили, сбой сохранения/rollback, один и несколько серверов, отсутствие WAN, ручное отключение; подтвердить размер/CRC/модель персонального TRX после упаковки. Персонализация и аппаратная проверка пока не выполнены.

## UDP/XUDP: проверка закреплённого upstream
- Lite-client 9c51d11cdc9683a99d778d1b9c46830123782ea4 содержит VLESS UDP/XUDP, CLI `-u PORT` для прозрачного UDP и `-u PORT@HOST:PORT` для отдельного тестового назначения. HYSTERIA=0 не означает отсутствие VLESS UDP. См. https://github.com/socketboi/lite-client/blob/9c51d11cdc9683a99d778d1b9c46830123782ea4/src/cmd/lc-tunnel/main.c#L9029-L9070 .
- Интеграция A1 сейчас запускает только TCP listener, а LAN guard блокирует классифицированный UDP. Не включать UDP повсеместно до netns и resource gate. Сначала проверить MIPS CLI, затем UDP roundtrip с тестовым VLESS сервером, прозрачный режим с сохранением адреса/порта назначения и источника ответа, отказ без listener, локальные DNS и LAN, блокировку прямого выхода и отсутствие доступа к listener с WAN. Оставить UDP/443 заблокированным для обычного Vision и не менять flow без проверки сервера; TCP fallback YouTube обязателен.
- Проверить ограничение 16 суммарных сессий и расход RAM с несколькими одновременно активными UDP/TCP сессиями, освобождение памяти и socket timeout. Аппаратный Linux 3.4 и Telegram calls не подтверждены. Не выдавать наличие исходного кода за результат тестирования реального трафика.
