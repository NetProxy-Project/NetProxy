package host

import (
	"context"
	"encoding/json/jsontext"
	json "encoding/json/v2"
	"fmt"
	"maps"
	"os"
	"path/filepath"
	"regexp"
	"slices"
	"strings"

	cfg "github.com/NetProxy-Project/NetProxy/src/netproxyd/internal/config"
	"github.com/NetProxy-Project/NetProxy/src/netproxyd/internal/paths"
	"github.com/NetProxy-Project/NetProxy/src/netproxyd/internal/service"
)

// A provider's own file watcher cannot refresh the isolated copies used by detours.
func usesChainResource(options Options, id string) bool {
	module, err := cfg.LoadModule(options.HostConfig)
	if err != nil {
		return !os.IsNotExist(err)
	}
	for _, c := range module.ProxyChains {
		for _, hop := range c.Hops {
			if hop.Resource == id || hop.Resource == "" {
				return true
			}
		}
	}
	return false
}

func validateChainCandidate(ctx context.Context, options Options, path string, before, after []cfg.ProxyChain) error {
	if err := validateChainChanges(options, before, after); err != nil {
		return err
	}
	options.HostConfig = path
	options.strictChains = make(map[string]bool, len(after))
	for _, next := range after {
		options.strictChains[next.Tag] = !slices.ContainsFunc(before, next.Equal)
	}
	return validateSingBoxTree(ctx, options, paths.SingBoxConfig(options.SingBoxDir))
}

func validateChainChanges(options Options, before, after []cfg.ProxyChain) error {
	removed := map[string]bool{}
	for _, old := range before {
		removed[old.Tag] = true
	}
	for _, next := range after {
		delete(removed, next.Tag)
	}
	if len(removed) == 0 {
		return nil
	}
	doc, err := readCatalogConfig(options)
	if err != nil {
		return err
	}
	groups, err := readPolicyReferences(doc)
	if err != nil {
		return err
	}
	missing := func(tag string) bool { return removed[tag] }
	for _, group := range groups {
		if missing(group.Default) || slices.ContainsFunc(group.Outbounds, missing) {
			return fmt.Errorf("策略组 %q 仍引用代理链，请先修改引用", group.Tag)
		}
	}
	return validateOutboundReferences(doc, missing, fmt.Errorf("配置仍引用代理链，请先修改引用"))
}

func validateChainGroups(content []byte, chains []cfg.ProxyChain) error {
	var doc struct {
		Outbounds []policyReferences `json:"outbounds"`
	}
	if err := json.Unmarshal(content, &doc); err != nil {
		return err
	}
	native := map[string]policyReferences{}
	for _, out := range doc.Outbounds {
		native[out.Tag] = out
	}
	for _, chain := range chains {
		for _, hop := range chain.Hops {
			if hop.Resource != "" {
				continue
			}
			out, ok := native[hop.Tag]
			if !ok {
				return fmt.Errorf("代理链 %q 仍引用 %q，请先修改代理链", chain.Tag, hop.Tag)
			}
			if out.isGroup() {
				for _, member := range out.Outbounds {
					if member == chain.Tag || native[member].isGroup() {
						return fmt.Errorf("代理链 %q 不允许循环或嵌套策略组", chain.Tag)
					}
				}
			}
		}
	}
	return nil
}

type chainNode map[string]jsontext.Value

func (node chainNode) field(key string) string {
	var value string
	_ = json.Unmarshal(node[key], &value)
	return value
}

func (node chainNode) withTag(tag, via string) chainNode {
	copy := maps.Clone(node)
	copy["tag"], _ = json.Marshal(tag)
	if via != "" {
		copy["detour"], _ = json.Marshal(via)
	}
	return copy
}

type chainCatalog struct {
	nodes     map[string]chainNode
	providers map[string][]string
	names     map[string]string
	order     []string
}

func buildChains(doc map[string]jsontext.Value, providers []jsontext.Value, chains []cfg.ProxyChain, strict map[string]bool) error {
	catalog := chainCatalog{nodes: map[string]chainNode{}, providers: map[string][]string{}, names: map[string]string{}}
	var original []chainNode
	if err := json.Unmarshal(doc["outbounds"], &original); err != nil {
		return err
	}
	for _, node := range original {
		tag := node.field("tag")
		if strings.HasPrefix(tag, cfg.ChainPrefix) {
			return fmt.Errorf("出站 %q 使用了代理链保留前缀", tag)
		}
		catalog.nodes[tag] = node
		if tag == "Proxy" && node.field("type") == "selector" {
			var members []string
			if node["outbounds"] != nil {
				if err := json.Unmarshal(node["outbounds"], &members); err != nil {
					return err
				}
			}
			node["outbounds"], _ = json.Marshal(cfg.AppendChains(members, chains))
		}
	}
	tags, err := nativeResourceTags(doc)
	if err != nil {
		return err
	}
	needed := map[string]bool{}
	all := false
	for _, chain := range chains {
		for _, hop := range chain.Hops {
			if hop.Resource != "" {
				needed[hop.Resource] = true
			} else if service.IsPolicyGroupType(catalog.nodes[hop.Tag].field("type")) {
				all = true
			}
		}
	}
	// Only open files projected by Catalog. Fixed chains never scan unrelated resources.
	for _, raw := range providers {
		var p struct {
			Tag  string `json:"tag"`
			Path string `json:"path"`
		}
		if err := json.Unmarshal(raw, &p); err != nil {
			return err
		}
		id := filepath.Base(filepath.Dir(p.Path))
		catalog.names[id] = p.Tag
		catalog.order = append(catalog.order, p.Tag)
		if !all && !needed[id] {
			continue
		}
		data, err := os.ReadFile(p.Path)
		if err != nil {
			return err
		}
		var provider struct {
			Outbounds []chainNode `json:"outbounds"`
		}
		if err := json.Unmarshal(data, &provider); err != nil {
			return err
		}
		for _, node := range provider.Outbounds {
			key := p.Tag + "/" + node.field("tag")
			catalog.nodes[key] = node
			catalog.providers[p.Tag] = append(catalog.providers[p.Tag], key)
		}
	}
	for _, chain := range chains {
		if slices.Contains(tags, chain.Tag) || slices.Contains(catalog.order, chain.Tag) {
			return fmt.Errorf("代理链 %q 与已有标签冲突", chain.Tag)
		}
		generated, err := catalog.compile(chain)
		if err != nil {
			if strict[chain.Tag] {
				return fmt.Errorf("代理链 %q: %w", chain.Tag, err)
			}
			// Subscription contents can change after saving. Never shorten a broken chain.
			generated = []chainNode{chainNode{"type": jsontext.Value(`"block"`)}.withTag(chain.Tag, "")}
		}
		original = append(original, generated...)
	}
	doc["outbounds"], err = json.Marshal(original, json.Deterministic(true))
	return err
}

func (catalog chainCatalog) groupMembers(group chainNode) ([]string, error) {
	var g struct {
		policyReferences
		Include string `json:"include"`
		Exclude string `json:"exclude"`
	}
	raw, err := json.Marshal(group)
	if err != nil {
		return nil, err
	}
	if err := json.Unmarshal(raw, &g); err != nil {
		return nil, err
	}
	include, err := regexp.Compile(g.Include)
	if err != nil {
		return nil, err
	}
	exclude, err := regexp.Compile(g.Exclude)
	if err != nil {
		return nil, err
	}
	if g.UseAll {
		g.Providers = catalog.order
	}
	for _, name := range g.Providers {
		for _, tag := range catalog.providers[name] {
			if include.MatchString(tag) && (g.Exclude == "" || !exclude.MatchString(tag)) {
				g.Outbounds = append(g.Outbounds, tag)
			}
		}
	}
	return g.Outbounds, nil
}

func (node chainNode) usable() bool {
	if node["detour"] != nil || node["server"] == nil {
		return false
	}
	switch node.field("type") {
	case "socks", "http", "shadowsocks", "vmess", "trojan", "vless", "anytls", "hysteria", "hysteria2", "tuic", "shadowtls", "ssh", "naive":
		return true
	}
	return false
}

func (node chainNode) requiresUDP() bool {
	switch node.field("type") {
	case "hysteria", "hysteria2", "tuic":
		return true
	}
	var transport struct {
		Type string `json:"type"`
	}
	return json.Unmarshal(node["transport"], &transport) == nil && transport.Type == "quic"
}

func (node chainNode) carriesUDP() bool {
	switch node.field("type") {
	case "http", "ssh", "shadowtls":
		return false
	}
	return node.field("network") != "tcp" && !strings.HasPrefix(node.field("version"), "4")
}

// Walk in network order. Each new dialer reaches its server through the previous hop.
// Group candidates share a predecessor, so expansion is linear, not a cross product.
func (catalog chainCatalog) compile(chain cfg.ProxyChain) ([]chainNode, error) {
	used := map[string]bool{}
	hops := make([]string, len(chain.Hops))
	for i, hop := range chain.Hops {
		tag := hop.Tag
		if hop.Resource != "" {
			name, ok := catalog.names[hop.Resource]
			if !ok {
				return nil, fmt.Errorf("第 %d 跳资源不可用", i+1)
			}
			tag = name + "/" + tag
		} else if strings.Contains(tag, "/") && catalog.nodes[tag] != nil && catalog.nodes[tag].field("tag") != tag {
			return nil, fmt.Errorf("第 %d 跳缺少资源 ID", i+1)
		}
		if used[tag] || catalog.nodes[tag] == nil {
			return nil, fmt.Errorf("第 %d 跳节点缺失或重复", i+1)
		}
		used[tag] = true
		hops[i] = tag
	}
	var generated []chainNode
	via := ""
	udp := true
	for i, key := range hops {
		node := catalog.nodes[key]
		kind := node.field("type")
		prefix := fmt.Sprintf("%s%d:%s:%d", cfg.ChainPrefix, len(chain.Tag), chain.Tag, i)
		tag := prefix
		if i == len(hops)-1 {
			tag = chain.Tag
		}
		if !service.IsPolicyGroupType(kind) {
			if !node.usable() {
				return nil, fmt.Errorf("第 %d 跳不支持串联或已设置 detour", i+1)
			}
			if !udp && node.requiresUDP() {
				return nil, fmt.Errorf("第 %d 跳需要上一跳支持 UDP", i+1)
			}
			generated = append(generated, node.withTag(tag, via))
			via = tag
			udp = node.carriesUDP()
			continue
		}
		members, err := catalog.groupMembers(node)
		if err != nil {
			return nil, err
		}
		var targets []string
		allUDP := true
		for _, member := range members {
			candidate := catalog.nodes[member]
			if used[member] || !candidate.usable() || (!udp && candidate.requiresUDP()) ||
				(i+1 < len(hops) && catalog.nodes[hops[i+1]].requiresUDP() && !candidate.carriesUDP()) {
				if kind == "selector" || candidate == nil || service.IsPolicyGroupType(candidate.field("type")) {
					return nil, fmt.Errorf("第 %d 跳策略组包含重复、嵌套或不可用成员", i+1)
				}
				continue
			}
			used[member] = true
			allUDP = allUDP && candidate.carriesUDP()
			if kind == "selector" {
				continue
			}
			private := prefix + ":" + member
			generated = append(generated, candidate.withTag(private, via))
			targets = append(targets, private)
		}
		udp = allUDP
		if kind == "selector" {
			if i != 0 || len(members) == 0 {
				return nil, fmt.Errorf("手动选择组只能作为非空入口")
			}
			via = key
			continue
		}
		if len(targets) == 0 {
			return nil, fmt.Errorf("第 %d 跳策略组没有可用节点", i+1)
		}
		group := node.withTag(tag, "")
		for _, field := range []string{"providers", "use_all_providers", "include", "exclude"} {
			delete(group, field)
		}
		group["outbounds"], _ = json.Marshal(targets)
		generated = append(generated, group)
		via = tag
	}
	return generated, nil
}
