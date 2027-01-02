//go:build linux && !android

package systemproxy

import (
	"os"
	"path/filepath"
	"testing"
)

func TestDesktopAdapter(t *testing.T) {
	dir := t.TempDir()
	t.Setenv("PATH", dir)
	install := func(name, script string) {
		t.Helper()
		if err := os.WriteFile(filepath.Join(dir, name), []byte("#!/bin/sh\n"+script+"\n"), 0700); err != nil {
			t.Fatal(err)
		}
	}
	check := func(kind string, want bool) {
		t.Helper()
		if _, ok := desktopAdapter(kind); ok != want {
			t.Fatalf("%q: supported=%t, want %t", kind, ok, want)
		}
	}
	check("GNOME", false)
	check("KDE", false)
	install("gsettings", `[ "$*" = "writable org.gnome.system.proxy mode" ] && echo "$WRITABLE"`)
	t.Setenv("WRITABLE", "false")
	check("GNOME", false)
	t.Setenv("WRITABLE", "true")
	check("GNOME", true)
	install("dbus-send", "exit 1")
	install("kwriteconfig6", "exit 1")
	install("kreadconfig5", "exit 1")
	check("KDE", false)
	install("kwriteconfig5", "exit 1")
	check("KDE", true)
	check("", false)
	check("XFCE", false)
	if err := os.Remove(filepath.Join(dir, "kwriteconfig5")); err != nil {
		t.Fatal(err)
	}
	install("kreadconfig6", "exit 1")
	check("KDE", true)
}
