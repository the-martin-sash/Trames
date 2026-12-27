<p align="center">
  <img src="imgs/trames-logo.png" alt="Trames" width="160">
</p>

<h1 align="center">Trames</h1>

<p align="center">
  VPN-клиент для Android, который собирает в одном приложении протоколы для
  обхода блокировок: Xray, Hysteria 2, AmneziaWG, Cloudflare WARP (включая
  MASQUE), Opera Proxy, DNS-туннели, Tor и туннель через облачное хранилище.
  Подключения можно соединять в цепочки.
</p>

<p align="center">
  <a href="https://github.com/the-martin-sash/Trames/releases">Скачать</a> ·
  <a href="#возможности">Возможности</a> ·
  <a href="#цепочки">Цепочки</a> ·
  <a href="#протоколы-и-транспорты">Протоколы</a> ·
  <a href="#благодарности-и-лицензии">Благодарности</a>
</p>

> Trames — модифицированная версия [SlipNet](https://github.com/anonvector/SlipNet)
> (автор — Anonvector), распространяется под той же лицензией AGPL-3.0. Это
> отдельный проект, а не официальный SlipNet: об ошибках Trames пишите сюда, а не
> авторам SlipNet. Trames ставится рядом со SlipNet (свой идентификатор
> `app.trames`). Исходный README SlipNet сохранён в
> [docs/SLIPNET_README.md](docs/SLIPNET_README.md).

## Возможности

**Подключения**

- Все популярные протоколы прокси-серверов — VLESS, VMess, Trojan,
  Shadowsocks и Hysteria 2 — через официальные ядра Xray-core и Hysteria 2.
- WireGuard и AmneziaWG всех версий (1.0 – 3.x) с настройкой маскировки
  первых пакетов.
- Бесплатный Cloudflare WARP в двух вариантах: AmneziaWG и MASQUE.
- DNS-туннели SlipNet, SSH, NaiveProxy, Tor и SOCKS5 — для случаев, когда
  обычные протоколы не проходят.
- XDRIVE: VLESS, у которого данные идут через файлы в облачном хранилище
  (S3, Яндекс Диск, Google Drive) — работает там, где открыты только
  «белые списки».
- Opera Proxy: бесплатные серверы браузера Opera, без аккаунта и своего сервера.
- [Цепочки](#цепочки): одно подключение поверх другого.

**Автоматика**

- Автовыбор: приложение проверяет подключения и выбирает самое быстрое из
  работающих, а если ни одно не работает — переходит на запасные (DNS-туннели,
  XDRIVE, Opera Proxy).
- «Честное» подключено: для Xray, Hysteria 2, AmneziaWG, WARP, Opera Proxy и
  любых цепочек статус «Подключено» показывается только после настоящего
  запроса через туннель.
- Переподключение при обрыве, смене сети и выходе из сна; для MASQUE —
  запасные порты и HTTP/2, повторные попытки до 10 минут.
- Простаивающий туннель этих ядер не рвётся: перед отключением приложение
  проверяет его контрольным запросом.

**Импорт**

- Меню «Добавить»: из буфера обмена, файла (`.conf`, `.json`, `.txt`) или
  QR-кода — тип определяется сам; или по типу: ссылка, подписка, AmneziaWG,
  XDRIVE, WARP, DNS-туннели и другие.
- Подписки 3x-ui, Marzban, Remnawave и любые другие в виде списка ссылок, с
  обновлением.
- Ключи AmneziaVPN `vpn://`, конфиги `.conf`, JSON-конфиги Xray (в том числе из
  панелей), `config.json` usque.

**Cloudflare WARP**

- Регистрация аккаунта в один клик. Если Cloudflare заблокирован, Trames сам
  перебирает пути: новый адрес (`api.devices.cloudflare.com`), старый, старый с
  DNS-over-HTTPS, оба с именем сайта, разрезанным на два пакета, уже подключённый
  VPN, временный профиль, Opera Proxy.
- Сканер эндпоинтов для AmneziaWG и MASQUE: проверка настоящим подключением.
- Маскировка AmneziaWG (CPS, пакеты I1–I5): QUIC, STUN, DTLS, SIP, DNS и др.,
  плюс готовые наборы мусорных пакетов.
- MASQUE: HTTP/3 (QUIC) или HTTP/2 (TCP), свой SNI и порт, IPv6, обмен ключами
  P-256 или пост-квантовый с автоматическим откатом.

**Opera Proxy**

- Бесплатные серверы браузера Opera без регистрации, отдельным профилем.
- Свои настройки: регион, выбор сервера, SNI, адрес API и прокси. Если SNI не
  задан, Trames сам пробует без имени, затем `yandex.ru`, `ozon.ru` и `wb.ru`.
  На поиск рабочего пути уходит не больше минуты, найденный запоминается.
- Некоторые сети не пропускают сами серверы Opera. Trames скажет об этом прямо;
  тогда может помочь цепочка WARP MASQUE → Opera Proxy.
- Только TCP: звонки в мессенджерах и часть игр через него не работают. DNS идёт
  внутри туннеля.

**Прочее**

- Русский и английский интерфейс.
- IPv6 через туннель.
- Раздельное туннелирование по приложениям, kill switch, режим «только прокси»
  (локальный SOCKS5 без VPN), плитка в шторке, автоподключение при загрузке.
- Проверка обновлений в приложении.

## Цепочки

Цепочка — от двух до четырёх подключений одно поверх другого. Первый слой
соединяется с интернетом, сайты видят адрес последнего.

| Цепочка | Зачем |
|---|---|
| WARP MASQUE → свой сервер | дойти до сервера, если его адрес заблокирован; сайты видят адрес сервера |
| Свой сервер → WARP MASQUE | сайты видят адрес Cloudflare, оператор — только ваш сервер |

После обрыва или смены сети цепочка восстанавливается целиком. Ограничения:

- AmneziaWG, Hysteria 2, MASQUE по HTTP/3, mKCP и XHTTP по HTTP/3 работают по
  UDP, поэтому слой перед ними должен его пропускать: Xray, Hysteria 2,
  AmneziaWG или WARP MASQUE. Иначе приложение подскажет, что поменять.
- WARP MASQUE в цепочке может быть только один.
- Hysteria 2 вторым слоем и дальше использует один порт, без смены портов.

## Протоколы и транспорты

| Протокол | Транспорты и защита | Ядро |
|---|---|---|
| VLESS | TCP (RAW), WebSocket, gRPC, XHTTP (SplitHTTP), HTTPUpgrade, mKCP, XDRIVE; TLS, REALITY, XTLS Vision | Xray-core |
| VMess | TCP, WebSocket, gRPC, XHTTP, HTTPUpgrade, mKCP; TLS | Xray-core |
| Trojan | TCP, WebSocket, gRPC, XHTTP, HTTPUpgrade; TLS, REALITY | Xray-core |
| Shadowsocks | TCP/UDP, в т.ч. Shadowsocks 2022 | Xray-core |
| Hysteria 2 | QUIC; обфускация Salamander | Hysteria 2 |
| WireGuard / AmneziaWG | UDP; маскировка Jc/Jmin/Jmax, S1–S4, H1–H4, I1–I5 | amneziawg-go |
| WARP (AmneziaWG) | UDP; маски CPS, сканер эндпоинтов | amneziawg-go |
| WARP MASQUE | HTTP/3 (QUIC) или HTTP/2 (TCP); SNI, порт, P-256 или X25519MLKEM768 | usque; в цепочке после другого слоя — Xray-core |
| Opera Proxy | HTTPS-прокси Opera (только TCP); регион, SNI | opera-proxy + Xray-core |
| XDRIVE | VLESS через S3 (Yandex Object Storage, VK Cloud и др.), Яндекс Диск (WebDAV), Google Drive, свой шаблон API. Для Яндекс Диска, Google Drive и шаблона на сервере нужен Xray 26.12.22 или новее | Xray-core |
| DNSTT, NoizDNS, VayDNS | DNS (UDP, DoT, DoH); KCP + Noise; по желанию поверх SSH | SlipNet |
| Soar | DNS через все резолверы сразу, TCP/53; по желанию поверх SSH | SlipNet (Soar) |
| Slipstream | QUIC поверх DNS; по желанию поверх SSH | SlipNet (slipstream) |
| SSH | напрямую, через TLS (SNI), WebSocket, HTTP CONNECT; payload | SlipNet |
| NaiveProxy | HTTPS с отпечатком Chrome; по желанию поверх SSH | SlipNet (NaiveProxy) |
| Tor | Snowflake, obfs4, Meek, свои мосты | SlipNet (Tor) |
| DoH | только DNS через HTTPS | SlipNet |
| SOCKS5 | внешний SOCKS5-прокси | SlipNet |

Трафик приложений попадает в ядро через [hev-socks5-tunnel](https://github.com/heiher/hev-socks5-tunnel)
(TCP и UDP). Ядра — неизменённые официальные сборки Xray-core и Hysteria 2
(CI скачивает их и сверяет SHA-256) и собранные в CI из исходников
amneziawg-go, usque и opera-proxy (последним двум — небольшие патчи, они лежат
в `tools/usque/` и `tools/opera/`).

## Установка

> Стабильного релиза пока нет: на странице Releases лежат тестовые сборки.
> Берите самую новую. О тестовых сборках приложение само не сообщает.

Сборки — на странице [Releases](https://github.com/the-martin-sash/Trames/releases):

- `arm64-v8a` — большинство современных телефонов;
- `armeabi-v7a` — старые 32-битные;
- `x86_64` — эмуляторы и Chromebook;
- `universal` — если не уверены.

Нужен Android 7.0 или новее. Все сборки подписаны одним ключом, поэтому новые
версии ставятся поверх старых.

## Сборка из исходников

Как у SlipNet (JDK 21, Android SDK, NDK, Rust, Go), плюс скрипты Trames:
`tools/cores/fetch-cores.sh` (Xray, Hysteria 2), `awg-helper/` (AmneziaWG),
`tools/usque/build-core.sh` (MASQUE), `tools/opera/build-core.sh` (Opera Proxy).
Порядок шагов — в
[.github/workflows/build.yml](.github/workflows/build.yml).

## Благодарности и лицензии

Trames распространяется под [GNU AGPL-3.0](LICENSE), как и SlipNet. Приложение
построено на работе этих проектов:

| Проект | Что даёт Trames | Лицензия |
|---|---|---|
| [SlipNet](https://github.com/anonvector/SlipNet) — Anonvector | основа приложения, DNS-туннели, SSH, NaiveProxy, Tor, сканер DNS | AGPL-3.0 |
| [Xray-core](https://github.com/XTLS/Xray-core) — Project X | VLESS, VMess, Trojan, Shadowsocks, REALITY, XHTTP, XDRIVE | MPL-2.0 |
| [Hysteria](https://github.com/apernet/hysteria) — apernet | Hysteria 2 | MIT |
| [amneziawg-go](https://github.com/amnezia-vpn/amneziawg-go) — Amnezia | WireGuard и AmneziaWG | MIT |
| [usque](https://github.com/Diniboy1123/usque) — Diniboy1123 | WARP MASQUE | MIT |
| [opera-proxy](https://github.com/Alexey71/opera-proxy) — Snawoot, Alexey71 | Opera Proxy | MIT |
| [hev-socks5-tunnel](https://github.com/heiher/hev-socks5-tunnel) — heiher | TUN → SOCKS5 | MIT |
| [wgcf](https://github.com/ViRb3/wgcf) — ViRb3 | регистрация WARP (идея) | MIT |
| [warpscout](https://github.com/vernette/warpscout) — vernette | сканер эндпоинтов WARP (идея) | MIT |
| [dnstt](https://www.bamsoftware.com/software/dnstt/) — David Fifield | DNS-туннель | CC0 (копия SlipNet — AGPL-3.0) |
| [slipstream-rust](https://github.com/Mygod/slipstream-rust) — Mygod, [slipstream-rust-plus](https://github.com/Fox-Fig/slipstream-rust-plus) — Fox-Fig | Slipstream | GPL-3.0 |
| [VayDNS](https://github.com/net2share/vaydns) — net2share | VayDNS | CC0 |
| [Soar](https://github.com/getlantern/soar) — Lantern | Soar | Apache-2.0 |
| [NaiveProxy](https://github.com/klzgrad/naiveproxy) — klzgrad | NaiveProxy | BSD-3-Clause |
| [Tor](https://www.torproject.org/), [Snowflake](https://gitlab.torproject.org/tpo/anti-censorship/pluggable-transports/snowflake), [lyrebird](https://gitlab.torproject.org/tpo/anti-censorship/pluggable-transports/lyrebird) | Tor и мосты | BSD-3-Clause |

Отдельное спасибо авторам SlipNet: без их приложения Trames бы не было.

Trames — инструмент для свободного доступа к информации. Он ничего не атакует
и работает только на устройстве пользователя.
