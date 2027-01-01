<div align="center">

<img src="assets/deck-icon.svg" width="112" height="112" alt="Deck Icon" />

# Deck

**Minimalist OLED Android terminal with built-in AI assistant, file manager, Git panel, SFTP editor, and Wi-Fi server**

<p>
  <strong>English</strong> &nbsp;|&nbsp; <a href="README.ru.md">Русский</a>
</p>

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
  <a href="https://github.com/djavid-bot/Deck/releases/latest"><strong>Download APK</strong></a>
  &nbsp;·&nbsp;
  <a href="#features">Features</a>
  &nbsp;·&nbsp;
  <a href="#installation">Installation</a>
  &nbsp;·&nbsp;
  <a href="#architecture">Architecture</a>
  &nbsp;·&nbsp;
  <a href="#changelog">Changelog</a>
</p>

</div>

---

**Deck** (`com.deck.terminal`) is built on top of `termux/termux-app` and designed from the ground up for mobile ergonomics: pure `#000000` OLED UI, fast tab navigation without CLI friction, and essential dev/ops tools in one lightweight app.

## Features

| Section | Highlights |
| :--- | :--- |
| **`>_` Terminal** | Multi-session tabs, `proot` + isolated `apt`/`bash`, background `ForegroundService` with `WAKE`, `ExtraKeysBar`, smooth typing with gliding cursor, pinch-to-zoom font sizing, and cursor styles. |
| **`AI` Assistant** | Built-in chat supporting **Gemini**, **OpenRouter**, **OpenAI**, **Groq**, and local **Ollama**. **⚡ Debug error** grabs the last 50 terminal lines and returns ready-to-run fix commands (`▶ Run` / `Insert`). |
| **`HIST` & `LOG`** | **`HIST`** — instant deduplicated command history search. **`LOG`** (Output Inspector) — line-by-line copy, output filtering, and automatic URL detection (`http`/`https`/`localhost`). |
| **`~/` Files & Editor** | Quick access to `~ Home`, `/sdcard`, `Downloads`, and `usr`. Copy/move across folders, `.zip` compression, `.zip`/`.tar.*` extraction, `chmod +x`, system `Share`, plus a code editor with syntax highlighting, `Undo/Redo`, search, and `▶ Run`. |
| **`GIT` Panel** | Auto-detects Git repositories inside the Files tab: active branch, modified counter, colored `git diff`, `Commit`, `Pull`, `Push`, and recent commit log. |
| **`WI-FI` Server** | Built-in Kotlin HTTP server to browse, download, and upload files in the current folder from any PC or mobile browser over Wi-Fi—no cables or extra packages needed. |
| **`#` Commands, `PKG` & `SYS`** | Categorized command macros (`ENTER` / `INSERT`), visual **`PKG`** package manager (`apt`/`dpkg` + `Upgrade`), and **`SYS`** monitor (RAM, storage, local IP, and Deck processes with `Kill`). |
| **`@` SSH & SFTP** | Server profiles, `ed25519` key generation and copying, one-tap terminal sessions, and a **remote SFTP file manager & code editor** (`mwiede/jsch`) for editing configs directly on your VPS. |
| **`⚙` Settings & Backup** | **EN / RU localization** with automatic system language detection and instant in-app switching (`Auto / Русский / English`), plus single-file JSON backup & restore for settings, macros, and SSH profiles. |

## Installation

1. Open [**Releases**](https://github.com/djavid-bot/Deck/releases/latest) and download the latest `Deck-v*.apk`.
2. Install the APK on Android 7.0 or higher.
3. On first launch, Deck automatically downloads and configures the Linux bootstrap environment.

> All release APKs are signed with a consistent keystore via GitHub Actions—updates install cleanly **on top** of existing Deck versions without losing settings, command macros, SSH profiles, or files in `~ Home`.

## Architecture

| Component | Stack |
| :--- | :--- |
| Language & UI | Kotlin 2.0, Jetpack Compose, Material 3 (OLED `#000000`) |
| Terminal Engine | `com.github.termux.termux-app` (`terminal-emulator`, `terminal-view`) + `proot` |
| Remote Access | OpenSSH (in-environment client) + `com.github.mwiede:jsch` (SFTP) |
| Networking & Utils | Built-in `ServerSocket` HTTP server, `HttpURLConnection` AI client, `ZipInputStream`/`ZipOutputStream` |
| CI / CD | GitHub Actions — automated builds, signing, and Release APK publishing |

## Changelog

<details>
<summary><strong>Show changelog (v1.0.0 — v1.9.0)</strong></summary>

* **`v1.9.0`** — Full EN / RU localization with automatic system locale detection, instant language switcher in Settings, and dynamic command title translation.
* **`v1.8.0`** — Remote SSH/SFTP file manager and code editor.
* **`v1.7.0`** — Built-in AI assistant with terminal error debugging and system monitor (`SYS`).
* **`v1.6.0`** — Package manager (`PKG`), copy/move file operations, and `.zip` / `.tar.*` archive support.
* **`v1.5.0`** — Built-in Wi-Fi HTTP file server and JSON backup/restore for settings, macros, and SSH profiles.
* **`v1.4.0`** — Command history search (`HIST`) and visual Git panel in the Files tab.
* **`v1.3.0`** — `▶ Run` script execution from the editor, `chmod +x` toggle, and Android `Share`.
* **`v1.2.0`** — Output Inspector (`LOG`) with line copy, search, and link detection.
* **`v1.1.0`** — Smooth typing, deletion animations, and gliding cursor in terminal and editor.
* **`v1.0.0`** — Initial OLED terminal, file manager, code editor, command macros, and SSH manager.

</details>

## License

Licensed under the [GPL-3.0](LICENSE) license.
