package httpapi

import (
	"context"
	"net/http"
	"os"
	"strings"

	moduleconfig "github.com/NetProxy-Project/NetProxy/src/netproxyd/internal/config"
	"github.com/NetProxy-Project/NetProxy/src/netproxyd/internal/contract"
	"github.com/NetProxy-Project/NetProxy/src/netproxyd/internal/host"
	"github.com/NetProxy-Project/NetProxy/src/netproxyd/internal/paths"
)

func (s *Server) listConfigs(_ context.Context, r *http.Request) (contract.Result, error) {
	if _, err := resourceQuery(r); err != nil {
		return contract.Result{}, err
	}
	data, err := host.ListConfigs(s.options)
	return contract.Success("config.list", "sing-box 配置列表", data), err
}

func (s *Server) readSections(_ context.Context, r *http.Request) (contract.Result, error) {
	q, err := resourceQuery(r, "names")
	if err != nil {
		return contract.Result{}, err
	}
	names := strings.Split(q.Get("names"), ",")
	if !host.ValidConfigSections(names) {
		return contract.Result{}, invalid("主配置分区无效或重复")
	}
	data, err := host.ReadSections(s.options, names)
	if err != nil {
		return contract.Result{}, err
	}
	result := make(map[string]configView, len(data))
	for name, snapshot := range data {
		result[name], err = s.configView(snapshot)
		if err != nil {
			return contract.Result{}, err
		}
	}
	return contract.Success("config.sections", "主配置分区", result), nil
}

func (s *Server) configTarget(r *http.Request) (string, error) {
	_, err := resourceQuery(r)
	if err != nil {
		return "", err
	}
	target := r.PathValue("target")
	if target == "" {
		return "", invalid("配置目标不能为空")
	}
	if _, err := host.ResolveConfig(s.options, target); err != nil {
		return "", invalid("配置目标无效")
	}
	return target, nil
}

func (s *Server) readConfig(_ context.Context, r *http.Request) (contract.Result, error) {
	target, err := s.configTarget(r)
	if err != nil {
		return contract.Result{}, err
	}
	data, err := host.ReadConfig(s.options, target)
	if err != nil {
		return contract.Result{}, err
	}
	view, err := s.configView(data)
	return contract.Success("config.read", "配置内容", view), err
}

// Keep the native content and revision intact; editors need only the dependency
// edges to offer chain targets without a second read of the module configuration.
type configView struct {
	Target   string              `json:"target"`
	Content  string              `json:"content"`
	Revision string              `json:"revision"`
	Chains   map[string][]string `json:"chain_dependencies,omitempty"`
}

func (s *Server) configView(data map[string]string) (configView, error) {
	v := configView{Target: data["target"], Content: data["content"], Revision: data["revision"]}
	if v.Target != "singbox/outbounds" && v.Target != "singbox/config.json" {
		return v, nil
	}
	module, err := moduleconfig.LoadModule(s.options.HostConfig)
	if err != nil && !os.IsNotExist(err) {
		return v, err
	}
	if len(module.ProxyChains) > 0 {
		v.Chains = make(map[string][]string, len(module.ProxyChains))
		for _, chain := range module.ProxyChains {
			deps := []string{}
			for _, hop := range chain.Hops {
				if hop.Resource == "" {
					deps = append(deps, hop.Tag)
				}
			}
			v.Chains[chain.Tag] = deps
		}
	}
	return v, nil
}

func (s *Server) saveConfig(ctx context.Context, r *http.Request) (contract.Result, error) {
	return s.applyConfigContent(ctx, r, false)
}

func (s *Server) validateConfig(ctx context.Context, r *http.Request) (contract.Result, error) {
	return s.applyConfigContent(ctx, r, true)
}

func (s *Server) applyConfigContent(ctx context.Context, r *http.Request, validateOnly bool) (contract.Result, error) {
	target, err := s.configTarget(r)
	if err != nil {
		return contract.Result{}, err
	}
	var input struct {
		Revision string  `json:"revision"`
		Content  *string `json:"content"`
		Reset    *bool   `json:"reset"`
	}
	if err := decodeRequest(r, &input); err != nil {
		return contract.Result{}, err
	}
	if strings.TrimSpace(input.Revision) == "" || (input.Content == nil) == (input.Reset == nil) {
		return contract.Result{}, invalid("必须提供 revision 并且只指定 content 或 reset")
	}
	var content []byte
	if input.Reset != nil {
		if !*input.Reset || (target != "inbound" && target != "singbox/config.json" && target != "netproxy/wifi") {
			return contract.Result{}, invalid("该操作只支持重置主配置、入站或 Wi-Fi")
		}
		content, err = host.DefaultConfig(paths.New(s.options.InstallRoot).Defaults(), s.options.Platform, target)
		if err != nil {
			return contract.Result{}, err
		}
	} else {
		content = []byte(*input.Content)
	}
	revision, err := host.ApplyConfigContent(ctx, s.options, target, content, validateOnly, input.Revision)
	action := "apply"
	if validateOnly {
		action = "validate"
	}
	return contract.Success("config."+action, "配置检查通过", map[string]string{"target": target, "revision": revision}), err
}
