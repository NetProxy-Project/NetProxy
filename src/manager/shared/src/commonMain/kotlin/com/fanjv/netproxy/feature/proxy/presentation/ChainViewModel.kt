package com.fanjv.netproxy.feature.proxy.presentation

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.fanjv.netproxy.core.api.ModuleApiException
import com.fanjv.netproxy.core.ui.UiText
import com.fanjv.netproxy.core.ui.toUiText
import com.fanjv.netproxy.feature.proxy.data.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

internal data class ChainState(
    val document: ChainDocument? = null,
    val draft: ProxyChain? = null,
    val original: ProxyChain? = null,
    val saving: Boolean = false,
    val conflict: Boolean = false,
    val error: UiText = UiText.Empty,
    val saved: Boolean = false,
) {
    val canSave get() = !saving && !conflict && draft != null && document?.valid(draft, original) == true
}

internal class ChainViewModel(
    private val repository: PolicyRepository,
    val seed: String?,
) : ViewModel() {
    private val mutable = MutableStateFlow(ChainState())
    val state = mutable.asStateFlow()

    init { load() }

    fun load() {
        if (state.value.saving) return
        mutable.value = ChainState()
        viewModelScope.launch {
            try {
                val doc = repository.chainDocument()
                mutable.value = ChainState(document = doc)
                if (seed != null) edit(doc.entries.find { it.tag == seed },
                    first = doc.choices.find { it.runtimeTag == seed }?.hop)
            } catch (error: Exception) {
                mutable.value = ChainState(error = error.toUiText())
            }
        }
    }

    fun edit(item: ProxyChain? = null, duplicate: Boolean = false, first: ChainHop? = null) {
        val current = state.value
        if (current.saving || current.conflict || current.draft != null) return
        val draft = item ?: ProxyChain("", listOf(first ?: ChainHop(""), ChainHop("")))
        mutable.value = ChainState(current.document,
            if (duplicate) draft.copy(tag = "") else draft, item.takeUnless { duplicate })
    }

    fun cancel() { if (!state.value.saving) mutable.value = ChainState(state.value.document) }

    fun change(draft: ProxyChain) {
        val current = state.value
        if (current.draft != null && !current.saving && !current.conflict) {
            mutable.value = current.copy(draft = draft, error = UiText.Empty)
        }
    }

    fun save(delete: ProxyChain? = null) {
        val current = state.value
        val doc = current.document ?: return
        if (current.saving || current.conflict || (delete == null && !current.canSave)) return
        val next = if (delete != null) doc.entries - delete else {
            val draft = requireNotNull(current.draft)
            val chain = draft.copy(tag = doc.name(draft))
            if (current.original == null) doc.entries + chain
            else doc.entries.map { if (it == current.original) chain else it }
        }
        mutable.value = current.copy(saving = true)
        viewModelScope.launch {
            try {
                val revision = repository.saveChains(doc, next)
                val reserved = doc.reserved - doc.entries.map { it.tag }.toSet() + next.map { it.tag }
                mutable.value = ChainState(doc.copy(revision = revision, entries = next, reserved = reserved), saved = true)
            } catch (error: Exception) {
                mutable.value = current.copy(error = error.toUiText(),
                    conflict = (error as? ModuleApiException)?.resultCode == "config.conflict")
            }
        }
    }
}
