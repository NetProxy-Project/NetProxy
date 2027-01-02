package host

import (
	"bytes"
	"context"
	"encoding/json/jsontext"
	json "encoding/json/v2"
	"fmt"
	"os"
	"path/filepath"
	"slices"
	"strings"

	"github.com/NetProxy-Project/NetProxy/src/netproxyd/internal/inbound"
	"github.com/NetProxy-Project/NetProxy/src/netproxyd/internal/paths"
	"github.com/NetProxy-Project/NetProxy/src/netproxyd/internal/platform"
)

// 安装预检只转换隔离副本；新版宿主恢复事务后才原子更新持久配置。
func upgradeCoreConfig(ctx context.Context, options *Options, preview string) error {
	mainPath := paths.SingBoxConfig(options.SingBoxDir)
	files := []string{options.InboundConfig, mainPath}
	_, release, err := lockConfigFiles(ctx, *options, files...)
	if err != nil {
		return err
	}
	defer release()
	// 两份配置都通过迁移检查后再写入，避免某个字段冲突时只更新了一份。
	changes := make(map[string][]byte)
	original := make(map[string][]byte)
	for _, path := range files {
		content, err := os.ReadFile(path)
		if os.IsNotExist(err) {
			continue
		}
		if err != nil {
			return err
		}
		original[path] = content
		inbound := path == options.InboundConfig
		var next []byte
		if inbound && options.Platform == platform.Linux {
			next, err = addLinuxEBPF(content, paths.New(options.InstallRoot).Defaults())
		} else {
			next, err = upgradeCoreFields(content, inbound)
		}
		if err != nil {
			return fmt.Errorf("升级 %s 失败: %w", filepath.Base(path), err)
		}
		if next != nil {
			changes[path] = next
			original[path] = next
		}
	}
	if err := migrateMixed(original, changes, mainPath, options.InboundConfig); err != nil {
		return err
	}
	// 先写入站再删除主配置中的旧项，中断后可按内容相等安全续写。
	for _, path := range files {
		next := changes[path]
		if next == nil {
			continue
		}
		if preview != "" {
			if path == options.InboundConfig {
				options.InboundConfig = filepath.Join(preview, "inbound.json")
				path = options.InboundConfig
			} else {
				options.SingBoxDir = filepath.Join(preview, "singbox")
				path = paths.SingBoxConfig(options.SingBoxDir)
			}
		}

		if err := writeConfigAtomic(path, next, 0600); err != nil {
			return err
		}
	}
	return nil
}

func migrateMixed(files, changes map[string][]byte, mainPath, inboundPath string) error {
	if files[mainPath] == nil || files[inboundPath] == nil {
		return nil
	}
	main, err := configObject(files[mainPath])
	if err != nil || main["inbounds"] == nil {
		return err
	}
	var items []jsontext.Value
	if err := json.Unmarshal(main["inbounds"], &items); err != nil {
		return err
	}
	var mixed jsontext.Value
	for i, raw := range items {
		var id struct {
			Type string `json:"type"`
			Tag  string `json:"tag"`
		}
		if json.Unmarshal(raw, &id) != nil || id.Type != "mixed" || id.Tag != inbound.MixedTag {
			continue
		}
		if mixed != nil {
			return fmt.Errorf("主配置存在多个 mixed-in 入站")
		}
		fields, err := configObject(raw)
		if err != nil {
			return err
		}
		delete(fields, "tag")
		delete(fields, "type")
		fields["enabled"] = jsontext.Value("true")
		if fields["listen"] == nil {
			fields["listen"] = jsontext.Value(`"127.0.0.1"`)
		}
		mixed, err = json.Marshal(fields, json.Deterministic(true))
		if err != nil {
			return err
		}
		items[i] = nil
	}
	if mixed == nil {
		return nil
	}
	managed, err := configObject(files[inboundPath])
	if err != nil {
		return err
	}
	if old := managed["mixed"]; old != nil && (old.Compact() != nil || !bytes.Equal(old, mixed)) {
		return fmt.Errorf("主配置的 mixed-in 与入站设置冲突，请保留一份")
	}
	managed["mixed"] = mixed
	changes[inboundPath], err = json.Marshal(managed, json.Deterministic(true), jsontext.WithIndent("  "))
	if err != nil {
		return err
	}
	main["inbounds"], err = json.Marshal(slices.DeleteFunc(items, func(v jsontext.Value) bool { return v == nil }))
	if err != nil {
		return err
	}
	changes[mainPath], err = json.Marshal(main, json.Deterministic(true), jsontext.WithIndent("  "))
	return err
}

// 已安装的 Linux 配置只补缺失的分区，不改变后端和用户的 TUN 参数。
func addLinuxEBPF(content []byte, defaults string) ([]byte, error) {
	object, err := configObject(content)
	if err != nil || object["ebpf"] != nil || object["backend"] == nil {
		return nil, err
	}
	template, err := DefaultConfig(defaults, platform.Linux, "inbound")
	if err != nil {
		return nil, err
	}
	fields, err := configObject(template)
	if err != nil {
		return nil, err
	}
	if fields["ebpf"] == nil {
		return nil, fmt.Errorf("缺少 Linux eBPF 默认配置")
	}
	section, err := sectionContent(fields, "ebpf")
	if err != nil {
		return nil, err
	}
	next, _, err := prepareConfigEdit(content, section, "ebpf", "")
	return next, err
}

// 按 JSON 路径迁移，保留规则顺序、排版和同名字符串值。
func upgradeCoreFields(content []byte, inbound bool) ([]byte, error) {
	old, replacement := "match_only", `"route_only"`
	if inbound {
		old, replacement = "default_interface", `"allow_default_upstream_interface"`
	}
	if inbound && !bytes.Contains(content, []byte(old)) && !bytes.Contains(content, []byte(`\u`)) {
		return nil, nil
	}
	var out []byte
	start, route := 0, 0
	dec := jsontext.NewDecoder(bytes.NewReader(content))
	for dec.PeekKind() != 0 {
		token, err := dec.ReadToken()
		if err != nil {
			return nil, err
		}
		if !inbound {
			switch {
			case token.Kind() == '{' && dec.StackDepth() == 2 && dec.StackPointer() == "/route":
				route = int(dec.InputOffset())
			case token.Kind() == '"' && token.String() == "find_process" && dec.StackPointer() == "/route/find_process":
				route = 0 // 显式关闭的配置也应保留。
			}
		}
		if token.Kind() != '"' || token.String() != old {
			continue
		}
		path := string(dec.StackPointer())
		if inbound {
			if path != "/ebpf/shared/default_interface" {
				continue
			}
		} else if !strings.HasPrefix(path, "/route/rules/") || !strings.HasSuffix(path, "/match_only") || strings.Count(path, "/") != 4 {
			continue
		}
		if kind := dec.PeekKind(); kind != 't' && kind != 'f' {
			return nil, fmt.Errorf("%s 必须是布尔值", path)
		}
		end := int(dec.InputOffset())
		begin := bytes.LastIndexByte(content[:end-1], '"')
		out = append(out, content[start:begin]...)
		out = append(out, replacement...)
		start = end
	}
	if out == nil && route == 0 {
		return nil, nil
	}
	out = append(out, content[start:]...)
	if route != 0 {
		// route_only 的替换只发生在 route 内，不影响左花括号的位置。
		rest := bytes.TrimLeft(out[route:], " \r\n\t")
		field := []byte(`"find_process": true`)
		if len(rest) > 0 && rest[0] != '}' {
			indent := out[route : len(out)-len(rest)]
			field = append(append(slices.Clone(indent), field...), ',')
		}
		out = slices.Insert(out, route, field...)
	}
	if !jsontext.Value(out).IsValid() {
		return nil, fmt.Errorf("新旧字段冲突，请检查 %s", old)
	}
	return out, nil
}
