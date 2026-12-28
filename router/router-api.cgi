#!/bin/sh
export PATH="/usr/sbin:/usr/bin:/sbin:/bin"

send_json() {
  printf "Status: %s\r\n" "$1"
  printf "Content-Type: application/json\r\n"
  printf "Cache-Control: no-store\r\n\r\n"
  printf "%s\n" "$2"
}

json_str() {
  printf '%s' "$1" | sed 's/\\/\\\\/g; s/"/\\"/g; s/\r//g' | tr '\n' ' '
}

urldecode() {
  printf '%b' "$(printf '%s' "$1" | sed 's/+/ /g; s/%/\\x/g')"
}

get_param() {
  val="$(printf '%s' "${QUERY_STRING:-}" | tr '&' '\n' | sed -n "s/^${1}=//p" | head -n 1)"
  urldecode "$val"
}

SESSION="${HTTP_X_UBUS_SESSION:-}"
if [ -z "$SESSION" ]; then
  SESSION="$(get_param session)"
fi
if [ "${#SESSION}" -lt 16 ] || [ "${#SESSION}" -gt 64 ] || [ -n "$(printf '%s' "$SESSION" | tr -d '0-9a-fA-F')" ]; then
  send_json "401 Unauthorized" '{"ok":false,"error":"Missing or invalid session token"}'
  exit 0
fi

if ! ubus call session get "{\"ubus_rpc_session\":\"$SESSION\"}" >/dev/null 2>&1; then
  send_json "401 Unauthorized" '{"ok":false,"error":"Session expired or unauthorized"}'
  exit 0
fi

ACTION="$(get_param action)"
[ -z "$ACTION" ] && ACTION="dashboard"

WG_IFACE="$(uci show network 2>/dev/null | sed -n "s/^network\.\([^=]*\)\.proto='wireguard'/\1/p" | head -n 1)"
[ -z "$WG_IFACE" ] && WG_IFACE="proton0"
WG_PEER="$(uci show network 2>/dev/null | sed -n "s/^network\.\([^=]*\)=wireguard_${WG_IFACE}/\1/p" | head -n 1)"
[ -z "$WG_PEER" ] && WG_PEER="proton_peer"

build_dashboard_json() {
  SYS_INFO="$(ubus call system info 2>/dev/null || echo '{}')"
  SYS_BOARD="$(ubus call system board 2>/dev/null || echo '{}')"
  WAN_STATUS="$(ifstatus wan 2>/dev/null || echo '{}')"
  VPN_STATUS="$(ifstatus "$WG_IFACE" 2>/dev/null || echo '{}')"

  HOSTNAME="$(printf '%s' "$SYS_BOARD" | jsonfilter -e '@.hostname' 2>/dev/null || echo 'OpenWrt')"
  MODEL="$(printf '%s' "$SYS_BOARD" | jsonfilter -e '@.model' 2>/dev/null || echo 'Router')"
  OS_VER="$(printf '%s' "$SYS_BOARD" | jsonfilter -e '@.release.version' 2>/dev/null || echo '')"
  UPTIME="$(printf '%s' "$SYS_INFO" | jsonfilter -e '@.uptime' 2>/dev/null || echo '0')"
  LOAD_1M="$(printf '%s' "$SYS_INFO" | jsonfilter -e '@.load[0]' 2>/dev/null || echo '0')"
  LOAD_5M="$(printf '%s' "$SYS_INFO" | jsonfilter -e '@.load[1]' 2>/dev/null || echo '0')"
  MEM_TOTAL="$(printf '%s' "$SYS_INFO" | jsonfilter -e '@.memory.total' 2>/dev/null || echo '0')"
  MEM_AVAIL="$(printf '%s' "$SYS_INFO" | jsonfilter -e '@.memory.available' 2>/dev/null || echo '0')"
  ROOT_TOTAL="$(printf '%s' "$SYS_INFO" | jsonfilter -e '@.root.total' 2>/dev/null || echo '0')"
  ROOT_USED="$(printf '%s' "$SYS_INFO" | jsonfilter -e '@.root.used' 2>/dev/null || echo '0')"
  CLIENT_COUNT="0"
  [ -f /tmp/dhcp.leases ] && CLIENT_COUNT="$(wc -l < /tmp/dhcp.leases | tr -d ' ')"

  WAN_UP="$(printf '%s' "$WAN_STATUS" | jsonfilter -e '@.up' 2>/dev/null || echo 'false')"
  WAN_IP="$(printf '%s' "$WAN_STATUS" | jsonfilter -e '@["ipv4-address"][0].address' 2>/dev/null || echo '')"
  WAN_GW="$(printf '%s' "$WAN_STATUS" | jsonfilter -e '@.route[0].nexthop' 2>/dev/null || echo '')"

  VPN_UP="false"
  printf '%s' "$VPN_STATUS" | grep -q '"up": true' && VPN_UP="true"
  KILL_SWITCH="true"
  uci -q get firewall.lan_wan >/dev/null 2>&1 && KILL_SWITCH="false"
  PBR_ACTIVE="false"
  [ "$(uci -q get pbr.config.enabled 2>/dev/null)" = "1" ] && PBR_ACTIVE="true"
  ENDPOINT_HOST="$(uci -q get network.${WG_PEER}.endpoint_host 2>/dev/null || echo '')"
  ENDPOINT_PORT="$(uci -q get network.${WG_PEER}.endpoint_port 2>/dev/null || echo '')"

  WG_DUMP="$(wg show "$WG_IFACE" dump 2>/dev/null | sed -n '2p' || true)"
  WG_RX="$(printf '%s' "$WG_DUMP" | awk '{print $6+0}')"
  WG_TX="$(printf '%s' "$WG_DUMP" | awk '{print $7+0}')"

  ADB_ENABLED="false"
  [ "$(uci -q get adblock.global.adb_enabled 2>/dev/null)" = "1" ] && ADB_ENABLED="true"
  ADB_OUT="$(/etc/init.d/adblock status 2>/dev/null || true)"
  ADB_STATUS="$(printf '%s' "$ADB_OUT" | sed -n 's/.*adblock_status[[:space:]]*:[[:space:]]*//p' | head -n 1)"
  ADB_DOMAINS="$(printf '%s' "$ADB_OUT" | sed -n 's/.*blocked_domains[[:space:]]*:[[:space:]]*//p' | head -n 1)"
  ADB_FEEDS="$(printf '%s' "$ADB_OUT" | sed -n 's/.*active_feeds[[:space:]]*:[[:space:]]*//p' | head -n 1)"
  [ -z "$ADB_DOMAINS" ] && ADB_DOMAINS="0"

  printf '{"ok":true,"system":{"hostname":"%s","model":"%s","version":"%s","uptime":%s,"load_raw":%s,"load_5m_raw":%s,"mem_total":%s,"mem_avail":%s,"root_total_kb":%s,"root_used_kb":%s,"client_count":%s},"wan":{"up":%s,"ip":"%s","gateway":"%s"},"vpn":{"up":%s,"kill_switch":%s,"pbr_active":%s,"endpoint":"%s:%s","rx_bytes":%s,"tx_bytes":%s},"adblock":{"enabled":%s,"status":"%s","blocked_domains":%s,"feeds":"%s"}}' \
    "$(json_str "$HOSTNAME")" "$(json_str "$MODEL")" "$(json_str "$OS_VER")" "${UPTIME:-0}" "${LOAD_1M:-0}" "${LOAD_5M:-0}" "${MEM_TOTAL:-0}" "${MEM_AVAIL:-0}" "${ROOT_TOTAL:-0}" "${ROOT_USED:-0}" "${CLIENT_COUNT:-0}" \
    "${WAN_UP:-false}" "$(json_str "$WAN_IP")" "$(json_str "$WAN_GW")" \
    "$VPN_UP" "$KILL_SWITCH" "$PBR_ACTIVE" "$(json_str "$ENDPOINT_HOST")" "$(json_str "$ENDPOINT_PORT")" "${WG_RX:-0}" "${WG_TX:-0}" \
    "$ADB_ENABLED" "$(json_str "${ADB_STATUS:-unknown}")" "${ADB_DOMAINS:-0}" "$(json_str "$ADB_FEEDS")"
}

case "$ACTION" in
  dashboard)
    send_json "200 OK" "$(build_dashboard_json)"
    ;;
  vpn_on)
    uci set network.wan.peerdns="0"
    uci set network.${WG_IFACE}.auto="1"
    uci commit network
    uci set dhcp.@dnsmasq[0].noresolv="1"
    uci commit dhcp
    uci set pbr.config.enabled="1"
    uci commit pbr
    uci -q delete firewall.lan_wan || true
    uci set firewall.dns_intercept.enabled="1"
    uci set firewall.block_wan_dns.enabled="1"
    uci commit firewall
    /etc/init.d/network reload >/dev/null 2>&1 || true
    ifup "$WG_IFACE" >/dev/null 2>&1 || true
    /etc/init.d/firewall reload >/dev/null 2>&1 || true
    /etc/init.d/dnsmasq restart >/dev/null 2>&1 || true
    /etc/init.d/pbr restart >/dev/null 2>&1 || true
    sleep 2
    send_json "200 OK" "$(build_dashboard_json)"
    ;;
  vpn_off)
    uci set network.wan.peerdns="1"
    uci set network.${WG_IFACE}.auto="0"
    uci commit network
    uci set dhcp.@dnsmasq[0].noresolv="0"
    uci commit dhcp
    uci set pbr.config.enabled="0"
    uci commit pbr
    uci set firewall.lan_wan=forwarding
    uci set firewall.lan_wan.src="lan"
    uci set firewall.lan_wan.dest="wan"
    uci set firewall.dns_intercept.enabled="0"
    uci set firewall.block_wan_dns.enabled="0"
    uci commit firewall
    /etc/init.d/pbr stop >/dev/null 2>&1 || true
    ifdown "$WG_IFACE" >/dev/null 2>&1 || true
    /etc/init.d/network reload >/dev/null 2>&1 || true
    /etc/init.d/firewall reload >/dev/null 2>&1 || true
    /etc/init.d/dnsmasq restart >/dev/null 2>&1 || true
    sleep 1
    send_json "200 OK" "$(build_dashboard_json)"
    ;;
  adblock_on)
    uci set adblock.global.adb_enabled="1"
    uci commit adblock
    /etc/init.d/adblock enable >/dev/null 2>&1 || true
    /etc/init.d/adblock start >/dev/null 2>&1 || true
    sleep 1
    send_json "200 OK" "$(build_dashboard_json)"
    ;;
  adblock_off)
    uci set adblock.global.adb_enabled="0"
    uci commit adblock
    /etc/init.d/adblock stop >/dev/null 2>&1 || true
    sleep 1
    send_json "200 OK" "$(build_dashboard_json)"
    ;;
  adblock_reload)
    /etc/init.d/adblock reload >/dev/null 2>&1 || true
    sleep 1
    send_json "200 OK" "$(build_dashboard_json)"
    ;;
  wifi_get)
    RADIOS_JSON=""
    for IFACE in $(uci show wireless 2>/dev/null | sed -n "s/^wireless\.\([^=]*\)=wifi-iface$/\1/p"); do
      DEV="$(uci -q get wireless.${IFACE}.device 2>/dev/null || echo '')"
      [ -z "$DEV" ] && continue
      BAND="$(uci -q get wireless.${DEV}.band 2>/dev/null || echo '')"
      CHAN="$(uci -q get wireless.${DEV}.channel 2>/dev/null || echo 'auto')"
      SSID="$(uci -q get wireless.${IFACE}.ssid 2>/dev/null || echo '')"
      KEY="$(uci -q get wireless.${IFACE}.key 2>/dev/null || echo '')"
      DIS="$(uci -q get wireless.${IFACE}.disabled 2>/dev/null || echo '0')"
      HID="$(uci -q get wireless.${IFACE}.hidden 2>/dev/null || echo '0')"
      ENC="$(uci -q get wireless.${IFACE}.encryption 2>/dev/null || echo 'psk2')"
      EN="true"; [ "$DIS" = "1" ] && EN="false"
      HI="false"; [ "$HID" = "1" ] && HI="true"
      ITEM="$(printf '{"iface":"%s","device":"%s","band":"%s","channel":"%s","ssid":"%s","password":"%s","enabled":%s,"hidden":%s,"encryption":"%s"}' \
        "$IFACE" "$DEV" "$(json_str "$BAND")" "$(json_str "$CHAN")" "$(json_str "$SSID")" "$(json_str "$KEY")" "$EN" "$HI" "$(json_str "$ENC")")"
      if [ -z "$RADIOS_JSON" ]; then RADIOS_JSON="$ITEM"; else RADIOS_JSON="${RADIOS_JSON},${ITEM}"; fi
    done
    send_json "200 OK" "{\"ok\":true,\"radios\":[${RADIOS_JSON}]}"
    ;;
  wifi_set)
    IFACE="$(get_param iface)"
    SSID="$(get_param ssid)"
    PASS="$(get_param password)"
    EN="$(get_param enabled)"
    HID="$(get_param hidden)"
    CHAN="$(get_param channel)"
    DEV="$(uci -q get wireless.${IFACE}.device 2>/dev/null || echo '')"
    if [ -z "$IFACE" ] || [ -z "$DEV" ]; then
      send_json "400 Bad Request" '{"ok":false,"error":"Invalid wifi iface"}'
      exit 0
    fi
    if [ -n "$SSID" ]; then uci set wireless.${IFACE}.ssid="$SSID"; fi
    if [ -n "$PASS" ]; then
      if [ "${#PASS}" -lt 8 ]; then
        send_json "400 Bad Request" '{"ok":false,"error":"Wi-Fi password must be at least 8 characters"}'
        exit 0
      fi
      uci set wireless.${IFACE}.key="$PASS"
    fi
    if [ "$EN" = "false" ] || [ "$EN" = "0" ]; then
      uci set wireless.${IFACE}.disabled="1"
    else
      uci -q delete wireless.${IFACE}.disabled || true
    fi
    if [ "$HID" = "true" ] || [ "$HID" = "1" ]; then
      uci set wireless.${IFACE}.hidden="1"
    else
      uci -q delete wireless.${IFACE}.hidden || true
    fi
    if [ -n "$CHAN" ]; then uci set wireless.${DEV}.channel="$CHAN"; fi
    uci commit wireless
    wifi reload >/dev/null 2>&1 || true
    send_json "200 OK" '{"ok":true}'
    ;;
  dns_get)
    SERVERS="$(uci -q get dhcp.@dnsmasq[0].server 2>/dev/null || echo '')"
    NORESOLV="$(uci -q get dhcp.@dnsmasq[0].noresolv 2>/dev/null || echo '0')"
    FILT_AAAA="$(uci -q get dhcp.@dnsmasq[0].filter_aaaa 2>/dev/null || echo '0')"
    REBIND="$(uci -q get dhcp.@dnsmasq[0].rebind_protection 2>/dev/null || echo '1')"
    NR="false"; [ "$NORESOLV" = "1" ] && NR="true"
    FA="false"; [ "$FILT_AAAA" = "1" ] && FA="true"
    RB="false"; [ "$REBIND" = "1" ] && RB="true"
    send_json "200 OK" "{\"ok\":true,\"servers\":\"$(json_str "$SERVERS")\",\"noresolv\":$NR,\"filter_aaaa\":$FA,\"rebind_protection\":$RB}"
    ;;
  dns_set)
    SERVERS="$(get_param servers)"
    NORESOLV="$(get_param noresolv)"
    FILT_AAAA="$(get_param filter_aaaa)"
    REBIND="$(get_param rebind_protection)"
    uci -q delete dhcp.@dnsmasq[0].server || true
    for s in $SERVERS; do
      uci add_list dhcp.@dnsmasq[0].server="$s"
    done
    [ "$NORESOLV" = "true" ] && uci set dhcp.@dnsmasq[0].noresolv="1" || uci set dhcp.@dnsmasq[0].noresolv="0"
    [ "$FILT_AAAA" = "true" ] && uci set dhcp.@dnsmasq[0].filter_aaaa="1" || uci set dhcp.@dnsmasq[0].filter_aaaa="0"
    [ "$REBIND" = "true" ] && uci set dhcp.@dnsmasq[0].rebind_protection="1" || uci set dhcp.@dnsmasq[0].rebind_protection="0"
    uci commit dhcp
    /etc/init.d/dnsmasq restart >/dev/null 2>&1 || true
    send_json "200 OK" '{"ok":true}'
    ;;
  clients)
    LIST=""
    if [ -f /tmp/dhcp.leases ]; then
      while read -r exp mac ip host id; do
        [ -z "$ip" ] && continue
        [ "$host" = "*" ] && host="Unknown"
        ITEM="{\"ip\":\"$(json_str "$ip")\",\"mac\":\"$(json_str "$mac")\",\"hostname\":\"$(json_str "$host")\"}"
        if [ -z "$LIST" ]; then LIST="$ITEM"; else LIST="${LIST},${ITEM}"; fi
      done < /tmp/dhcp.leases
    fi
    send_json "200 OK" "{\"ok\":true,\"clients\":[${LIST}]}"
    ;;
  logs)
    LINES=""
    while IFS= read -r line; do
      ITEM="\"$(json_str "$line")\""
      if [ -z "$LINES" ]; then LINES="$ITEM"; else LINES="${LINES},${ITEM}"; fi
    done <<EOF
$(logread -l 40 2>/dev/null)
EOF
    send_json "200 OK" "{\"ok\":true,\"lines\":[${LINES}]}"
    ;;
  service_restart)
    SVC="$(get_param name)"
    case "$SVC" in
      network|firewall|dnsmasq|adblock|pbr)
        /etc/init.d/"$SVC" restart >/dev/null 2>&1 || true
        send_json "200 OK" '{"ok":true}'
        ;;
      *)
        send_json "400 Bad Request" '{"ok":false,"error":"Unsupported service"}'
        ;;
    esac
    ;;
  wan_renew)
    ifup wan >/dev/null 2>&1 || true
    sleep 2
    send_json "200 OK" "$(build_dashboard_json)"
    ;;
  port_forwards)
    PF_LIST=""
    IDX=0
    while uci -q get firewall.@redirect[$IDX] >/dev/null 2>&1; do
      NAME="$(uci -q get firewall.@redirect[$IDX].name 2>/dev/null || echo "Rule $IDX")"
      PROTO="$(uci -q get firewall.@redirect[$IDX].proto 2>/dev/null || echo 'tcp udp')"
      SDPORT="$(uci -q get firewall.@redirect[$IDX].src_dport 2>/dev/null || echo '')"
      DIP="$(uci -q get firewall.@redirect[$IDX].dest_ip 2>/dev/null || echo '')"
      DPORT="$(uci -q get firewall.@redirect[$IDX].dest_port 2>/dev/null || echo '')"
      EN_VAL="$(uci -q get firewall.@redirect[$IDX].enabled 2>/dev/null || echo '1')"
      EN="true"; [ "$EN_VAL" = "0" ] && EN="false"
      ITEM="{\"index\":$IDX,\"name\":\"$(json_str "$NAME")\",\"proto\":\"$(json_str "$PROTO")\",\"src_dport\":\"$(json_str "$SDPORT")\",\"dest_ip\":\"$(json_str "$DIP")\",\"dest_port\":\"$(json_str "$DPORT")\",\"enabled\":$EN}"
      if [ -z "$PF_LIST" ]; then PF_LIST="$ITEM"; else PF_LIST="${PF_LIST},${ITEM}"; fi
      IDX=$((IDX + 1))
    done
    send_json "200 OK" "{\"ok\":true,\"forwards\":[${PF_LIST}]}"
    ;;
  port_forward_toggle)
    IDX="$(get_param index)"
    EN="$(get_param enabled)"
    if ! printf '%s' "$IDX" | grep -Eq '^[0-9]+$' || ! uci -q get firewall.@redirect[$IDX] >/dev/null 2>&1; then
      send_json "400 Bad Request" '{"ok":false,"error":"Invalid port forward index"}'
      exit 0
    fi
    if [ "$EN" = "true" ] || [ "$EN" = "1" ]; then
      uci set firewall.@redirect[$IDX].enabled="1"
    else
      uci set firewall.@redirect[$IDX].enabled="0"
    fi
    uci commit firewall
    /etc/init.d/firewall reload >/dev/null 2>&1 || true
    send_json "200 OK" '{"ok":true}'
    ;;
  reboot)
    (sleep 1; reboot) >/dev/null 2>&1 &
    send_json "200 OK" '{"ok":true}'
    ;;
  *)
    send_json "400 Bad Request" '{"ok":false,"error":"Unknown action"}'
    ;;
esac
