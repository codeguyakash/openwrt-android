# Contributing to OpenWrt Android Controller

Thank you for your interest in contributing!

## Getting Started

1. Fork the repository and create a feature branch from `main`.
2. Ensure `./gradlew testDebugUnitTest assembleDebug` passes locally before opening a PR.
3. Keep changes focused and follow existing Kotlin, Jetpack Compose, and Material 3 conventions.

## Code Guidelines

- Never commit keystores, passwords, private keys, or personal router configs.
- Handle network/JSON errors with `RouterResult` and provide clear user feedback.
- Keep shell scripts (`router/router-api.cgi`) POSIX `sh` / BusyBox ash compatible.

## Pull Requests

- Describe what changed and why.
- Mention which OpenWrt version / Android emulator or device you tested on.
