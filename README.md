<div align="center">

# Deck

**A modern graphical terminal and mobile development workspace for Android.**

[![Latest Release](https://img.shields.io/github/v/release/djavid-bot/Deck?include_prereleases&style=flat-square&color=18181b&label=release)](https://github.com/djavid-bot/Deck/releases)
[![Build Status](https://img.shields.io/github/actions/workflow/status/djavid-bot/Deck/build.yml?style=flat-square&color=18181b&label=build)](https://github.com/djavid-bot/Deck/actions)
[![License](https://img.shields.io/github/license/djavid-bot/Deck?style=flat-square&color=18181b)](LICENSE)
[![Platform](https://img.shields.io/badge/platform-Android-18181b?style=flat-square)]()

</div>

---

## Overview

**Deck** is an open-source, standalone Linux terminal environment for Android built with **Kotlin** and **Jetpack Compose**. Designed for developers who build, debug, and ship software directly from their phones without relying on a desktop PC.

Instead of typing long commands on a cramped virtual keyboard, Deck combines a full Linux environment with a clean, touch-first interface.

## Roadmap

- [x] **Core Setup** — Repository, automated CI/CD builds to GitHub Releases.
- [ ] **Phase 1: Terminal Core** — Embedded PTY engine, automatic Termux bootstrap installer, multi-tab sessions, background service, and programmable extra keys bar.
- [ ] **Phase 2: Workspace** — Integrated file explorer and lightweight code editor with syntax highlighting.
- [ ] **Phase 3: Action Engine & Git** — Visual Git client (diff, stage, commit, push) and customizable command cards (APK signing, build scripts, clean error extraction).

## Installation

1. Go to the [Releases](https://github.com/djavid-bot/Deck/releases) page.
2. Download the latest `Deck-v*.apk`.
3. Install the APK on your Android device (Android 7.0+ / API 24+).
4. On first launch, Deck will automatically download and configure the Linux bootstrap environment.

> **Note:** Deck targets `API 28` intentionally to allow executing native Linux binaries inside the app's private directory on modern Android versions.

## Tech Stack

- **Language:** Kotlin 2.0
- **UI:** Jetpack Compose (Material 3)
- **Terminal Engine:** Termux `terminal-emulator` & `terminal-view`
- **CI/CD:** GitHub Actions

## License

Distributed under the **GPL-3.0** License. See [LICENSE](LICENSE) for more information.
