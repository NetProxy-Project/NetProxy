package systemproxy

import (
	"errors"
	"net/netip"
	"path/filepath"
	"testing"
)

func TestOwnershipAndRestore(t *testing.T) {
	for _, scenario := range []string{"restore", "user-change", "failure"} {
		t.Run(scenario, func(t *testing.T) {
			path := filepath.Join(t.TempDir(), "backup.json")
			current := settings{"server": "prior"}
			a := adapter{
				read:   func() (settings, error) { return current, nil },
				target: func(addr netip.AddrPort) settings { return settings{"server": addr.String()} },
				write: func(v settings) error {
					current = v
					if scenario == "failure" && v["server"] == "127.0.0.1:7081" {
						return errors.New("fixture")
					}
					return nil
				},
			}
			if err := a.update(path, "127.0.0.1:7080"); err != nil {
				t.Fatal(err)
			}
			if err := a.update(path, "127.0.0.1:7081"); (err != nil) != (scenario == "failure") {
				t.Fatal(err)
			}
			want := "prior"
			if scenario == "user-change" {
				want = "manual"
				current = settings{"server": want}
				for range 2 {
					if err := a.update(path, "127.0.0.1:7081"); err != nil || current["server"] != want {
						t.Fatal("重载覆盖了用户的代理", err)
					}
				}
			}
			if err := a.update(path, ""); err != nil || current["server"] != want {
				t.Fatal("未恢复原设置或覆盖外部更新", err)
			}
		})
	}
}
