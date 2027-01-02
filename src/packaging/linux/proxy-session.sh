#!/bin/sh
# 文件: proxy-session.sh
# 功能: 定位当前物理桌面，降权后再由宿主读取本地代理请求。
# 用法: 由 netproxy-proxy@.service 按需调用。
# 依赖: loginctl、setpriv、GNOME 或 KDE 桌面工具
set -eu
unsupported() { echo unsupported; exit 0; }
session=$(loginctl show-seat seat0 --property=ActiveSession --value) || unsupported
if [ -z "$session" ] || [ "$(loginctl show-session "$session" --property=Class --value)" = greeter ]; then
    echo pending
    exit 0
fi
uid=$(loginctl show-session "$session" --property=User --value)
case "$uid" in ''|0|*[!0-9]*) exit 1 ;; esac
case "$(loginctl show-session "$session" --property=Type --value)" in
  x11|wayland) ;;
  *) unsupported ;;
esac
desktop=$(loginctl show-session "$session" --property=Desktop --value)
case "$desktop" in
  *[Kk][Dd][Ee]*|*plasma*) desktop=KDE ;;
  *[Gg][Nn][Oo][Mm][Ee]*|ubuntu|ubuntu-xorg) desktop=GNOME ;;
  *) unsupported ;;
esac
runtime=/run/user/$uid
if [ ! -S "$runtime/bus" ]; then
    echo pending
    exit 0
fi
exec setpriv --reuid="$uid" --regid="$(id -g "$uid")" --init-groups --reset-env \
    env PATH=/usr/bin:/bin XDG_RUNTIME_DIR="$runtime" XDG_CURRENT_DESKTOP="$desktop" \
    DBUS_SESSION_BUS_ADDRESS="unix:path=$runtime/bus" /opt/netproxy/host/bin/netproxyd proxy-session
