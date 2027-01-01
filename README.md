<div align="center">

<img src="assets/deck-icon.svg" width="112" height="112" alt="Deck Icon" />

# Deck

**Минималистичный OLED-терминал для Android с AI-ассистентом, файловым менеджером, Git-панелью, SFTP-редактором и Wi-Fi сервером**

<p>
  <a href="https://github.com/djavid-bot/Deck/releases/latest">
    <img src="https://img.shields.io/github/v/release/djavid-bot/Deck?style=flat-square&label=release&color=ffffff&labelColor=18181b" alt="Latest Release" />
  </a>
  <img src="https://img.shields.io/badge/Android-7.0%2B-ffffff?style=flat-square&labelColor=18181b" alt="Android 7.0+" />
  <img src="https://img.shields.io/badge/Kotlin-2.0-ffffff?style=flat-square&labelColor=18181b" alt="Kotlin 2.0" />
  <img src="https://img.shields.io/badge/UI-Jetpack%20Compose-ffffff?style=flat-square&labelColor=18181b" alt="Jetpack Compose" />
  <a href="LICENSE">
    <img src="https://img.shields.io/github/license/djavid-bot/Deck?style=flat-square&color=ffffff&labelColor=18181b" alt="License" />
  </a>
</p>

<p>
  <a href="https://github.com/djavid-bot/Deck/releases/latest"><strong>Скачать APK</strong></a>
  &nbsp;·&nbsp;
  <a href="#скриншоты">Скриншоты</a>
  &nbsp;·&nbsp;
  <a href="#возможности">Возможности</a>
  &nbsp;·&nbsp;
  <a href="#установка-и-обновление">Установка</a>
  &nbsp;·&nbsp;
  <a href="#стек-и-архитектура">Архитектура</a>
  &nbsp;·&nbsp;
  <a href="#история-версий">История версий</a>
</p>

</div>

---

**Deck** (`com.deck.terminal`) построен поверх движка `termux/termux-app`, но спроектирован с нуля под удобную работу с экрана телефона: чисто чёрный `#000000` OLED-интерфейс, быстрые вкладки без консольной рутины и всё необходимое для разработки и администрирования в одном приложении.

## Скриншоты

<div align="center">
<table>
  <tr>
    <td align="center">
      <img src="assets/screenshots/terminal.jpg" width="190" alt="Терминал Deck" /><br />
      <sub><b>Терминал</b></sub>
    </td>
    <td align="center">
      <img src="assets/screenshots/files-git.jpg" width="190" alt="Файлы и Git-панель" /><br />
      <sub><b>Файлы и Git</b></sub>
    </td>
    <td align="center">
      <img src="assets/screenshots/ai.jpg" width="190" alt="AI-ассистент" /><br />
      <sub><b>AI-ассистент</b></sub>
    </td>
    <td align="center">
      <img src="assets/screenshots/sys.jpg" width="190" alt="Системный монитор SYS" /><br />
      <sub><b>SYS и PKG</b></sub>
    </td>
  </tr>
</table>
</div>

## Возможности

| Раздел | Что внутри |
| :--- | :--- |
| **`>_` Терминал** | Мультисессии, `proot` + изолированный `apt`/`bash`, фоновый сервис с `WAKE`, `ExtraKeysBar`, плавный ввод со скользящим курсором, настройка шрифта (включая щипок двумя пальцами) и стиля курсора. |
| **`AI` Ассистент** | Встроенный чат с поддержкой **Gemini**, **OpenRouter**, **OpenAI**, **Groq** и локального **Ollama**. Кнопка **«⚡ Разобрать ошибку»** забирает последние 50 строк терминала и сразу выдаёт готовую команду-фикс с кнопками `▶ Выполнить` и `Вставить`. |
| **`HIST` и `LOG`** | **`HIST`** — мгновенный поиск по истории команд без дублей. **`LOG`** (Output Inspector) — построчное копирование, поиск по буферу вывода и автоопределение ссылок (`http`/`https`/`localhost`). |
| **`~/` Файлы и редактор** | Быстрый доступ к `~ Home`, `/sdcard`, `Загрузки` и `usr`. Копирование/перемещение между каталогами, упаковка в `.zip` и распаковка `.zip` / `.tar.*`, `chmod +x`, системный `Share`. Редактор кода с подсветкой синтаксиса, `Undo/Redo`, поиском и запуском скриптов (`▶ Run`). |
| **`GIT` Панель** | Автоопределение репозиториев во вкладке «Файлы»: текущая ветка, счётчик изменений, цветной просмотр `git diff`, `Commit`, `Pull`, `Push` и лента последних коммитов. |
| **`WI-FI` Сервер** | Встроенный локальный HTTP-сервер на Kotlin для раздачи текущей папки в браузер на ПК или другом устройстве — скачивание и загрузка файлов по Wi-Fi без кабеля и сторонних пакетов. |
| **`#` Команды, `PKG` и `SYS`** | Библиотека макросов по категориям (`ENTER` / `ВСТАВКА`), визуальный менеджер пакетов **`PKG`** (`apt`/`dpkg` + `Upgrade`) и системный монитор **`SYS`** (RAM, хранилище, локальный IP и список процессов с кнопкой `Kill`). |
| **`@` SSH и SFTP** | Профили серверов, генерация и копирование `ed25519`-ключей, подключение в отдельной вкладке и **удалённый файловый менеджер + редактор по SFTP** (`mwiede/jsch`) для правки конфигов прямо на VPS. |
| **`⚙` Бэкап** | Экспорт и восстановление всех настроек, библиотеки команд и SSH-профилей в один JSON-файл. |

## Установка и обновление

1. Открой страницу [**Releases**](https://github.com/djavid-bot/Deck/releases/latest) и скачай последний `Deck-v*.apk`.
2. Установи APK на Android 7.0 или выше.
3. При первом запуске Deck автоматически загрузит и настроит Linux-окружение.

> Все релизные APK подписываются постоянным ключом через GitHub Actions — новые версии ставятся **поверх** установленного Deck без потери настроек, макросов, SSH-профилей и файлов в `~ Home`.

## Стек и архитектура

| Компонент | Технология |
| :--- | :--- |
| Язык и UI | Kotlin 2.0, Jetpack Compose, Material 3 (OLED `#000000`) |
| Эмулятор терминала | `com.github.termux.termux-app` (`terminal-emulator`, `terminal-view`) + `proot` |
| Удалённый доступ | OpenSSH (клиент в окружении) + `com.github.mwiede:jsch` (SFTP) |
| Сеть и утилиты | Встроенный HTTP-сервер на `ServerSocket`, AI-клиент на `HttpURLConnection`, `ZipInputStream`/`ZipOutputStream` |
| CI / CD | GitHub Actions — автоматическая сборка, подпись и публикация Release APK |

## История версий

<details>
<summary><strong>Показать changelog (v1.0.0 — v1.8.0)</strong></summary>

* **`v1.8.0`** — удалённый файловый менеджер и редактор кода по SSH/SFTP.
* **`v1.7.0`** — встроенный AI-ассистент с разбором ошибок терминала и системный монитор (`SYS`).
* **`v1.6.0`** — менеджер пакетов (`PKG`), копирование/перемещение файлов и работа с `.zip` / `.tar.*` архивами.
* **`v1.5.0`** — встроенный Wi-Fi HTTP-сервер для обмена файлами и JSON-бэкап настроек, макросов и SSH.
* **`v1.4.0`** — поиск по истории команд (`HIST`) и визуальная Git-панель во вкладке «Файлы».
* **`v1.3.0`** — кнопка `▶ Run` в редакторе, переключение `chmod +x` и системный `Share`.
* **`v1.2.0`** — Output Inspector (`LOG`) с построчным копированием, поиском и автоопределением ссылок.
* **`v1.1.0`** — плавный ввод, удаление и скользящий курсор в терминале и редакторе.
* **`v1.0.0`** — базовый OLED-терминал, файловый менеджер, редактор кода, библиотека команд и SSH-менеджер.

</details>

## Лицензия

Проект распространяется под лицензией [GPL-3.0](LICENSE).
