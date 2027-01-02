package activity

import (
	"slices"
	"testing"

	cfg "github.com/NetProxy-Project/NetProxy/src/netproxyd/internal/config"
	"github.com/NetProxy-Project/NetProxy/src/netproxyd/internal/serviceapi"
)

func TestChainAttribution(t *testing.T) {
	m := New("", false, nil)
	m.SetChains([]cfg.ProxyChain{{Tag: "via", Hops: []cfg.ChainHop{{Tag: "entry"}, {Tag: "Auto"}}}})
	tag := cfg.ChainPrefix + "via:1:airport/exit"
	c := &serviceapi.Connection{ID: "1", Outbound: tag, Chain: []string{tag, "via", "Proxy"}}
	m.consume(true, []serviceapi.ConnectionEvent{{Detail: c}})
	m.consume(false, []serviceapi.ConnectionEvent{{ID: "1", Kind: 1, Up: 100, Down: 200}})
	m.SetChains(nil)
	s, _ := m.Snapshot(0)
	if len(s.Items) != 1 || c.Outbound != "via" || !slices.Equal(c.ProxyHops, []string{"entry", "Auto"}) || c.Up != 100 || c.Down != 200 {
		t.Fatalf("connection %+v", c)
	}
}
