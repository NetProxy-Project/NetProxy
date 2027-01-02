package com.fanjv.netproxy.feature.proxy.data

import com.fanjv.netproxy.core.config.text
import com.fanjv.netproxy.core.config.policyGroupTypes
import com.fanjv.netproxy.feature.catalog.model.CatalogNodeGroup
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerialName

internal const val CHAINS = "netproxy/proxy_chains"

@Serializable
internal data class ChainHop(val tag: String, val resource: String = "")

@Serializable
internal data class ProxyChain(val tag: String, val hops: List<ChainHop>) {
    val path get() = hops.joinToString(" → ") { it.tag }
}

@Serializable
internal data class ChainSection(@SerialName("proxy_chains") val entries: List<ProxyChain> = emptyList())

internal data class HopChoice(val hop: ChainHop, val source: String, val type: String) {
    val runtimeTag get() = if (hop.resource.isEmpty()) hop.tag else "$source/${hop.tag}"
}

internal data class ChainDocument(
    val revision: String,
    val entries: List<ProxyChain>,
    val choices: List<HopChoice>,
    val reserved: Set<String>,
) {
    val byHop = choices.associateBy { it.hop }
    fun name(draft: ProxyChain) = draft.tag.trim().ifBlank {
        draft.path.replace("/", "／").trim()
    }

    fun valid(draft: ProxyChain, original: ProxyChain?): Boolean {
        val tag = name(draft)
        return draft != original && tag.isNotBlank() && '/' !in tag &&
            (tag == original?.tag || tag !in reserved) && draft.hops.size >= 2 &&
            draft.hops.distinct().size == draft.hops.size &&
            draft.hops.withIndex().all { (index, hop) ->
                val option = byHop[hop]
                option != null && (index == 0 || option.type != "selector")
            }
    }
}

internal val chainProtocols = setOf("socks", "http", "shadowsocks", "vmess", "trojan", "vless",
    "anytls", "hysteria", "hysteria2", "tuic", "shadowtls", "ssh", "naive")

internal fun hopChoices(policy: PolicyGroupDocument, groups: List<CatalogNodeGroup>) = buildList {
    for (entry in policy.outbounds) {
        val tag = entry.text("tag")
        val type = entry.text("type")
        if (tag.isBlank() || "detour" in entry || tag == "Proxy" && type == "selector") continue
        if (type in chainProtocols || type in policyGroupTypes) {
            add(HopChoice(ChainHop(tag), "", type))
        }
    }
    for ((group, nodes) in groups) {
        for (node in nodes) if (node.protocol.lowercase() in chainProtocols) {
            add(HopChoice(ChainHop(node.tag, group.id), group.runtimeTag, node.protocol))
        }
    }
}
