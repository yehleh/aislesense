package com.yehleh.aislesense.feature.stores

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.yehleh.aislesense.data.db.entities.Section
import com.yehleh.aislesense.data.db.entities.Store
import com.yehleh.aislesense.data.repo.StoreRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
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
class SectionOrderViewModel @Inject constructor(
    savedState: SavedStateHandle,
    private val repo: StoreRepository,
) : ViewModel() {
    private val storeId: Long = checkNotNull(savedState["storeId"])

    val storeName = MutableStateFlow("")
    val sections: StateFlow<List<Section>> =
        repo.observeSectionOrder(storeId).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    init {
        viewModelScope.launch { storeName.value = repo.getStore(storeId)?.name.orEmpty() }
    }

    fun move(index: Int, delta: Int) {
        val current = sections.value
        val target = index + delta
        if (index !in current.indices || target !in current.indices) return
        val updated = current.moved(index, target)
        viewModelScope.launch { repo.setSectionOrder(storeId, updated.map { it.id }) }
    }

    fun reorder(sectionIds: List<Long>) {
        if (sectionIds.isEmpty()) return
        viewModelScope.launch { repo.setSectionOrder(storeId, sectionIds) }
    }

    fun reset() = viewModelScope.launch { repo.resetSectionOrder(storeId) }
}

internal fun <T> List<T>.moved(fromIndex: Int, toIndex: Int): List<T> {
    if (fromIndex == toIndex || fromIndex !in indices || toIndex !in indices) return this
    return toMutableList().apply { add(toIndex, removeAt(fromIndex)) }
}
