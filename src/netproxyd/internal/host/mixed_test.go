package host

import (
	"bytes"
	json "encoding/json/v2"
	"os"
	"path/filepath"
	"testing"

	"github.com/NetProxy-Project/NetProxy/src/netproxyd/internal/inbound"
	"github.com/NetProxy-Project/NetProxy/src/netproxyd/internal/paths"
	"github.com/NetProxy-Project/NetProxy/src/netproxyd/internal/platform"
)

func TestMixedMigration(t *testing.T) {
	options, old, _, _ := inboundApplyFixture(t, "tun", false)
	main := paths.SingBoxConfig(options.SingBoxDir)
	original := []byte(`{"inbounds":[{"type":"mixed","tag":"mixed-in","listen":"127.0.0.1","listen_port":8001,"users":[{"username":"fixture","password":"a:b@"}],"udp_timeout":"4m"},{"type":"mixed","tag":"custom","listen_port":1081}]}`)
	write := func(path string, data []byte) {
		t.Helper()
		if err := os.WriteFile(path, data, 0600); err != nil {
			t.Fatal(err)
		}
	}
	read := func(path string) []byte {
		t.Helper()
		v, err := os.ReadFile(path)
		if err != nil {
			t.Fatal(err)
		}
		return v
	}
	write(main, original)
	preview := options
	if err := upgradeCoreConfig(t.Context(), &preview, t.TempDir()); err != nil {
		t.Fatal(err)
	}
	if !bytes.Equal(old, read(options.InboundConfig)) || !bytes.Equal(original, read(main)) {
		t.Fatal("预检改写了持久配置")
	}
	// 模拟只写完入站设置时安装被打断。
	write(options.InboundConfig, read(preview.InboundConfig))
	for range 2 {
		if err := upgradeCoreConfig(t.Context(), &options, ""); err != nil {
			t.Fatal(err)
		}
	}
	if !bytes.Contains(read(main), []byte("custom")) || bytes.Contains(read(main), []byte("mixed-in")) {
		t.Fatal("自定义入站被改变")
	}
	cfg, err := inbound.Load(options.InboundConfig)
	if err != nil {
		t.Fatal(err)
	}
	cfg.Backend = "none"
	cfg.App.Enabled = true
	built, err := cfg.BuildWithResolver(nil)
	if err != nil || len(built.Runtime.Inbounds) != 1 || built.Runtime.ProcessPolicy != nil {
		t.Fatal("独立入站", err)
	}
	data, err := json.Marshal(built.Runtime)
	if err != nil || !bytes.Contains(data, []byte("4m")) || bytes.Contains(data, []byte("set_system_proxy")) {
		t.Fatal("原生字段未保留或混入宿主字段", err)
	}
	path := filepath.Join(t.TempDir(), "runtime.json")
	write(path, data)
	if inbound.RuntimeProxyURL(path) != "http://fixture:a%3Ab%40@127.0.0.1:8001" {
		t.Fatal("未按运行时生成代理地址")
	}
	write(main, []byte(`{"inbounds":[]}`))
	cfg.Mixed = nil
	if err := prepareManagedConfig(options, &cfg); err == nil {
		t.Fatal("未阻止关闭所有入站")
	}
}

func TestMixedPartitionWhileStopped(t *testing.T) {
	options, before, _, running := inboundApplyFixture(t, "tun", false)
	save := func(part, data string) {
		t.Helper()
		target := "inbound/" + part
		read, err := ReadConfig(options, target)
		if err != nil {
			t.Fatal(err)
		}
		rev, err := ApplyConfig(t.Context(), options, target, writeSectionSource(t, data), false, read["revision"])
		if err != nil {
			t.Fatal(err)
		}
		saved, err := ReadConfig(options, target)
		if err != nil || rev != saved["revision"] || !inboundJSONEqual([]byte(saved["content"]), []byte(data)) {
			t.Fatal("入站分区未正确保存", part, err)
		}
	}
	save("mixed", `{"mixed":{"enabled":true,"listen":"0.0.0.0","listen_port":8090,"set_system_proxy":true}}`)
	save("backend", `{"backend":"none"}`)
	old, _ := configObject(before)
	now, _ := configObject(inboundDisk(t, options))
	for _, key := range []string{"app", "tun", "ebpf", "root_policy"} {
		if !inboundJSONEqual(old[key], now[key]) {
			t.Fatal(key)
		}
	}
	prepared, err := Prepare(t.Context(), options)
	if err != nil || prepared.Backend != "none" || prepared.SystemProxy != "127.0.0.1:8090" || *running {
		t.Fatal("仅生成配置时不应启动服务", err)
	}
	raw, err := os.ReadFile(prepared.Config)
	if err != nil || bytes.Contains(raw, []byte("netproxy-in")) || bytes.Contains(raw, []byte("set_system_proxy")) || !bytes.Contains(raw, []byte("user-mixed")) || !bytes.Contains(raw, []byte("mixed-in")) {
		t.Fatal("运行时入站组合有误", err)
	}
	save("backend", `{"backend":"tun"}`)
	assertInboundJournalAbsent(t, options)
}

func TestDefaultMixedCombinations(t *testing.T) {
	for _, target := range []platform.OS{platform.Android, platform.Linux, platform.Windows} {
		data, err := os.ReadFile(filepath.Join("..", "..", "..", "defaults", "inbound", string(target)+".json"))
		if err != nil {
			t.Fatal(err)
		}
		cfg, err := inbound.ParseFor(data, target)
		if err != nil || cfg.Backend != "tun" || cfg.SystemProxyAddress() != "" || cfg.MixedOptions().LocalAddress() != "127.0.0.1:7080" {
			t.Fatal(target, err)
		}
		for _, backend := range []string{"none", "tun", "ebpf"} {
			if backend == "ebpf" && target == platform.Windows {
				continue
			}
			cfg.Backend = backend
			count := 2
			if backend == "none" {
				count = 1
			}
			built, err := cfg.Build(t.Context())
			if err != nil || len(built.Runtime.Inbounds) != count {
				t.Fatal(target, backend, err)
			}
			disabled := cfg
			disabled.Mixed = []byte(`{"enabled":false}`)
			built, err = disabled.Build(t.Context())
			if err != nil || len(built.Runtime.Inbounds) != count-1 {
				t.Fatal("关闭 MIXED", target, backend, err)
			}
		}
	}
}
