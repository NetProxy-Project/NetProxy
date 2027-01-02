package inbound

import (
	"encoding/json/jsontext"
	json "encoding/json/v2"
	"net/netip"
	"net/url"
	"os"
)

const MixedTag = "mixed-in"

// Mixed 只解码宿主所需的字段，组装时保留内核支持的其他原生参数。
type Mixed struct {
	Enabled     bool   `json:"enabled"`
	Listen      string `json:"listen"`
	Port        uint16 `json:"listen_port"`
	SystemProxy bool   `json:"set_system_proxy"`
	Users       []struct {
		Username string `json:"username"`
		Password string `json:"password"`
	} `json:"users"`
	TLS *struct {
		Enabled bool `json:"enabled"`
	} `json:"tls"`
}

func (m Mixed) LocalAddress() string {
	ip, err := netip.ParseAddr(m.Listen)
	if err != nil || m.Port == 0 || (m.TLS != nil && m.TLS.Enabled) {
		return ""
	}
	if ip.IsUnspecified() {
		if ip.Is4() {
			ip = netip.MustParseAddr("127.0.0.1")
		} else {
			ip = netip.IPv6Loopback()
		}
	}
	if !ip.IsLoopback() {
		return ""
	}
	return netip.AddrPortFrom(ip, m.Port).String()
}

func (c Config) MixedOptions() Mixed {
	var m Mixed
	if c.Mixed != nil {
		_ = json.Unmarshal(c.Mixed, &m)
	}
	return m
}

func (c Config) SystemProxyAddress() string {
	m := c.MixedOptions()
	if m.Enabled && m.SystemProxy {
		return m.LocalAddress()
	}
	return ""
}

func (c Config) MixedEnabled() bool { return c.MixedOptions().Enabled }

func (c Config) mixedInbound() (jsontext.Value, error) {
	if c.Mixed == nil {
		return nil, nil
	}
	fields, err := objectFields(c.Mixed, "mixed")
	if err != nil {
		return nil, err
	}
	var m Mixed
	if json.Unmarshal(c.Mixed, &m) != nil || fields["enabled"] == nil || fields["type"] != nil || fields["tag"] != nil {
		return nil, validationError("mixed.invalid", "mixed", "请检查混合代理配置")
	}
	if !m.Enabled {
		return nil, nil
	}
	if _, err := netip.ParseAddr(m.Listen); err != nil || m.Port == 0 {
		return nil, validationError("mixed.address", "mixed.listen", "请填写有效的监听地址和端口")
	}
	for _, user := range m.Users {
		if user.Username == "" || user.Password == "" {
			return nil, validationError("mixed.auth", "mixed.users", "请填写用户名和密码")
		}
	}
	if m.SystemProxy && (m.LocalAddress() == "" || len(m.Users) != 0) {
		return nil, validationError("mixed.system_proxy", "mixed.set_system_proxy", "系统代理需要无认证的本机代理端口")
	}
	delete(fields, "enabled")
	delete(fields, "set_system_proxy")
	fields["type"] = jsontext.Value(`"mixed"`)
	fields["tag"] = jsontext.Value(`"` + MixedTag + `"`)
	return json.Marshal(fields, json.Deterministic(true))
}

// 只使用当前运行实例的本机监听，不将订阅或凭据发到外部地址。
func RuntimeProxyURL(path string) string {
	content, err := os.ReadFile(path)
	var runtime struct {
		Inbounds []jsontext.Value `json:"inbounds"`
	}
	if err != nil || json.Unmarshal(content, &runtime) != nil {
		return ""
	}
	for _, raw := range runtime.Inbounds {
		var entry struct {
			Type string `json:"type"`
			Tag  string `json:"tag"`
			Mixed
		}
		if json.Unmarshal(raw, &entry) != nil || entry.Type != "mixed" || entry.Tag != MixedTag {
			continue
		}
		address := entry.LocalAddress()
		if address == "" {
			return ""
		}
		proxy := url.URL{Scheme: "http", Host: address}
		if len(entry.Users) != 0 {
			u := entry.Users[0]
			proxy.User = url.UserPassword(u.Username, u.Password)
		}
		return proxy.String()
	}
	return ""
}
