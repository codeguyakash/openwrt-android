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
  ARCH="$(printf '%s' "$SYS_BOARD" | jsonfilter -e '@.system' 2>/dev/null || echo '')"
  TARGET="$(printf '%s' "$SYS_BOARD" | jsonfilter -e '@.release.target' 2>/dev/null || echo '')"
  KERNEL="$(printf '%s' "$SYS_BOARD" | jsonfilter -e '@.kernel' 2>/dev/null || echo '')"
  OS_VER="$(printf '%s' "$SYS_BOARD" | jsonfilter -e '@.release.version' 2>/dev/null || echo '')"
  REVISION="$(printf '%s' "$SYS_BOARD" | jsonfilter -e '@.release.revision' 2>/dev/null || echo '')"
  UPTIME="$(printf '%s' "$SYS_INFO" | jsonfilter -e '@.uptime' 2>/dev/null || echo '0')"
  LOAD_1M="$(printf '%s' "$SYS_INFO" | jsonfilter -e '@.load[0]' 2>/dev/null || echo '0')"
  LOAD_5M="$(printf '%s' "$SYS_INFO" | jsonfilter -e '@.load[1]' 2>/dev/null || echo '0')"
  LOAD_15M="$(printf '%s' "$SYS_INFO" | jsonfilter -e '@.load[2]' 2>/dev/null || echo '0')"
  LOCAL_TIME="$(date '+%Y-%m-%d %H:%M:%S' 2>/dev/null || echo '')"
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

  printf '{"ok":true,"system":{"hostname":"%s","model":"%s","arch":"%s","target":"%s","kernel":"%s","version":"%s","revision":"%s","local_time":"%s","uptime":%s,"load_raw":%s,"load_5m_raw":%s,"load_15m_raw":%s,"mem_total":%s,"mem_avail":%s,"root_total_kb":%s,"root_used_kb":%s,"client_count":%s},"wan":{"up":%s,"ip":"%s","gateway":"%s"},"vpn":{"up":%s,"kill_switch":%s,"pbr_active":%s,"endpoint":"%s:%s","rx_bytes":%s,"tx_bytes":%s},"adblock":{"enabled":%s,"status":"%s","blocked_domains":%s,"feeds":"%s"}}' \
    "$(json_str "$HOSTNAME")" "$(json_str "$MODEL")" "$(json_str "$ARCH")" "$(json_str "$TARGET")" "$(json_str "$KERNEL")" "$(json_str "$OS_VER")" "$(json_str "$REVISION")" "$(json_str "$LOCAL_TIME")" "${UPTIME:-0}" "${LOAD_1M:-0}" "${LOAD_5M:-0}" "${LOAD_15M:-0}" "${MEM_TOTAL:-0}" "${MEM_AVAIL:-0}" "${ROOT_TOTAL:-0}" "${ROOT_USED:-0}" "${CLIENT_COUNT:-0}" \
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
        STATS="$(awk -v tip="$ip" '
          index($0, "src=" tip " ") {
            c++; up=0; dn=0;
            for(i=1;i<=NF;i++) {
              if($i ~ /^bytes=/) {
                val=substr($i,7)+0;
                if(up==0) up=val; else dn=val;
              }
            }
            tup+=up; tdn+=dn;
          }
          END { printf "%d %d %d", c+0, tup+0, tdn+0 }
        ' /proc/net/nf_conntrack 2>/dev/null || echo '0 0 0')"
        CONNS="$(printf '%s' "$STATS" | awk '{print $1}')"
        TXB="$(printf '%s' "$STATS" | awk '{print $2}')"
        RXB="$(printf '%s' "$STATS" | awk '{print $3}')"
        MAC_KEY="$(printf '%s' "$mac" | tr -d ':' | tr 'A-F' 'a-f')"
        BLK="false"; uci -q get firewall.blk_${MAC_KEY} >/dev/null 2>&1 && BLK="true"
        VPN_BYP="false"; uci -q get pbr.bypass_${MAC_KEY} >/dev/null 2>&1 && VPN_BYP="true"
        ADB_BYP="false"; uci -q get firewall.noadb_${MAC_KEY} >/dev/null 2>&1 && ADB_BYP="true"
        ITEM="{\"ip\":\"$(json_str "$ip")\",\"mac\":\"$(json_str "$mac")\",\"hostname\":\"$(json_str "$host")\",\"conns\":${CONNS:-0},\"tx_bytes\":${TXB:-0},\"rx_bytes\":${RXB:-0},\"blocked\":${BLK},\"vpn_bypass\":${VPN_BYP},\"adblock_bypass\":${ADB_BYP}}"
        if [ -z "$LIST" ]; then LIST="$ITEM"; else LIST="${LIST},${ITEM}"; fi
      done < /tmp/dhcp.leases
    fi
    send_json "200 OK" "{\"ok\":true,\"clients\":[${LIST}]}"
    ;;
  device_control)
    MAC="$(get_param mac | tr 'A-F' 'a-f')"
    IP="$(get_param ip)"
    BLK="$(get_param blocked)"
    VPN_BYP="$(get_param vpn_bypass)"
    ADB_BYP="$(get_param adblock_bypass)"
    MAC_KEY="$(printf '%s' "$MAC" | tr -d ':')"
    if [ -z "$MAC_KEY" ] || [ -n "$(printf '%s' "$MAC_KEY" | tr -d '0-9a-f')" ] || [ -z "$IP" ] || [ -n "$(printf '%s' "$IP" | tr -d '0-9.')" ]; then
      send_json "400 Bad Request" '{"ok":false,"error":"Invalid MAC or IP"}'
      exit 0
    fi
    if [ "$BLK" = "true" ]; then
      uci set firewall.blk_${MAC_KEY}=rule
      uci set firewall.blk_${MAC_KEY}.name="Block-${MAC_KEY}"
      uci set firewall.blk_${MAC_KEY}.src="lan"
      uci set firewall.blk_${MAC_KEY}.dest="*"
      uci set firewall.blk_${MAC_KEY}.src_mac="$MAC"
      uci set firewall.blk_${MAC_KEY}.target="DROP"
    else
      uci -q delete firewall.blk_${MAC_KEY} || true
    fi
    if [ "$VPN_BYP" = "true" ]; then
      uci set pbr.bypass_${MAC_KEY}=policy
      uci set pbr.bypass_${MAC_KEY}.name="BypassVPN-${MAC_KEY}"
      uci set pbr.bypass_${MAC_KEY}.src_addr="$IP"
      uci set pbr.bypass_${MAC_KEY}.interface="wan"
      uci set pbr.bypass_${MAC_KEY}.enabled="1"
      uci -q reorder pbr.lan_proton=99 || true
      uci set firewall.wan_${MAC_KEY}=rule
      uci set firewall.wan_${MAC_KEY}.name="AllowWAN-${MAC_KEY}"
      uci set firewall.wan_${MAC_KEY}.src="lan"
      uci set firewall.wan_${MAC_KEY}.dest="wan"
      uci set firewall.wan_${MAC_KEY}.src_mac="$MAC"
      uci set firewall.wan_${MAC_KEY}.target="ACCEPT"
    else
      uci -q delete pbr.bypass_${MAC_KEY} || true
      uci -q delete firewall.wan_${MAC_KEY} || true
    fi
    if [ "$ADB_BYP" = "true" ]; then
      BYPASS_DNS="1.1.1.1"
      ifstatus "$WG_IFACE" 2>/dev/null | grep -q '"up": true' && [ "$VPN_BYP" != "true" ] && BYPASS_DNS="10.2.0.1"
      uci set firewall.noadb_${MAC_KEY}=redirect
      uci set firewall.noadb_${MAC_KEY}.name="BypassAdblock-${MAC_KEY}"
      uci set firewall.noadb_${MAC_KEY}.src="lan"
      uci set firewall.noadb_${MAC_KEY}.src_mac="$MAC"
      uci set firewall.noadb_${MAC_KEY}.src_dport="53"
      uci set firewall.noadb_${MAC_KEY}.dest_ip="$BYPASS_DNS"
      uci set firewall.noadb_${MAC_KEY}.dest_port="53"
      uci set firewall.noadb_${MAC_KEY}.proto="tcp udp"
      uci set firewall.noadb_${MAC_KEY}.target="DNAT"
      uci set firewall.noadb_${MAC_KEY}.family="ipv4"
      uci -q reorder firewall.noadb_${MAC_KEY}=0 || true
    else
      uci -q delete firewall.noadb_${MAC_KEY} || true
    fi
    uci commit firewall
    uci commit pbr
    /etc/init.d/firewall reload >/dev/null 2>&1 || true
    /etc/init.d/pbr restart >/dev/null 2>&1 || true
    send_json "200 OK" '{"ok":true}'
    ;;
  client_connections)
    TIP="$(get_param ip)"
    if [ -z "$TIP" ] || [ -n "$(printf '%s' "$TIP" | tr -d '0-9.')" ]; then
      send_json "400 Bad Request" '{"ok":false,"error":"Invalid IP"}'
      exit 0
    fi
    CONN_JSON="$(awk -v tip="$TIP" '
      index($0, "src=" tip " ") {
        proto=$3; dst=""; dport=""; up=0; dn=0;
        for(i=1;i<=NF;i++) {
          if($i ~ /^dst=/ && dst=="") dst=substr($i,5);
          else if($i ~ /^dport=/ && dport=="") dport=substr($i,7);
          else if($i ~ /^bytes=/) {
            val=substr($i,7)+0;
            if(up==0) up=val; else dn=val;
          }
        }
        if(dst!="") printf "{\"proto\":\"%s\",\"dst\":\"%s\",\"dport\":\"%s\",\"tx_bytes\":%d,\"rx_bytes\":%d}\n", proto, dst, dport, up, dn;
      }
    ' /proc/net/nf_conntrack 2>/dev/null | head -n 25)"
    LIST=""
    while IFS= read -r item; do
      [ -z "$item" ] && continue
      if [ -z "$LIST" ]; then LIST="$item"; else LIST="${LIST},${item}"; fi
    done <<EOF
$CONN_JSON
EOF
    send_json "200 OK" "{\"ok\":true,\"connections\":[${LIST}]}"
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
  pbr_policies)
    PBR_LIST=""
    IDX=0
    while uci -q get pbr.@policy[$IDX] >/dev/null 2>&1; do
      NAME="$(uci -q get pbr.@policy[$IDX].name 2>/dev/null || echo "Policy $IDX")"
      IFACE="$(uci -q get pbr.@policy[$IDX].interface 2>/dev/null || echo '')"
      SRC="$(uci -q get pbr.@policy[$IDX].src_addr 2>/dev/null || echo '')"
      DEST="$(uci -q get pbr.@policy[$IDX].dest_addr 2>/dev/null || echo '')"
      EN_VAL="$(uci -q get pbr.@policy[$IDX].enabled 2>/dev/null || echo '1')"
      EN="true"; [ "$EN_VAL" = "0" ] && EN="false"
      ITEM="{\"index\":$IDX,\"name\":\"$(json_str "$NAME")\",\"interface\":\"$(json_str "$IFACE")\",\"src\":\"$(json_str "$SRC")\",\"dest\":\"$(json_str "$DEST")\",\"enabled\":$EN}"
      if [ -z "$PBR_LIST" ]; then PBR_LIST="$ITEM"; else PBR_LIST="${PBR_LIST},${ITEM}"; fi
      IDX=$((IDX + 1))
    done
    send_json "200 OK" "{\"ok\":true,\"policies\":[${PBR_LIST}]}"
    ;;
  pbr_toggle)
    IDX="$(get_param index)"
    EN="$(get_param enabled)"
    if ! printf '%s' "$IDX" | grep -Eq '^[0-9]+$' || ! uci -q get pbr.@policy[$IDX] >/dev/null 2>&1; then
      send_json "400 Bad Request" '{"ok":false,"error":"Invalid PBR policy index"}'
      exit 0
    fi
    if [ "$EN" = "true" ] || [ "$EN" = "1" ]; then
      uci set pbr.@policy[$IDX].enabled="1"
    else
      uci set pbr.@policy[$IDX].enabled="0"
    fi
    uci commit pbr
    /etc/init.d/pbr restart >/dev/null 2>&1 || true
    send_json "200 OK" '{"ok":true}'
    ;;
  wifi_scan)
    DEV="$(get_param device)"
    [ -z "$DEV" ] && DEV="phy1-ap0"
    case "$DEV" in
      radio0) DEV="phy0-ap0" ;;
      radio1) DEV="phy1-ap0" ;;
    esac
    SCAN_OUT="$(iwinfo "$DEV" scan 2>/dev/null | awk '
      /ESSID:/ { gsub(/.*ESSID: "/, ""); gsub(/"$/, ""); essid=$0 }
      /Channel:/ { match($0, /Channel: [0-9]+/); ch=substr($0, RSTART+9, RLENGTH-9) }
      /Signal:/ { match($0, /Signal: -?[0-9]+/); sig=substr($0, RSTART+8, RLENGTH-8); if (essid != "") printf "{\"ssid\":\"%s\",\"channel\":\"%s\",\"signal\":\"%s dBm\"}\n", essid, ch, sig; essid="" }
    ' | head -n 15)"
    LIST=""
    while IFS= read -r item; do
      [ -z "$item" ] && continue
      if [ -z "$LIST" ]; then LIST="$item"; else LIST="${LIST},${item}"; fi
    done <<EOF
$SCAN_OUT
EOF
    send_json "200 OK" "{\"ok\":true,\"networks\":[${LIST}]}"
    ;;
  interfaces)
    IF_OUT="$(ubus call network.interface dump 2>/dev/null | jsonfilter -e '@.interface[*].interface' 2>/dev/null || true)"
    LIST=""
    for name in $IF_OUT; do
      ST="$(ifstatus "$name" 2>/dev/null || echo '{}')"
      UP="$(printf '%s' "$ST" | jsonfilter -e '@.up' 2>/dev/null || echo 'false')"
      PROTO="$(printf '%s' "$ST" | jsonfilter -e '@.proto' 2>/dev/null || echo '')"
      IP="$(printf '%s' "$ST" | jsonfilter -e '@["ipv4-address"][0].address' 2>/dev/null || echo '')"
      ITEM="{\"name\":\"$(json_str "$name")\",\"up\":${UP:-false},\"proto\":\"$(json_str "$PROTO")\",\"ip\":\"$(json_str "$IP")\"}"
      if [ -z "$LIST" ]; then LIST="$ITEM"; else LIST="${LIST},${ITEM}"; fi
    done
    send_json "200 OK" "{\"ok\":true,\"interfaces\":[${LIST}]}"
    ;;
  routes)
    LINES=""
    while IFS= read -r line; do
      [ -z "$line" ] && continue
      ITEM="\"$(json_str "$line")\""
      if [ -z "$LINES" ]; then LINES="$ITEM"; else LINES="${LINES},${ITEM}"; fi
    done <<EOF
$(ip route 2>/dev/null)
EOF
    send_json "200 OK" "{\"ok\":true,\"routes\":[${LINES}]}"
    ;;
  diag)
    TOOL="$(get_param tool)"
    HOST="$(get_param host)"
    if [ -z "$HOST" ] || [ -n "$(printf '%s' "$HOST" | tr -d 'a-zA-Z0-9.-')" ]; then
      send_json "400 Bad Request" '{"ok":false,"error":"Invalid host"}'
      exit 0
    fi
    case "$TOOL" in
      ping) OUT="$(ping -c 3 -W 2 "$HOST" 2>&1 || true)" ;;
      nslookup) OUT="$(nslookup "$HOST" 2>&1 || true)" ;;
      traceroute) OUT="$(traceroute -m 8 -w 2 "$HOST" 2>&1 || true)" ;;
      *) send_json "400 Bad Request" '{"ok":false,"error":"Invalid tool"}'; exit 0 ;;
    esac
    send_json "200 OK" "{\"ok\":true,\"output\":\"$(json_str "$OUT")\"}"
    ;;
  processes)
    LINES=""
    while IFS= read -r line; do
      [ -z "$line" ] && continue
      ITEM="\"$(json_str "$line")\""
      if [ -z "$LINES" ]; then LINES="$ITEM"; else LINES="${LINES},${ITEM}"; fi
    done <<EOF
$(ps w 2>/dev/null | head -n 25)
EOF
    send_json "200 OK" "{\"ok\":true,\"lines\":[${LINES}]}"
    ;;
  crontab)
    LINES=""
    if [ -f /etc/crontabs/root ]; then
      while IFS= read -r line; do
        [ -z "$line" ] && continue
        ITEM="\"$(json_str "$line")\""
        if [ -z "$LINES" ]; then LINES="$ITEM"; else LINES="${LINES},${ITEM}"; fi
      done < /etc/crontabs/root
    fi
    send_json "200 OK" "{\"ok\":true,\"lines\":[${LINES}]}"
    ;;
  packages)
    Q="$(get_param q)"
    LINES=""
    while IFS= read -r line; do
      [ -z "$line" ] && continue
      ITEM="\"$(json_str "$line")\""
      if [ -z "$LINES" ]; then LINES="$ITEM"; else LINES="${LINES},${ITEM}"; fi
    done <<EOF
$(apk list --installed 2>/dev/null | awk '{print $1}' | grep -i "${Q:-}" | head -n 30)
EOF
    send_json "200 OK" "{\"ok\":true,\"packages\":[${LINES}]}"
    ;;
  reboot)
    (sleep 1; reboot) >/dev/null 2>&1 &
    send_json "200 OK" '{"ok":true}'
    ;;
  *)
    send_json "400 Bad Request" '{"ok":false,"error":"Unknown action"}'
    ;;
esac
