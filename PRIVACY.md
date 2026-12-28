# Privacy Policy

**Effective Date:** 2026-12-28  
**App:** OpenWrt Router Controller (`com.codeguyakash.openwrtvpn`)  
**Developer:** Akash (`@codeguyakash`)

## 1. Overview

OpenWrt Router Controller is an open-source, privacy-first Android application designed solely to manage your own OpenWrt router over your local area network (LAN). We respect your privacy and do not collect, store, sell, or share any personal data.

## 2. Data Collection & Network Communication

- **Zero Analytics or Telemetry:** The app does not use Google Analytics, Firebase, crash reporters, advertising SDKs, or any third-party tracking libraries.
- **Local LAN Only:** All API requests (`/ubus` and `/cgi-bin/router-api`) are sent directly to your configured OpenWrt router IP address (default `192.168.10.1`) over your local network. No data is transmitted to external cloud servers.
- **Credentials:** Your router IP, username, password (if "Remember credentials" is enabled), and `ubus` session token are stored locally on your device using Android `SharedPreferences` (`MODE_PRIVATE`). They are never transmitted anywhere other than your local router.

## 3. Permissions Used

- `INTERNET`: Required to communicate with your OpenWrt router on your local LAN.
- `ACCESS_NETWORK_STATE`: Required to detect Wi-Fi connectivity changes and verify whether an OpenWrt router is reachable.

## 4. External Links

The **About** screen contains optional links to GitHub (Source Code, Releases, Discussions, Issues, and GitHub Sponsors). Opening these links leaves the app and is governed by GitHub's Privacy Statement.

## 5. Children's Privacy

This app is a network administration utility and does not knowingly collect any information from children.

## 6. Changes to This Policy

Updates to this Privacy Policy will be published in this file (`PRIVACY.md`) in the GitHub repository.

## 7. Contact

For privacy questions or concerns, please open an issue or discussion at:  
https://github.com/codeguyakash/openwrt-android/discussions
