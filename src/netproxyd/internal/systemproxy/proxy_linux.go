//go:build linux && !android

package systemproxy

import (
	"bufio"
	"context"
	"errors"
	"fmt"
	"net"
	"net/netip"
	"os"
	"os/exec"
	"path/filepath"
	"strconv"
	"strings"
	"sync"
	"time"
)

var desktop struct {
	sync.Mutex
	until     time.Time
	available bool
}

// /info 也用于启动探测，短时复用结果，不能一直缓存登录前的状态。
func Supported(ctx context.Context) bool {
	desktop.Lock()
	defer desktop.Unlock()
	if time.Now().After(desktop.until) {
		ctx, cancel := context.WithTimeout(ctx, 450*time.Millisecond)
		defer cancel()
		desktop.available = requestSession(ctx, "probe") == nil
		desktop.until = time.Now().Add(5 * time.Second)
	}
	return desktop.available
}

func applyPlatform(ctx context.Context, home, address string) error {
	return requestSession(ctx, address)
}

// systemd 套接字只接受 netproxy 服务用户的请求，桌面命令在本地会话中运行。
func requestSession(ctx context.Context, address string) error {
	conn, err := (&net.Dialer{}).DialContext(ctx, "unix", "/run/netproxy-proxy.sock")
	if err != nil {
		return err
	}
	defer conn.Close()
	deadline, _ := ctx.Deadline()
	conn.SetDeadline(deadline)
	if _, err = fmt.Fprintln(conn, address); err != nil {
		return err
	}
	reply, err := bufio.NewReader(conn).ReadString('\n')
	if reply == "unsupported\n" {
		return errors.ErrUnsupported
	}
	if reply == "pending\n" {
		return errNoSession
	}
	if err != nil || reply != "ok\n" {
		return errors.New("未找到可用的 GNOME 或 KDE 桌面会话")
	}
	return nil
}

func Session(args []string) error {
	if os.Geteuid() == 0 || len(args) != 0 {
		return os.ErrInvalid
	}
	address, err := bufio.NewReader(os.Stdin).ReadString('\n')
	if err != nil {
		return err
	}
	address = strings.TrimSpace(address)
	kind := os.Getenv("XDG_CURRENT_DESKTOP")
	a, ok := desktopAdapter(kind)
	if !ok {
		fmt.Println("unsupported")
		return nil
	}
	if address == "probe" {
		fmt.Println("ok")
		return nil
	}
	dir, err := os.UserConfigDir()
	if err != nil {
		return err
	}
	dir = filepath.Join(dir, "netproxy", strings.ToLower(kind)+".json")
	if err := a.update(dir, address); err != nil {
		return err
	}
	fmt.Println("ok")
	return nil
}

func desktopAdapter(kind string) (adapter, bool) {
	switch kind {
	case "GNOME":
		out, err := exec.Command("gsettings", "writable", "org.gnome.system.proxy", "mode").Output()
		return gnome(), err == nil && strings.TrimSpace(string(out)) == "true"
	case "KDE":
		installed := func(name string) bool { _, err := exec.LookPath(name); return err == nil }
		for _, version := range []string{"6", "5"} {
			if installed("kreadconfig"+version) && installed("kwriteconfig"+version) && installed("dbus-send") {
				return kde(version), true
			}
		}
	}
	return adapter{}, false
}

func gnome() adapter {
	// 先写地址，最后一次切换模式。
	keys := []string{"http.host", "http.port", "https.host", "https.port", "socks.host", "socks.port", "mode"}
	command := func(action, field string, value ...string) *exec.Cmd {
		part, key, found := strings.Cut(field, ".")
		schema := "org.gnome.system.proxy"
		if found {
			schema += "." + part
		} else {
			key = field
		}
		return exec.Command("gsettings", append([]string{action, schema, key}, value...)...)
	}
	return adapter{
		read: func() (settings, error) {
			values := settings{}
			for _, key := range keys {
				out, err := command("get", key).Output()
				if err != nil {
					return nil, err
				}
				values[key] = strings.TrimSpace(string(out))
			}
			return values, nil
		},
		target: func(addr netip.AddrPort) settings {
			values := settings{"mode": "'manual'"}
			for _, p := range []string{"http", "https", "socks"} {
				values[p+".host"] = "'" + addr.Addr().String() + "'"
				values[p+".port"] = strconv.Itoa(int(addr.Port()))
			}
			return values
		},
		write: func(values settings) error {
			for _, key := range keys {
				if err := command("set", key, values[key]).Run(); err != nil {
					return err
				}
			}
			return nil
		},
	}
}

func kde(version string) adapter {
	keys := []string{"httpProxy", "httpsProxy", "socksProxy", "ProxyType"}
	command := func(action, key string, args ...string) *exec.Cmd {
		return exec.Command("k"+action+"config"+version, append([]string{"--file", "kioslaverc", "--group", "Proxy Settings", "--key", key}, args...)...)
	}
	return adapter{
		read: func() (settings, error) {
			values := settings{}
			for _, key := range keys {
				out, err := command("read", key).Output()
				if err != nil {
					return nil, err
				}
				values[key] = strings.TrimSpace(string(out))
			}
			return values, nil
		},
		target: func(addr netip.AddrPort) settings {
			http := "http://" + addr.String()
			return settings{"httpProxy": http, "httpsProxy": http, "socksProxy": "socks://" + addr.String(), "ProxyType": "1"}
		},
		write: func(values settings) error {
			for _, key := range keys {
				if err := command("write", key, "--", values[key]).Run(); err != nil {
					return err
				}
			}
			return exec.Command("dbus-send", "--type=signal", "/KIO/Scheduler", "org.kde.KIO.Scheduler.reparseSlaveConfiguration", "string:''").Run()
		},
	}
}
