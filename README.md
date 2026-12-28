<p align="center">
  <img src="assets/openwrt-logo.png" alt="OpenWrt Logo" width="280" />
</p>

# OpenWrt Router Controller (Android)

[![GitHub Sponsors](https://img.shields.io/badge/Sponsor-GitHub%20Sponsors-ea4aaa?logo=githubsponsors)](https://github.com/sponsors/codeguyakash)
[![License: MIT](https://img.shields.io/badge/License-MIT-blue.svg)](LICENSE)

An open-source Material 3 Android companion app for managing **OpenWrt** routers over your local LAN — featuring **WireGuard VPN + Kill Switch**, **Adblock**, **Wi-Fi (2.4 GHz & 5 GHz)**, **DNS & Connected Clients**, and **System Stats & Logs**.

## Features

- **Home & Protection**
  - **WireGuard VPN Toggle**: Turn VPN ON/OFF with automatic **PBR (Policy-Based Routing)**, **DNS lock**, and **firewall4 Kill Switch** (with confirmation before disabling).
  - **Adblock (`adblock`)**: View status, active feeds, toggle Adblock ON/OFF, and reload blocklists.
  - **Router Stats**: Model, OpenWrt version, uptime, CPU load (`1m / 5m`), connected client count, WAN IP/gateway, RAM usage, and flash storage.
- **Wi-Fi Management**
  - Edit 2.4 GHz and 5 GHz **SSID**, **Password** (prefilled with Show/Hide toggle), **Channel**, **Hidden SSID**, and **Enable/Disable** radio.
- **Network & DNS**
  - Configure `dnsmasq` upstream DNS servers (with presets for Proton, Cloudflare, Quad9, Google), `noresolv`, `filter_aaaa`, and DNS rebind protection.
  - View connected DHCP client devices (hostname, IP, MAC).
- **System**
  - Restart individual services (`network`, `firewall`, `dnsmasq`, `adblock`, `pbr`).
  - View recent `logread` system logs.
  - Reboot router and manage saved router session.

## Architecture

```text
Android App (Jetpack Compose + Material 3)
   ├── POST /ubus (session.login -> ubus_rpc_session)
   └── GET  /cgi-bin/router-api (validated via ubus session)
          └── OpenWrt 25.12 (uci, ubus, firewall4, pbr, adblock, dnsmasq)
```

## Router Setup (Prerequisites)

Tested on **OpenWrt 25.12** with `uhttpd`, `rpcd`, `wireguard-tools`, `pbr`, and `adblock`.

1. Copy [`router/router-api.cgi`](router/router-api.cgi) to your OpenWrt router:
   ```sh
   scp -O router/router-api.cgi root@192.168.10.1:/www/cgi-bin/router-api
   ssh root@192.168.10.1 "chmod +x /www/cgi-bin/router-api"
   ```
2. The script auto-detects your WireGuard interface/peer and Wi-Fi `wifi-iface` sections automatically (falls back to `proton0` if none found).
3. If your router IP is not `192.168.10.1`, update [`network_security_config.xml`](app/src/main/res/xml/network_security_config.xml) to allow local cleartext HTTP for your router's LAN IP.

## Building from Source

### Debug APK
```sh
./gradlew assembleDebug
```

### Signed Release APK
Set the following environment variables, then run `assembleRelease`:
```sh
export ANDROID_KEYSTORE=/path/to/keystore.jks
export ANDROID_KEYSTORE_PASSWORD=your_store_password
export ANDROID_KEY_ALIAS=your_key_alias
export ANDROID_KEY_PASSWORD=your_key_password

./gradlew assembleRelease
```

## Releases & Changelog

All notable changes are tracked in [CHANGELOG.md](CHANGELOG.md).

Pushing a version tag (`v*`) triggers [`.github/workflows/release.yml`](.github/workflows/release.yml), which runs unit tests, builds release & debug APKs, attaches `router-api.cgi`, and publishes a GitHub Release.

To bump version, update `CHANGELOG.md`, tag, and push automatically:
```sh
./scripts/release.sh 2.2.0 "Short release summary"
```

For signed release APKs in GitHub Actions, add these repository secrets:
- `ANDROID_KEYSTORE_BASE64` (`base64 -i your-keystore.jks | pbcopy`)
- `ANDROID_KEYSTORE_PASSWORD`
- `ANDROID_KEY_ALIAS`
- `ANDROID_KEY_PASSWORD`

## Security

- Authenticates using OpenWrt's native `ubus` `session.login` RPC; every `/cgi-bin/router-api` request validates the session token via `ubus call session get`.
- Intended for **local LAN use only** (WAN access to router HTTP is rejected by default OpenWrt firewall rules).
- See [SECURITY.md](SECURITY.md) for reporting vulnerabilities.

## Contributing

Contributions are welcome! Please read [CONTRIBUTING.md](CONTRIBUTING.md) before opening a pull request.

## Sponsor

If this app saves you time or helps protect your home network, consider sponsoring its development:

**[Sponsor on GitHub](https://github.com/sponsors/codeguyakash)**

<iframe src="https://github.com/sponsors/codeguyakash/button" title="Sponsor codeguyakash" height="32" width="114" style="border: 0; border-radius: 6px;"></iframe>

## Attribution

- Built for **[OpenWrt](https://github.com/openwrt/openwrt)** (`https://github.com/openwrt/openwrt`).
- OpenWrt® and the OpenWrt logo are trademarks of the OpenWrt project. This is an independent, community-maintained companion app and is not officially affiliated with OpenWrt.

## License

Licensed under the [MIT License](LICENSE).
