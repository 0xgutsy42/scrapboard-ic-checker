package com.scrapboard.icchecker.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.scrapboard.icchecker.data.Decoded
import com.scrapboard.icchecker.data.IcChip
import com.scrapboard.icchecker.data.PartDecoder
import com.scrapboard.icchecker.data.IcRepository
import com.scrapboard.icchecker.data.RomGroup
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class GroupFilter { ALL, CODED, NC }

data class UiState(
    val loading: Boolean = true,
    val all: List<IcChip> = emptyList(),
    val query: String = "",
    val filter: GroupFilter = GroupFilter.ALL,
    val onlineSearching: Boolean = false,
    val message: String? = null,
) {
    /** What the maker's numbering rules say about the typed code, if they recognise it. */
    val decoded: Decoded? get() = query.trim().takeIf { it.length >= 5 }?.let { PartDecoder.decode(it) }

    /** Results for the current query and filter, before the CODED / NC filter is applied. */
    val matches: List<IcChip> get() = search(all, query)

    val results: List<IcChip>
        get() = matches.filter {
            when (filter) {
                GroupFilter.ALL -> true
                GroupFilter.CODED -> it.rom.group == RomGroup.CODED
                GroupFilter.NC -> it.rom.group == RomGroup.NC
            }
        }

    companion object {
        private fun norm(s: String) = s.uppercase().filter { it.isLetterOrDigit() }

        /**
         * Matches the IC code anywhere ("KLM", "8GTF"), ignoring spaces and dashes.
         * A grade also works as a query: "A3" lists every CODED 64GB chip, "NC128" every NC 128GB chip.
         */
        fun search(all: List<IcChip>, query: String): List<IcChip> {
            val q = norm(query)
            val sorted = all.sortedWith(compareBy<IcChip>({ it.rom.group?.ordinal ?: 9 }, { it.storageGb }, { it.icCode }))
            if (q.isEmpty()) return sorted
            return sorted.filter { chip ->
                norm(chip.icCode).contains(q) ||
                    chip.rom.grade?.let { norm(it) == q } == true ||
                    norm(chip.rom.badge) == q
            }
        }
    }
}

class IcViewModel(app: Application) : AndroidViewModel(app) {

    private val repo = IcRepository(app)
    private val _state = MutableStateFlow(UiState())
    val state: StateFlow<UiState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            val list = runCatching { repo.loadLocal() }.getOrDefault(emptyList())
            _state.update { it.copy(loading = false, all = list) }
        }
    }

    fun onQueryChange(q: String) = _state.update { it.copy(query = q, message = null) }

    fun onFilterChange(f: GroupFilter) = _state.update { it.copy(filter = f) }

    fun dismissMessage() = _state.update { it.copy(message = null) }

    /** Keyboard search: if nothing matches locally, ask the website for this exact code. */
    fun onSubmit() {
        val s = _state.value
        val q = s.query.trim()
        if (q.length < 4 || s.matches.isNotEmpty() || s.onlineSearching) return
        searchOnline(q)
    }

    fun searchOnline(code: String) {
        if (code.isBlank()) return
        _state.update { it.copy(onlineSearching = true, message = null) }
        viewModelScope.launch {
            runCatching { repo.lookupOnline(code) }
                .onSuccess { found ->
                    if (found.isEmpty()) {
                        _state.update {
                            it.copy(onlineSearching = false, message = "\"$code\" was not found in the database or online.")
                        }
                    } else {
                        // Keep what was found, so the next search for it works offline.
                        val codes = found.map { it.icCode }.toSet()
                        val merged = _state.value.all.filter { it.icCode !in codes } + found
                        runCatching { repo.save(merged) }
                        _state.update {
                            it.copy(
                                onlineSearching = false, all = merged,
                                message = "Found ${found.size} online (Fusion Worldwide) and saved to your list.",
                            )
                        }
                    }
                }
                .onFailure { e ->
                    _state.update { it.copy(onlineSearching = false, message = "Online search failed: ${e.message ?: "no connection"}") }
                }
        }
    }
}
