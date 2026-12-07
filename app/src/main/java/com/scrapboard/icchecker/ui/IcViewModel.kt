package com.scrapboard.icchecker.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.scrapboard.icchecker.data.IcChip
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
    val syncProgress: Pair<Int, Int>? = null,
    val message: String? = null,
) {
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
        _state.update { it.copy(onlineSearching = true, message = null) }
        viewModelScope.launch {
            val result = runCatching { repo.lookupOnline(code) }
            result.onSuccess { chip ->
                if (chip == null) {
                    _state.update { it.copy(onlineSearching = false, message = "\"$code\" is not in the database.") }
                } else {
                    val merged = (_state.value.all.filter { it.icCode != chip.icCode } + chip)
                    runCatching { repo.save(merged) }
                    _state.update { it.copy(onlineSearching = false, all = merged, query = chip.icCode) }
                }
            }.onFailure { e ->
                _state.update { it.copy(onlineSearching = false, message = "Online search failed: ${e.message ?: "no connection"}") }
            }
        }
    }

    fun syncAll() {
        if (_state.value.syncProgress != null) return
        _state.update { it.copy(syncProgress = 0 to 0, message = null) }
        viewModelScope.launch {
            val before = _state.value.all
            runCatching {
                repo.syncAll(before) { done, total -> _state.update { it.copy(syncProgress = done to total) } }
            }.onSuccess { list ->
                val added = list.size - before.size
                _state.update {
                    it.copy(
                        all = list, syncProgress = null,
                        message = "Database updated: ${list.size} IC codes" + if (added > 0) " ($added new)." else ".",
                    )
                }
            }.onFailure { e ->
                _state.update { it.copy(syncProgress = null, message = "Update failed: ${e.message ?: "no connection"}") }
            }
        }
    }
}
