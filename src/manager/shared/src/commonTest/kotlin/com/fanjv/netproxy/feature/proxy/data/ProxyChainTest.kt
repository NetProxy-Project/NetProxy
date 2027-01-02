package com.fanjv.netproxy.feature.proxy.data

import kotlinx.serialization.json.Json
import kotlin.test.*

class ProxyChainTest {
    private val a = ChainHop("node/1", "a")
    private val b = ChainHop("node/1", "b")
    private val entry = ChainHop("Office")
    private val chain = ProxyChain("", listOf(a, b))
    private val doc = ChainDocument("r", emptyList(), listOf(
        HopChoice(a, "One", "socks"), HopChoice(b, "Two", "vless"), HopChoice(entry, "", "selector")
    ), setOf("Proxy"))

    @Test fun resourceIdentityAndSerialization() {
        assertTrue(doc.valid(chain, null))
        assertEquals("node／1 → node／1", doc.name(chain))
        assertFalse(doc.valid(chain.copy(tag = "Proxy"), null))
        assertFalse(doc.valid(chain.copy(hops = listOf(a, a)), null))
        assertFalse(doc.valid(chain.copy(hops = listOf(a, ChainHop("missing"))), null))
        assertFalse(doc.valid(chain.copy(hops = listOf(a, entry)), null))
        assertTrue(doc.valid(chain.copy(hops = listOf(entry, a)), null))
        val section = ChainSection(listOf(chain))
        assertEquals(section, Json.decodeFromString<ChainSection>(Json.encodeToString(section)))
        assertTrue(Json.decodeFromString<ChainSection>("{}").entries.isEmpty())
    }

    @Test fun chainDelayComesFromTheCoreAndBrokenChainsStayEditable() {
        fun snapshot(live: Boolean, type: String) = PolicySnapshot(listOf(
            PolicyGroup("Proxy", "selector", true, listOf(PolicyMember("chain1", type, delay = if (live) 42 else 0)))
        ), live, if (live) 1L else 0L)
        val config = snapshot(false, "chain")
        val active = config.withRuntime(snapshot(true, "socks")).groups.single().items.single()
        assertTrue(active.runtimeAvailable)
        assertEquals(42, active.delay)
        val broken = config.withRuntime(snapshot(true, "block")).groups.single().items.single()
        assertFalse(broken.runtimeAvailable)
        assertEquals("chain", broken.type)
        assertEquals(0, broken.delay)
    }

    @Test fun groupCannotSelectAChainThatUsesIt() {
        val policy = PolicyGroupDocument(emptyList(), "rev", null, emptyList(), emptyList(),
            chainDependencies = mapOf("Transit" to listOf("Office")))
        assertTrue("Transit" in policy.blockedMembers("Office"))
    }
}
