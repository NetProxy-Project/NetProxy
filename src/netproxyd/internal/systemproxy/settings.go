// Package systemproxy 在设备用户会话中管理系统代理，不改变内核的路由策略。
package systemproxy

import (
	"context"
	json "encoding/json/v2"
	"errors"
	"fmt"
	"log"
	"maps"
	"net/netip"
	"os"
	"path/filepath"
	"sync"
	"time"

	"github.com/NetProxy-Project/NetProxy/src/netproxyd/internal/provider"
)

type settings map[string]string

type snapshot struct {
	Original settings
	Applied  settings
}

type adapter struct {
	read   func() (settings, error)
	target func(netip.AddrPort) settings
	write  func(settings) error
}

func (a adapter) update(path, address string) error {
	var saved snapshot
	data, err := os.ReadFile(path)
	owned := err == nil
	if owned {
		if err := json.Unmarshal(data, &saved); err != nil {
			return err
		}
	} else if !os.IsNotExist(err) {
		return err
	} else if address == "" {
		return nil
	}
	current, err := a.read()
	if err != nil {
		return err
	}
	if owned && !maps.Equal(current, saved.Applied) {
		// 用户或其他代理软件已接手，直到关闭前的后续重载也不能改写。
		if address != "" {
			return nil
		}
		return os.Remove(path)
	}
	if address == "" {
		if err := a.write(saved.Original); err != nil {
			return err
		}
		return os.Remove(path)
	}
	addr, err := netip.ParseAddrPort(address)
	if err != nil || !addr.Addr().IsLoopback() || addr.Port() == 0 {
		return errors.New("系统代理仅支持本机地址")
	}
	next := a.target(addr)
	if maps.Equal(current, next) {
		return nil
	}
	if !owned {
		saved.Original = current
	}
	saved.Applied = next
	record, err := json.Marshal(saved)
	if err != nil {
		return err
	}
	if err := os.MkdirAll(filepath.Dir(path), 0700); err != nil {
		return err
	}
	if err := provider.WriteAtomic(path, record, 0600); err != nil {
		return err
	}
	if err := a.write(next); err != nil {
		restore := a.write(current)
		if restore == nil {
			if owned {
				restore = provider.WriteAtomic(path, data, 0600)
			} else {
				restore = os.Remove(path)
			}
		}
		return errors.Join(err, restore)
	}
	return nil
}

var (
	mu           sync.Mutex
	pending      *time.Timer
	errNoSession = errors.New("桌面尚未登录")
)

// Apply 记录仅供宿主复原的标记。默认未启用时不访问系统设置，也不启动会话进程。
func Apply(home, address string) error {
	mu.Lock()
	defer mu.Unlock()
	if pending != nil {
		pending.Stop()
		pending = nil
	}
	marker := filepath.Join(home, "system-proxy.active")
	if address == "" {
		if _, err := os.Stat(marker); os.IsNotExist(err) {
			return nil
		} else if err != nil {
			return err
		}
	} else if err := provider.WriteAtomic(marker, []byte(address), 0600); err != nil {
		return err
	}
	return syncSession(home, address, marker)
}

// 系统服务可能早于桌面登录。只在等待会话期间重试，停止或新配置会取消旧任务。
func syncSession(home, address, marker string) error {
	ctx, cancel := context.WithTimeout(context.Background(), 8*time.Second)
	defer cancel()
	if err := applyPlatform(ctx, home, address); errors.Is(err, errNoSession) {
		var timer *time.Timer
		timer = time.AfterFunc(15*time.Second, func() {
			mu.Lock()
			defer mu.Unlock()
			if pending != timer {
				return
			}
			pending = nil
			if err := syncSession(home, address, marker); err != nil {
				log.Print(err)
			}
		})
		pending = timer
		return nil
	} else if errors.Is(err, errors.ErrUnsupported) {
		// 已保存的偏好不能阻止在其他桌面启动内核，保留待恢复标记。
		log.Print("当前桌面不支持系统代理，跳过设置")
		return nil
	} else if err != nil {
		return fmt.Errorf("系统代理设置失败，请检查本机桌面会话或权限: %w", err)
	}
	if address == "" {
		return os.Remove(marker)
	}
	return nil
}
