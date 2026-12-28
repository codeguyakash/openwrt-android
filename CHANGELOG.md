# Changelog

All notable changes to this project will be documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/),
and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## [Unreleased]

## [2.3.0] - 2026-12-28

### Changed
- About screen, Privacy Policy, ktlint formatting, unit tests, and CI checks

## [2.2.0] - 2026-12-28

### Changed
- UI revamp, LuCI features, OpenWrt auto-detection, dark icon, and automated release pipeline

## [2.1] - 2026-12-28

### Added
- Detailed router stats on Home tab: CPU load (1m/5m), connected client count, RAM usage bar, and flash storage bar.
- Prefilled Wi-Fi password from router with Show/Hide toggle on both Wi-Fi and Router Login fields.
- Auto-detection of WireGuard interface/peer and Wi-Fi `wifi-iface` sections in `router/router-api.cgi`.
- GitHub Sponsors configuration (`.github/FUNDING.yml`), README sponsor badge, and in-app Sponsor button.
- Open-source documentation (`LICENSE`, `CONTRIBUTING.md`, `SECURITY.md`, `CODE_OF_CONDUCT.md`) and GitHub CI/templates.

## [2.0] - 2026-12-28

### Added
- Full 4-tab Material 3 router controller (`Home`, `Wi-Fi`, `Network`, `System`).
- `adblock` status, toggle, and list reload support.
- 2.4 GHz & 5 GHz Wi-Fi SSID, password, channel, hidden SSID, and radio toggle.
- `dnsmasq` DNS configuration with presets and connected DHCP clients list.
- Service restarts, `logread` log viewer, and router reboot action.

## [1.0] - 2026-12-28

### Added
- Initial OpenWrt WireGuard VPN + Kill Switch + PBR controller app.
- `ubus` session authentication and `/cgi-bin/vpn-toggle` router endpoint.
