<div align="center">

<img src="assets/deck-icon.svg" alt="Deck Logo" width="104" height="104" />

# Deck

**Компактный Android-терминал и мобильное рабочее пространство в чистой OLED-теме**

[![Release](https://img.shields.io/github/v/release/djavid-bot/Deck?style=flat-square&color=FFFFFF&label=Release&labelColor=18181B)](https://github.com/djavid-bot/Deck/releases/latest)
[![Android](https://img.shields.io/badge/Android-7.0%2B-18181B?style=flat-square&labelColor=18181B&color=3F3F46)](https://github.com/djavid-bot/Deck/releases/latest)
[![Kotlin](https://img.shields.io/badge/Kotlin-2.0-18181B?style=flat-square&labelColor=18181B&color=3F3F46)](https://kotlinlang.org)
[![Compose](https://img.shields.io/badge/Jetpack%20Compose-Material%203-18181B?style=flat-square&labelColor=18181B&color=3F3F46)](https://developer.android.com/compose)

<br />

<a href="https://github.com/djavid-bot/Deck/releases/latest">
  <img src="https://img.shields.io/badge/Скачать_последний_APK-GitHub_Releases-FFFFFF?style=for-the-badge&logo=android&logoColor=000000" alt="Скачать APK" />
</a>

</div>

---

## Что такое Deck

**Deck** (`com.deck.terminal`) объединяет полноценное Linux-окружение на Android с современным интерфейсом на Jetpack Compose. В одном приложении собраны многовкладочный терминал, файловый менеджер с доступом к `/sdcard`, редактор кода с подсветкой синтаксиса, библиотека команд и менеджер SSH-серверов.

---

## Основные возможности

| Модуль | Что умеет |
| :--- | :--- |
| **`>_` Терминал** | Полноценный `bash` + `apt`/`dpkg`/`git` через встроенный `proot`, автонастройка быстрого зеркала репозиториев, вкладки сессий, `ExtraKeysBar` (`ESC`, `TAB`, `CTRL`, `ALT`, стрелки), жест щипка для размера шрифта и переключатель **WakeLock**. |
| **`~/` Файлы** | Быстрая навигация по `~ Home`, `/sdcard`, `Downloads` и `usr`, автоматические симлинки `~/storage`, создание/переименование/удаление файлов и папок, переход в текущую папку в терминале в один тап (`>_`). |
| **Редактор кода** | Подсветка синтаксиса (`Kotlin`, `Java`, `Python`, `Shell`, `JSON`, `YAML`, `JS/TS`, `XML/HTML`), нумерация строк, переключатель переноса, поиск по файлу с переходами, `Undo`/`Redo` и панель быстрых символов (`TAB`, `{ }`, `( )`, `[ ]`, `$`, `"`). |
| **`#` Команды** | Библиотека сохранённых макросов с фильтрацией по категориям и 17 встроенными командами для повседневной работы, запуск или вставка в консоль одним нажатием. |
| **`@` SSH** | Менеджер серверов (хост, пользователь, порт, ключ, доп. флаги), подключение в новой вкладке терминала в один тап, проверка и установка `openssh`, генерация и копирование ключа `ed25519`. |
| **Настройки** | Живой предпросмотр консоли, размер шрифта (`10–28 sp`), стиль курсора (`Блок`, `Линия`, `Полоска`), виброотклик панели клавиш и опция «Не гасить экран». |

---

## Установка

1. Открой раздел [**Releases**](https://github.com/djavid-bot/Deck/releases/latest) и скачай последний файл `Deck-v*.apk`.
2. Установи APK на устройство (Android 7.0+).
3. При первом запуске Deck автоматически загрузит и развернёт Linux-окружение (bootstrap) и настроит рабочее зеркало `apt`.
4. Все последующие версии подписаны постоянным ключом и устанавливаются поверх без потери пакетов, файлов и настроек.

---

## Технологии и архитектура

* **UI:** Kotlin 2.0, Jetpack Compose, чистая монохромная OLED-палитра (`#000000`).
* **Ядро терминала:** `termux/termux-app` (`terminal-emulator`, `terminal-view`) + встроенный `proot` с привязкой каталогов данных.
* **SDK:** `minSdk = 24`, `targetSdk = 28` (для запуска исполняемых файлов из `filesDir`), `compileSdk = 34`.
* **CI/CD:** автоматическая сборка подписанного Release APK через GitHub Actions с публикацией в GitHub Releases.

---

<div align="center">
  <sub>Deck · Built for mobile-first development</sub>
</div>
