package systemproxy

import (
	"context"
	"errors"
	"net/netip"
	"os/exec"
	"path/filepath"
	"strings"
)

func Supported(context.Context) bool { return true }

func Session([]string) error { return errors.New("unsupported") }

func applyPlatform(ctx context.Context, home, address string) error {
	a := adapter{
		read: func() (settings, error) {
			out, err := exec.CommandContext(ctx, "/system/bin/settings", "get", "global", "http_proxy").Output()
			return settings{"proxy": strings.TrimSpace(string(out))}, err
		},
		target: func(addr netip.AddrPort) settings { return settings{"proxy": addr.String()} },
		write: func(v settings) error {
			value := v["proxy"]
			if value == "" || value == "null" {
				value = ":0"
			}
			return exec.CommandContext(ctx, "/system/bin/settings", "put", "global", "http_proxy", value).Run()
		},
	}
	return a.update(filepath.Join(home, "system-proxy.json"), address)
}
