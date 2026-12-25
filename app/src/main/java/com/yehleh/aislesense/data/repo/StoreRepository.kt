package com.yehleh.aislesense.data.repo

import androidx.room.withTransaction
import com.yehleh.aislesense.data.db.AppDatabase
import com.yehleh.aislesense.data.db.Seed
import com.yehleh.aislesense.data.StorePalette
import com.yehleh.aislesense.data.db.entities.Section
import com.yehleh.aislesense.data.db.entities.Store
import com.yehleh.aislesense.data.db.entities.StoreSectionOrder
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class StoreRepository @Inject constructor(private val db: AppDatabase) {
    private val storeDao = db.storeDao()
    private val sectionDao = db.sectionDao()

    fun observeStores(): Flow<List<Store>> = storeDao.observeStores()

    fun observeSections(): Flow<List<Section>> = sectionDao.observeSections()

    fun observeSectionsWithCounts(): Flow<List<SectionWithCount>> =
        combine(sectionDao.observeSections(), sectionDao.observeItemCounts()) { sections, counts ->
            val byId = counts.associate { it.sectionId to it.count }
            sections.map { section ->
                SectionWithCount(
                    section = section,
                    itemCount = byId[section.id] ?: 0,
                    isProtected = isProtected(section),
                )
            }
        }

    fun observeAllStoreOrders(): Flow<List<StoreSectionOrder>> = sectionDao.observeAllStoreOrders()

    suspend fun getSections(): List<Section> = sectionDao.getSections()

    suspend fun getStore(id: Long): Store? = storeDao.getStore(id)

    /** The id of the catch-all "Other" section, used when nothing better is known. */
    suspend fun otherSectionId(): Long? = sectionDao.getSections().firstOrNull { isProtected(it) }?.id

    /**
     * Adds a global section, placing it just before "Other" in the default order so "Other"
     * stays at the bottom.
     */
    suspend fun addSection(name: String): Long = db.withTransaction {
        val clean = cleanSectionName(name)
        require(clean.isNotEmpty()) { "Section name is empty" }
        sectionDao.getSectionByName(clean)?.let { throw DuplicateSectionNameException(it.name) }
        val other = sectionDao.getSections().firstOrNull { isProtected(it) }
        val order = if (other != null) {
            sectionDao.updateSection(other.copy(defaultOrder = other.defaultOrder + 1))
            other.defaultOrder
        } else {
            sectionDao.nextDefaultOrder()
        }
        sectionDao.insertSection(Section(name = clean, defaultOrder = order))
    }

    suspend fun renameSection(id: Long, name: String) = db.withTransaction {
        val existing = requireNotNull(sectionDao.getSection(id)) { "Section $id not found" }
        require(!isProtected(existing)) { "\"${Seed.OTHER}\" cannot be renamed" }
        val clean = cleanSectionName(name)
        require(clean.isNotEmpty()) { "Section name is empty" }
        val clash = sectionDao.getSectionByName(clean)
        if (clash != null && clash.id != id) throw DuplicateSectionNameException(clash.name)
        sectionDao.updateSection(existing.copy(name = clean))
    }

    /** Deletes a global section and moves any catalog items in it to "Other". */
    suspend fun deleteSection(id: Long) = db.withTransaction {
        val existing = sectionDao.getSection(id) ?: return@withTransaction
        require(!isProtected(existing)) { "\"${Seed.OTHER}\" cannot be deleted" }
        sectionDao.reassignItems(id, otherSectionId())
        sectionDao.deleteSection(id)
    }

    /**
     * Re-adds any missing sections from [Seed.DEFAULT_SECTIONS] without deleting custom sections
     * or altering existing items or store orders. Returns how many sections were restored.
     */
    suspend fun restoreDefaultSections(): Int = db.withTransaction {
        val existing = sectionDao.getSections()
        val existingNames = existing.map { it.name.lowercase() }.toSet()
        val missing = Seed.DEFAULT_SECTIONS.filterNot { it.lowercase() in existingNames }
        if (missing.isEmpty()) return@withTransaction 0

        val nonOtherMissing = missing.filterNot { it.equals(Seed.OTHER, ignoreCase = true) }
        val other = existing.firstOrNull { isProtected(it) }
        if (other != null) {
            var nextOrder = other.defaultOrder
            sectionDao.updateSection(other.copy(defaultOrder = nextOrder + nonOtherMissing.size))
            nonOtherMissing.forEach { name ->
                sectionDao.insertSection(Section(name = name, defaultOrder = nextOrder++))
            }
        } else {
            var nextOrder = sectionDao.nextDefaultOrder()
            missing.forEach { name ->
                sectionDao.insertSection(Section(name = name, defaultOrder = nextOrder++))
            }
        }
        missing.size
    }

    /** Adds a store; without an explicit [color] it gets the first palette color no other store uses. */
    suspend fun addStore(name: String, type: String?, color: Int? = null): Long {
        val used = storeDao.getStores().map { StorePalette.colorOf(it) }
        return storeDao.insert(
            Store(
                name = name.trim(),
                type = type?.trim()?.ifEmpty { null },
                sortIndex = storeDao.nextSortIndex(),
                color = color ?: StorePalette.nextUnused(used),
            ),
        )
    }

    suspend fun updateStore(store: Store) =
        storeDao.update(store.copy(name = store.name.trim(), type = store.type?.trim()?.ifEmpty { null }))

    suspend fun deleteStore(id: Long) = storeDao.delete(id)

    /** Sections in the order they appear in this store (custom order first, then defaults; hidden last). */
    fun observeSectionOrder(storeId: Long): Flow<List<Section>> =
        combine(sectionDao.observeSections(), sectionDao.observeStoreOrder(storeId)) { sections, order ->
            sortForStore(sections, order)
        }

    /** A store's sections split into active (walking order) and hidden (not in this store). */
    fun observeStoreSections(storeId: Long): Flow<StoreSections> =
        combine(sectionDao.observeSections(), sectionDao.observeStoreOrder(storeId)) { sections, order ->
            splitForStore(sections, order)
        }

    /** Saves the walking order of visible sections while keeping hidden sections hidden. */
    suspend fun setSectionOrder(storeId: Long, orderedSectionIds: List<Long>) = db.withTransaction {
        val visibleSet = orderedSectionIds.toSet()
        val preservedHidden = sectionDao.getStoreOrder(storeId)
            .filter { it.hidden && it.sectionId !in visibleSet }
        sectionDao.clearStoreOrder(storeId)
        val visibleRows = orderedSectionIds.mapIndexed { i, id -> StoreSectionOrder(storeId, id, i, hidden = false) }
        val hiddenRows = preservedHidden.mapIndexed { i, row ->
            StoreSectionOrder(storeId, row.sectionId, orderedSectionIds.size + i, hidden = true)
        }
        sectionDao.insertStoreOrder(visibleRows + hiddenRows)
    }

    /** Hides or restores a section for a single store without changing other stores or catalog items. */
    suspend fun setSectionHidden(storeId: Long, sectionId: Long, hidden: Boolean) = db.withTransaction {
        val current = splitForStore(sectionDao.getSections(), sectionDao.getStoreOrder(storeId))
        val target = (current.visible + current.hidden).firstOrNull { it.id == sectionId } ?: return@withTransaction
        val visible = if (hidden) {
            current.visible.filterNot { it.id == sectionId }
        } else {
            current.visible.filterNot { it.id == sectionId } + target
        }
        val hiddenList = if (hidden) {
            current.hidden.filterNot { it.id == sectionId } + target
        } else {
            current.hidden.filterNot { it.id == sectionId }
        }
        sectionDao.clearStoreOrder(storeId)
        val rows = visible.mapIndexed { i, s -> StoreSectionOrder(storeId, s.id, i, hidden = false) } +
            hiddenList.mapIndexed { i, s -> StoreSectionOrder(storeId, s.id, visible.size + i, hidden = true) }
        sectionDao.insertStoreOrder(rows)
    }

    suspend fun resetSectionOrder(storeId: Long) = sectionDao.clearStoreOrder(storeId)

    private fun cleanSectionName(name: String): String = name.trim().replace(Regex("\\s+"), " ")

    companion object {
        fun isProtected(section: Section): Boolean = section.name.equals(Seed.OTHER, ignoreCase = true)

        fun splitForStore(sections: List<Section>, order: List<StoreSectionOrder>): StoreSections {
            val hiddenIds = order.filter { it.hidden }.map { it.sectionId }.toSet()
            val pos = order.filterNot { it.hidden }.associate { it.sectionId to it.position }
            val visible = sections
                .filterNot { it.id in hiddenIds }
                .sortedWith(compareBy({ pos[it.id] ?: Int.MAX_VALUE }, { it.defaultOrder }))
            val hidden = sections
                .filter { it.id in hiddenIds }
                .sortedBy { it.defaultOrder }
            return StoreSections(visible = visible, hidden = hidden)
        }

        fun sortForStore(sections: List<Section>, order: List<StoreSectionOrder>): List<Section> {
            val split = splitForStore(sections, order)
            return split.visible + split.hidden
        }
    }
}
