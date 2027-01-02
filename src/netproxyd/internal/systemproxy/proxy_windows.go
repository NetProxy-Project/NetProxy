package systemproxy

import (
	"context"
	"net/netip"
	"os"
	"os/exec"
	"path/filepath"
	"strconv"
	"syscall"
	"unsafe"

	"golang.org/x/sys/windows"
)

func Supported(context.Context) bool { return true }

// WinINet 的作用域是当前用户，不能在 LocalSystem 服务里直接设置。
func applyPlatform(ctx context.Context, home, address string) error {
	var token windows.Token
	id := windows.WTSGetActiveConsoleSessionId()
	if id == 0xffffffff {
		return errNoSession
	}
	if err := windows.WTSQueryUserToken(id, &token); err != nil {
		if err == windows.ERROR_NO_TOKEN {
			return errNoSession
		}
		return err
	}
	defer token.Close()
	exe, err := os.Executable()
	if err != nil {
		return err
	}
	command := exec.CommandContext(ctx, exe, "proxy-session", address)
	command.SysProcAttr = &syscall.SysProcAttr{Token: syscall.Token(token), NoInheritHandles: true, HideWindow: true, CreationFlags: windows.CREATE_NO_WINDOW}
	command.Dir = filepath.Dir(exe)
	command.Env, err = token.Environ(false)
	if err != nil {
		return err
	}
	return command.Run()
}

func Session(args []string) error {
	if len(args) != 1 {
		return os.ErrInvalid
	}
	dir, err := windows.KnownFolderPath(windows.FOLDERID_LocalAppData, 0)
	if err != nil {
		return err
	}
	a := adapter{
		read:   func() (settings, error) { return connectionOptions(nil) },
		target: func(addr netip.AddrPort) settings { return settings{"flags": "3", "server": addr.String()} },
		write:  func(s settings) error { _, err := connectionOptions(s); return err },
	}
	return a.update(filepath.Join(dir, "NetProxy", "system-proxy.json"), args[0])
}

// INTERNET_PER_CONN_OPTION 的联合体分别保存 DWORD 和字符串。只改标志与地址，保留例外列表和 PAC 地址。
func connectionOptions(value settings) (settings, error) {
	const perConnection = 75
	var pair struct {
		flagsOption  uint32
		flags        uint64
		serverOption uint32
		server       *uint16
	}
	pair.flagsOption, pair.serverOption = 10, 2 // 查询用户界面的配置，而非自动探测的结果。
	list := struct {
		size          uint32
		connection    *uint16
		count, failed uint32
		items         unsafe.Pointer
	}{count: 2, items: unsafe.Pointer(&pair)}
	list.size = uint32(unsafe.Sizeof(list))
	api := windows.NewLazySystemDLL("wininet.dll")
	if value == nil {
		size := list.size
		ok, _, err := api.NewProc("InternetQueryOptionW").Call(0, perConnection, uintptr(unsafe.Pointer(&list)), uintptr(unsafe.Pointer(&size)))
		if ok == 0 {
			return nil, err
		}
		if pair.server != nil {
			defer windows.NewLazySystemDLL("kernel32.dll").NewProc("GlobalFree").Call(uintptr(unsafe.Pointer(pair.server)))
		}
		return settings{"flags": strconv.FormatUint(uint64(uint32(pair.flags)), 10), "server": windows.UTF16PtrToString(pair.server)}, nil
	}
	flags, err := strconv.ParseUint(value["flags"], 10, 32)
	if err != nil {
		return nil, err
	}
	pair.flagsOption, pair.flags = 1, flags
	pair.server, err = windows.UTF16PtrFromString(value["server"])
	if err != nil {
		return nil, err
	}
	set := api.NewProc("InternetSetOptionW")
	if ok, _, err := set.Call(0, perConnection, uintptr(unsafe.Pointer(&list)), uintptr(list.size)); ok == 0 {
		return nil, err
	}
	for _, option := range []uintptr{39, 95, 37} {
		set.Call(0, option, 0, 0)
	}
	return nil, nil
}
