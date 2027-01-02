package config

import (
	"fmt"
	"slices"
	"strings"
)

type ProxyChain struct {
	Tag  string     `json:"tag"`
	Hops []ChainHop `json:"hops"`
}

// Resource is a catalog ID, not the provider's editable display name.
// An empty ID references a native outbound.
type ChainHop struct {
	Resource string `json:"resource,omitempty"`
	Tag      string `json:"tag"`
}

const ChainPrefix = "__netproxy_chain:"

func ValidateChains(chains []ProxyChain) error {
	tags := make(map[string]bool, len(chains))
	for _, chain := range chains {
		tag := chain.Tag
		if tag == "" || strings.TrimSpace(tag) != tag || strings.ContainsAny(tag, "/\r\n\x00") || tag == "Compatible" || strings.HasPrefix(tag, ChainPrefix) || tags[tag] {
			return fmt.Errorf("代理链名称无效或重复: %q", tag)
		}
		tags[tag] = true
		if len(chain.Hops) < 2 {
			return fmt.Errorf("代理链 %q 至少需要两跳", tag)
		}
		seen := make(map[ChainHop]bool)
		for _, hop := range chain.Hops {
			if strings.TrimSpace(hop.Tag) == "" || seen[hop] {
				return fmt.Errorf("代理链 %q 存在空白或重复节点", tag)
			}
			seen[hop] = true
		}
	}
	return nil
}

func (chain ProxyChain) Equal(other ProxyChain) bool {
	return chain.Tag == other.Tag && slices.Equal(chain.Hops, other.Hops)
}

// Both the offline selector and the core see the same additional members.
func AppendChains(members []string, chains []ProxyChain) []string {
	for _, chain := range chains {
		if !slices.Contains(members, chain.Tag) {
			members = append(members, chain.Tag)
		}
	}
	return members
}
