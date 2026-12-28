#!/bin/sh
export PATH="/usr/sbin:/usr/bin:/sbin:/bin"

send_json() {
  printf "Status: %s\r\n" "$1"
  printf "Content-Type: application/json\r\n"
  printf "Cache-Control: no-store\r\n\r\n"
  printf "%s\n" "$2"
}

SESSION="${HTTP_X_UBUS_SESSION:-}"
if [ -z "$SESSION" ]; then
  SESSION="$(printf '%s' "${QUERY_STRING:-}" | sed -n 's/.*session=\([a-fA-F0-9]*\).*/\1/p')"
fi
if [ "${#SESSION}" -lt 16 ] || [ "${#SESSION}" -gt 64 ] || [ -n "$(printf '%s' "$SESSION" | tr -d '0-9a-fA-F')" ]; then
  send_json "401 Unauthorized" '{"ok":false,"error":"Missing or invalid session token"}'
  exit 0
fi

if ! ubus call session get "{\"ubus_rpc_session\":\"$SESSION\"}" >/dev/null 2>&1; then
  send_json "401 Unauthorized" '{"ok":false,"error":"Session expired or unauthorized"}'
  exit 0
fi

ACTION="$(printf '%s' "${QUERY_STRING:-}" | sed -n 's/.*action=\([a-z]*\).*/\1/p')"
[ -z "$ACTION" ] && ACTION="status"

case "$ACTION" in
  on)
    uci set network.wan.peerdns="0"
    uci set network.proton0.auto="1"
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
    ifup proton0 >/dev/null 2>&1 || true
    /etc/init.d/firewall reload >/dev/null 2>&1 || true
    /etc/init.d/dnsmasq restart >/dev/null 2>&1 || true
    /etc/init.d/pbr restart >/dev/null 2>&1 || true
    sleep 2
    ;;
  off)
    uci set network.wan.peerdns="1"
    uci set network.proton0.auto="0"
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
    ifdown proton0 >/dev/null 2>&1 || true
    /etc/init.d/network reload >/dev/null 2>&1 || true
    /etc/init.d/firewall reload >/dev/null 2>&1 || true
    /etc/init.d/dnsmasq restart >/dev/null 2>&1 || true
    sleep 1
    ;;
  status)
    ;;
  *)
    send_json "400 Bad Request" '{"ok":false,"error":"Invalid action"}'
    exit 0
    ;;
esac

VPN_UP="false"
ifstatus proton0 2>/dev/null | grep -q '"up": true' && VPN_UP="true"

KILL_SWITCH="true"
uci -q get firewall.lan_wan >/dev/null 2>&1 && KILL_SWITCH="false"

PBR_ACTIVE="false"
[ "$(uci -q get pbr.config.enabled 2>/dev/null)" = "1" ] && PBR_ACTIVE="true"

ENDPOINT_HOST="$(uci -q get network.proton_peer.endpoint_host 2>/dev/null || echo "")"
ENDPOINT_PORT="$(uci -q get network.proton_peer.endpoint_port 2>/dev/null || echo "")"

send_json "200 OK" "{\"ok\":true,\"vpn_up\":${VPN_UP},\"kill_switch\":${KILL_SWITCH},\"pbr_active\":${PBR_ACTIVE},\"endpoint\":\"${ENDPOINT_HOST}:${ENDPOINT_PORT}\"}"
