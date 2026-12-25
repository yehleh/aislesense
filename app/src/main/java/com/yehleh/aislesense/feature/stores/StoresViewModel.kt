package com.yehleh.aislesense.feature.stores

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.yehleh.aislesense.data.db.Seed
import com.yehleh.aislesense.data.db.entities.Store
import com.yehleh.aislesense.data.repo.DuplicateSectionNameException
import com.yehleh.aislesense.data.repo.SectionWithCount
import com.yehleh.aislesense.data.repo.StoreRepository
import com.yehleh.aislesense.data.repo.StoreSections
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class StoresViewModel @Inject constructor(private val repo: StoreRepository) : ViewModel() {
    val stores: StateFlow<List<Store>?> = repo.observeStores().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    fun save(existing: Store?, name: String, type: String, color: Int?) = viewModelScope.launch {
        if (name.isBlank()) return@launch
        if (existing == null) repo.addStore(name, type, color)
        else repo.updateStore(existing.copy(name = name, type = type, color = color ?: existing.color))
    }

    fun delete(store: Store) = viewModelScope.launch { repo.deleteStore(store.id) }
}

@HiltViewModel
class SectionsViewModel @Inject constructor(private val repo: StoreRepository) : ViewModel() {
    val sections: StateFlow<List<SectionWithCount>> =
        repo.observeSectionsWithCounts().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val hasMissingDefaults: StateFlow<Boolean> =
        sections.map { list ->
            if (list.isEmpty()) false
            else {
                val names = list.map { it.section.name.lowercase() }.toSet()
                Seed.DEFAULT_SECTIONS.any { it.lowercase() !in names }
            }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), false)

    fun add(name: String, onSuccess: () -> Unit, onError: (String) -> Unit) {
        if (name.isBlank()) {
            onError("Name can't be empty")
            return
        }
        viewModelScope.launch {
            try {
                repo.addSection(name)
                onSuccess()
            } catch (e: DuplicateSectionNameException) {
                onError("\"${e.existingName}\" already exists")
            }
        }
    }

    fun rename(id: Long, name: String, onSuccess: () -> Unit, onError: (String) -> Unit) {
        if (name.isBlank()) {
            onError("Name can't be empty")
            return
        }
        viewModelScope.launch {
            try {
                repo.renameSection(id, name)
                onSuccess()
            } catch (e: DuplicateSectionNameException) {
                onError("\"${e.existingName}\" already exists")
            }
        }
    }

    fun delete(id: Long) = viewModelScope.launch { repo.deleteSection(id) }

    fun restoreDefaults(onRestored: (Int) -> Unit) = viewModelScope.launch {
        val count = repo.restoreDefaultSections()
        if (count > 0) onRestored(count)
    }
}

@HiltViewModel
class SectionOrderViewModel @Inject constructor(
    savedState: SavedStateHandle,
    private val repo: StoreRepository,
) : ViewModel() {
    private val storeId: Long = checkNotNull(savedState["storeId"])

    val storeName = MutableStateFlow("")
    val storeSections: StateFlow<StoreSections> =
        repo.observeStoreSections(storeId)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), StoreSections(emptyList(), emptyList()))

    init {
        viewModelScope.launch { storeName.value = repo.getStore(storeId)?.name.orEmpty() }
    }

    fun move(index: Int, delta: Int) {
        val current = storeSections.value.visible
        val target = index + delta
        if (index !in current.indices || target !in current.indices) return
        val updated = current.moved(index, target)
        viewModelScope.launch { repo.setSectionOrder(storeId, updated.map { it.id }) }
    }

    fun reorder(sectionIds: List<Long>) {
        if (sectionIds.isEmpty()) return
        viewModelScope.launch { repo.setSectionOrder(storeId, sectionIds) }
    }

    fun hide(sectionId: Long) = viewModelScope.launch { repo.setSectionHidden(storeId, sectionId, hidden = true) }

    fun show(sectionId: Long) = viewModelScope.launch { repo.setSectionHidden(storeId, sectionId, hidden = false) }

    fun addSection(name: String, onSuccess: () -> Unit, onError: (String) -> Unit) {
        if (name.isBlank()) {
            onError("Name can't be empty")
            return
        }
        viewModelScope.launch {
            try {
                repo.addSection(name)
                onSuccess()
            } catch (e: DuplicateSectionNameException) {
                onError("\"${e.existingName}\" already exists")
            }
        }
    }

    fun reset() = viewModelScope.launch { repo.resetSectionOrder(storeId) }
}

internal fun <T> List<T>.moved(fromIndex: Int, toIndex: Int): List<T> {
    if (fromIndex == toIndex || fromIndex !in indices || toIndex !in indices) return this
    return toMutableList().apply { add(toIndex, removeAt(fromIndex)) }
}
