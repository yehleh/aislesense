package com.yehleh.aislesense.feature.catalog

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.yehleh.aislesense.data.normalize.ItemNameNormalizer
import com.yehleh.aislesense.data.price.PriceParser
import com.yehleh.aislesense.data.repo.CatalogEntry
import com.yehleh.aislesense.data.repo.CatalogRepository
import com.yehleh.aislesense.data.repo.DuplicateItemNameException
import com.yehleh.aislesense.data.repo.ShoppingRepository
import com.yehleh.aislesense.data.repo.StoreRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class CatalogViewModel @Inject constructor(
    catalog: CatalogRepository,
    private val shopping: ShoppingRepository,
) : ViewModel() {
    val query = MutableStateFlow("")

    val items: StateFlow<List<CatalogEntry>?> = combine(catalog.observeCatalog(), query) { all, q ->
        val needle = q.trim().lowercase()
        if (needle.isEmpty()) all
        else all.filter { it.name.lowercase().contains(needle) || ItemNameNormalizer.normalize(it.name).contains(needle) }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 1)
    val messages: SharedFlow<String> = _messages

    fun addToList(item: CatalogEntry) = viewModelScope.launch {
        shopping.addExisting(item.id)
        _messages.emit("Added ${item.name} to the list")
    }
}

data class ItemEditorState(
    val loaded: Boolean = false,
    val isNew: Boolean = false,
    val name: String = "",
    val sectionId: Long? = null,
    val storeIds: Set<Long> = emptySet(),
    /** Typed prices by store id; blank means "no price". */
    val prices: Map<Long, String> = emptyMap(),
    /** Typed sizes ("12 oz") by store id; blank means unknown. */
    val sizes: Map<Long, String> = emptyMap(),
    val note: String = "",
    val addToList: Boolean = false,
    val error: String? = null,
    val priceError: String? = null,
    val done: Boolean = false,
    val doneMessage: String? = null,
)

@HiltViewModel
class ItemEditorViewModel @Inject constructor(
    savedState: SavedStateHandle,
    private val catalog: CatalogRepository,
    private val shopping: ShoppingRepository,
    storeRepo: StoreRepository,
) : ViewModel() {
    private val itemId: Long? = savedState["itemId"]
    private val initialName: String = savedState.get<String>("name").orEmpty()

    val stores = storeRepo.observeStores().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val sections = storeRepo.observeSections().stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    private val _state = MutableStateFlow(ItemEditorState())
    val state: StateFlow<ItemEditorState> = _state.asStateFlow()

    init {
        val id = itemId
        if (id == null) {
            _state.value = ItemEditorState(loaded = true, isNew = true, name = initialName)
        } else {
            viewModelScope.launch {
                val item = catalog.getKnowledge(id)
                _state.value = if (item == null) ItemEditorState(done = true)
                else ItemEditorState(
                    loaded = true,
                    isNew = false,
                    name = item.name,
                    sectionId = item.sectionId,
                    storeIds = item.storeIds,
                    prices = item.prices.mapValues { (_, price) -> PriceParser.toEditable(price.cents) },
                    sizes = item.prices.mapValues { (_, price) -> price.size?.format().orEmpty() },
                    note = item.note.orEmpty(),
                )
            }
        }
    }

    fun onNameChange(name: String) = _state.update { it.copy(name = name, error = null) }
    fun onSectionChange(id: Long?) = _state.update { it.copy(sectionId = id) }
    fun onPriceChange(storeId: Long, price: String) =
        _state.update { it.copy(prices = it.prices + (storeId to price), priceError = null) }
    fun onSizeChange(storeId: Long, size: String) =
        _state.update { it.copy(sizes = it.sizes + (storeId to size), priceError = null) }
    fun onNoteChange(note: String) = _state.update { it.copy(note = note) }
    fun onAddToListChange(enabled: Boolean) = _state.update { it.copy(addToList = enabled) }
    fun toggleStore(id: Long) = _state.update {
        it.copy(storeIds = if (id in it.storeIds) it.storeIds - id else it.storeIds + id)
    }

    fun save() {
        val s = _state.value
        if (s.name.isBlank()) {
            _state.update { it.copy(error = "Name can't be empty") }
            return
        }
        val parsed = s.storeIds.associateWith { id -> PriceParser.parseInput(s.prices[id].orEmpty(), s.sizes[id].orEmpty()) }
        if (parsed.values.any { it == null }) {
            _state.update { it.copy(priceError = "Enter a price like 3.49 and a size like 12 oz, lb or dozen") }
            return
        }
        val prices = parsed.mapValues { it.value!! }
        viewModelScope.launch {
            try {
                val id = itemId
                if (id == null) {
                    val createdId = catalog.create(s.name, s.sectionId, s.storeIds, s.note, prices)
                    if (s.addToList) shopping.addExisting(createdId)
                    val cleanName = s.name.trim().replace(Regex("\\s+"), " ")
                    val message = if (s.addToList) "Saved $cleanName and added to list" else "Saved $cleanName"
                    _state.update { it.copy(done = true, doneMessage = message) }
                } else {
                    catalog.update(id, s.name, s.sectionId, s.storeIds, s.note, prices)
                    _state.update { it.copy(done = true) }
                }
            } catch (e: DuplicateItemNameException) {
                _state.update { it.copy(error = "\"${e.existingName}\" already exists") }
            }
        }
    }

    fun delete() {
        val id = itemId ?: return
        viewModelScope.launch {
            catalog.delete(id)
            _state.update { it.copy(done = true) }
        }
    }
}
