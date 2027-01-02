package host

import (
	"context"
	"encoding/json/jsontext"
	json "encoding/json/v2"
	"fmt"
	"io"
	"net"
	"net/http"
	"net/http/httptest"
	"net/url"
	"os"
	"os/exec"
	"path/filepath"
	"strings"
	"sync/atomic"
	"testing"
	"time"

	cfg "github.com/NetProxy-Project/NetProxy/src/netproxyd/internal/config"
	"github.com/NetProxy-Project/NetProxy/src/netproxyd/internal/service"
	"github.com/NetProxy-Project/NetProxy/src/netproxyd/internal/serviceapi"
)

func TestChainConfigTargetCore(t *testing.T) {
	core := targetCoreBinary(t)
	fakeAndroidPackages(t)
	prior := configProcessRunning
	configProcessRunning = func(string) bool { return false }
	defer func() { configProcessRunning = prior }()
	options, _ := targetCoreFixture(t, core, []byte(strings.Replace(testInboundConfig, `"backend": "ebpf"`, `"backend": "none"`, 1)))
	options.RuntimeDir = filepath.Join(options.Home, "runtime")
	const target = "netproxy/proxy_chains"
	const content = `{"proxy_chains":[{"tag":"Transit","hops":[{"resource":"default","tag":"CHECK_1"},{"resource":"secondary","tag":"CHECK_2"}]}]}`
	initial, err := ReadConfig(options, target)
	if err != nil {
		t.Fatal(err)
	}
	revision, err := ApplyConfigContent(t.Context(), options, target, []byte(content), false, initial["revision"])
	if err != nil {
		t.Fatal(err)
	}
	if _, err := NodeRemove(t.Context(), options, "default", "CHECK_1"); err == nil || !strings.Contains(err.Error(), "Transit") {
		t.Fatalf("referenced node deletion: %v", err)
	}
	if revision == initial["revision"] {
		t.Fatal("unchanged revision")
	}
	snapshot, err := ReadConfig(options, target)
	if err != nil || strings.Contains(snapshot["content"], "server") || revision != snapshot["revision"] {
		t.Fatalf("snapshot %v %v", snapshot, err)
	}
	if _, err = ApplyConfigContent(t.Context(), options, target, []byte(content), false, initial["revision"]); err != ErrConfigConflict {
		t.Fatalf("stale revision %v", err)
	}
	bad := strings.Replace(content, "CHECK_2", "missing", 1)
	if _, err = ApplyConfigContent(t.Context(), options, target, []byte(bad), false, revision); err == nil {
		t.Fatal("missing hop accepted")
	}
	raw := filepath.Join(options.SingBoxDir, "config.json")
	base := string(targetCoreRead(t, raw))
	if strings.Contains(base, "Transit") {
		t.Fatal("native config overwritten")
	}
	group := `{"type":"urltest","tag":"Auto","outbounds":["block"],"use_all_providers":true},{"type":"block","tag":"block"},`
	targetCoreWrite(t, raw, []byte(strings.Replace(base, `"outbounds": [`, `"outbounds": [`+group, 1)))
	for _, pair := range [][2]string{{"default", "CHECK_1"}, {"secondary", "CHECK_2"}} {
		dynamic := strings.Replace(content, fmt.Sprintf(`"resource":"%s","tag":"%s"`, pair[0], pair[1]), `"tag":"Auto"`, 1)
		if _, err = ApplyConfigContent(t.Context(), options, target, []byte(dynamic), true, revision); err != nil {
			t.Fatal(err)
		}
	}
	targetCoreWrite(t, raw, []byte(strings.Replace(base, `"final": "Proxy"`, `"final": "Transit"`, 1)))
	if _, err = ApplyConfigContent(t.Context(), options, target, []byte(`{"proxy_chains":[]}`), false, revision); err == nil {
		t.Fatal("removed referenced chain")
	}
}

func TestChainProjection(t *testing.T) {
	dir := t.TempDir()
	path := filepath.Join(dir, "provider.json")
	id := filepath.Base(dir)
	write := func(port int) {
		t.Helper()
		if err := os.WriteFile(path, fmt.Appendf(nil, `{"outbounds":[{"type":"socks","tag":"same/name","server":"127.0.0.1","server_port":%d}]}`, port), 0600); err != nil {
			t.Fatal(err)
		}
	}
	write(1010)
	p, _ := json.Marshal(map[string]string{"tag": "New name", "path": path})
	source := []byte(`{"outbounds":[{"type":"selector","tag":"Proxy","outbounds":["Auto"]},{"type":"urltest","tag":"Auto","use_all_providers":true,"outbounds":["block","local"]},{"type":"block","tag":"block"},{"type":"http","tag":"local","server":"127.0.0.1","server_port":1020}]}`)
	chain := cfg.ProxyChain{Tag: "two", Hops: []cfg.ChainHop{{Tag: "Auto"}, {Resource: id, Tag: "same/name"}}}
	compile := func() []chainNode {
		t.Helper()
		doc, err := configObject(source)
		if err != nil {
			t.Fatal(err)
		}
		if err = buildChains(doc, []jsontext.Value{p}, []cfg.ProxyChain{chain}, nil); err != nil {
			t.Fatal(err)
		}
		var out []chainNode
		if err = json.Unmarshal(doc["outbounds"], &out); err != nil {
			t.Fatal(err)
		}
		return out
	}
	for _, port := range []int{1010, 1011} {
		write(port)
		out := compile()
		last := out[len(out)-1]
		if len(out) != 7 || last.field("tag") != "two" || last.field("detour") != out[5].field("tag") || string(last["server_port"]) != fmt.Sprint(port) ||
			out[3]["detour"] != nil || out[5]["use_all_providers"] != nil || string(out[0]["outbounds"]) != `["Auto","two"]` {
			t.Fatalf("unexpected chain: %v", out)
		}
	}
	if err := os.WriteFile(path, []byte(`{"outbounds":[]}`), 0600); err != nil {
		t.Fatal(err)
	}
	out := compile()
	if len(out) != 5 || out[4].field("type") != "block" || out[4].field("tag") != "two" {
		t.Fatal("broken chain must fail closed")
	}
	module, _ := json.Marshal(cfg.HostConfig{ProxyChains: []cfg.ProxyChain{chain}, WiFi: cfg.DefaultModule().WiFi, API: cfg.DefaultModule().API})
	host := filepath.Join(dir, "netproxy.json")
	if err := os.WriteFile(host, module, 0600); err != nil {
		t.Fatal(err)
	}
	snapshot, err := service.ResolveConfiguredPolicyGroups(t.Context(), service.Options{HostConfig: host}, source)
	if err != nil || len(snapshot.Groups[0].Items) != 2 || snapshot.Groups[0].Items[1].Type != "chain" {
		t.Fatalf("offline: %+v %v", snapshot, err)
	}
}

func TestChainNativeDependencies(t *testing.T) {
	chains := []cfg.ProxyChain{{Tag: "via", Hops: []cfg.ChainHop{{Tag: "Group"}, {Tag: "exit", Resource: "local"}}}}
	for _, content := range []string{`{"outbounds":[]}`, `{"outbounds":[{"type":"selector","tag":"Group","outbounds":["via"]}]}`} {
		if err := validateChainGroups([]byte(content), chains); err == nil {
			t.Fatal("accepted deleted or circular group")
		}
	}
}

func TestChainRejectInvalid(t *testing.T) {
	source := []byte(`{"outbounds":[{"tag":"Proxy","type":"selector","outbounds":["a"]},{"tag":"a","type":"http","server":"localhost"},{"tag":"b","type":"tuic","server":"localhost"},{"tag":"c","type":"http","server":"localhost","detour":"a"},{"tag":"d","type":"direct"},{"tag":"e","type":"urltest","outbounds":["bad"]}]}`)
	for _, tags := range [][]string{{"a"}, {"a", "a"}, {"a", "b"}, {"c", "a"}, {"d", "a"}, {"Proxy", "a"}, {"e", "a"}, {"bad", "a"}, {"missing", "a"}} {
		chain := cfg.ProxyChain{Tag: "bad"}
		for _, tag := range tags {
			chain.Hops = append(chain.Hops, cfg.ChainHop{Tag: tag})
		}
		doc, _ := configObject(source)
		chains := []cfg.ProxyChain{chain}
		if cfg.ValidateChains(chains) == nil && buildChains(doc, nil, chains, map[string]bool{"bad": true}) == nil {
			t.Errorf("accepted %v", tags)
		}
	}
}

// Each fixture proxy accepts only the next loopback address. A successful response
// and a hit at each hop verify dial order, not just the shape of the generated JSON.
func TestChainTargetCore(t *testing.T) {
	core := targetCoreBinary(t)
	t.Run("route", func(t *testing.T) { runChainCore(t, core, false) })
	t.Run("delay", func(t *testing.T) { runChainCore(t, core, true) })
}

func runChainCore(t *testing.T, core string, delay bool) {
	dir := t.TempDir()
	target := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) { time.Sleep(5 * time.Millisecond); w.WriteHeader(204) }))
	defer target.Close()
	next := target.Listener.Addr().String()
	var hits [3]atomic.Int32
	nodes := []any{map[string]any{"type": "selector", "tag": "Proxy", "outbounds": []string{"three"}}}
	chain := cfg.ProxyChain{Tag: "three", Hops: make([]cfg.ChainHop, len(hits))}
	for i := len(hits) - 1; i >= 0; i-- {
		address := next
		proxy := httptest.NewServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
			if r.Method != "CONNECT" || r.Host != address {
				w.WriteHeader(403)
				return
			}
			hits[i].Add(1)
			remote, err := net.DialTimeout("tcp", address, time.Second)
			if err != nil {
				w.WriteHeader(502)
				return
			}
			defer remote.Close()
			local, _, err := w.(http.Hijacker).Hijack()
			if err != nil {
				return
			}
			defer local.Close()
			io.WriteString(local, "HTTP/1.1 200 OK\r\n\r\n")
			go io.Copy(remote, local)
			io.Copy(local, remote)
		}))
		defer proxy.Close()
		next = proxy.Listener.Addr().String()
		tag := fmt.Sprintf("node%d", i)
		chain.Hops[i].Tag = tag
		nodes = append(nodes, map[string]any{"type": "http", "tag": tag, "server": "127.0.0.1", "server_port": proxy.Listener.Addr().(*net.TCPAddr).Port})
	}
	listener, err := net.Listen("tcp", "127.0.0.1:0")
	if err != nil {
		t.Fatal(err)
	}
	address := listener.Addr().(*net.TCPAddr)
	listener.Close()
	doc := map[string]jsontext.Value{"inbounds": fmt.Appendf(nil, `[{"type":"mixed","listen":"127.0.0.1","listen_port":%d}]`, address.Port)}
	if delay {
		delete(doc, "inbounds")
		doc["services"] = fmt.Appendf(nil, `[{"type":"api","listen":"127.0.0.1","listen_port":%d,"secret":"fixture"}]`, address.Port)
		nodes = append(nodes, map[string]any{"type": "urltest", "tag": "probe", "outbounds": []string{"three"}, "url": target.URL})
	}
	doc["outbounds"], _ = json.Marshal(nodes)
	if err := buildChains(doc, nil, []cfg.ProxyChain{chain}, map[string]bool{"three": true}); err != nil {
		t.Fatal(err)
	}
	data, _ := json.Marshal(doc)
	path := filepath.Join(dir, "config.json")
	if err := os.WriteFile(path, data, 0600); err != nil {
		t.Fatal(err)
	}
	ctx, cancel := context.WithTimeout(t.Context(), 10*time.Second)
	defer cancel()
	cmd := exec.CommandContext(ctx, core, "run", "-c", path)
	cmd.Dir = dir
	var log strings.Builder
	cmd.Stderr = &log
	if err := cmd.Start(); err != nil {
		t.Fatal(err)
	}
	defer func() {
		cancel()
		cmd.Wait()
		if t.Failed() {
			t.Log(log.String())
		}
	}()
	if delay {
		api, err := serviceapi.New(address.String(), "fixture")
		if err != nil {
			t.Fatal(err)
		}
		defer api.Close()
		for {
			if _, err = api.Ready(ctx); err == nil {
				break
			}
			if ctx.Err() != nil {
				t.Fatal(err)
			}
			time.Sleep(50 * time.Millisecond)
		}
		if err = api.URLTest(ctx, "probe"); err != nil {
			t.Fatal(err)
		}
		for ctx.Err() == nil {
			groups, err := api.Groups(ctx)
			if err != nil {
				t.Fatal(err)
			}
			for _, group := range groups {
				if group.Tag != "Proxy" {
					continue
				}
				for _, member := range group.Items {
					if member.Tag == "three" && member.URLTestDelay > 0 && hits[2].Load() > 0 {
						t.Logf("Service API: %s %dms", member.Tag, member.URLTestDelay)
						return
					}
				}
			}
			time.Sleep(50 * time.Millisecond)
		}
		t.Fatal("missing chain delay")
	}
	proxyURL, _ := url.Parse("socks5://" + address.String())
	client := http.Client{Transport: &http.Transport{Proxy: http.ProxyURL(proxyURL), DisableKeepAlives: true}, Timeout: 2 * time.Second}
	for {
		response, err := client.Get(target.URL)
		if err == nil {
			response.Body.Close()
			if response.StatusCode != 204 {
				t.Fatal(response.Status)
			}
			break
		}
		if ctx.Err() != nil || hits[0].Load() > 0 {
			t.Fatal(err)
		}
		time.Sleep(40 * time.Millisecond)
	}
	for i := range hits {
		if hits[i].Load() != 1 {
			t.Fatalf("hop %d got %d hits", i, hits[i].Load())
		}
	}
}
