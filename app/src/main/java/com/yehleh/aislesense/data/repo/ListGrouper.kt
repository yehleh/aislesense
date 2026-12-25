package com.yehleh.aislesense.data.repo

import com.yehleh.aislesense.data.db.dao.ListEntryRow
import com.yehleh.aislesense.data.db.entities.ItemStore
import com.yehleh.aislesense.data.db.entities.Section
import com.yehleh.aislesense.data.db.entities.Store
import com.yehleh.aislesense.data.db.entities.StoreSectionOrder

/** Filters list entries to a store and groups them by section in that store's aisle order. */
object ListGrouper {

    /**
     * @param storeFilter null for "All"; otherwise only entries available at that store, plus
     *   entries with no store assigned (they can be bought anywhere).
     */
    fun group(
        entries: List<ListEntryRow>,
        itemStores: List<ItemStore>,
        stores: List<Store>,
        sections: List<Section>,
        storeOrders: List<StoreSectionOrder>,
        storeFilter: Long?,
    ): List<SectionGroup> {
        val storesById = stores.associateBy { it.id }
        val linksByItem = itemStores.groupBy { it.itemId }
        val sectionsById = sections.associateBy { it.id }
        val storeRows = storeFilter?.let { id -> storeOrders.filter { it.storeId == id } }.orEmpty()
        val orderForStore = storeRows.filterNot { it.hidden }.associate { it.sectionId to it.position }
        val hiddenForStore = storeRows.filter { it.hidden }.map { it.sectionId }.toSet()

        fun sectionRank(sectionId: Long?): Int {
            if (sectionId == null) return Int.MAX_VALUE
            val defaultOrder = sectionsById[sectionId]?.defaultOrder ?: return Int.MAX_VALUE - 1
            if (sectionId in hiddenForStore) return 20_000 + defaultOrder
            return orderForStore[sectionId] ?: (10_000 + defaultOrder)
        }

        return entries
            .mapNotNull { entry ->
                val links = linksByItem[entry.itemId].orEmpty()
                val storeIds = links.map { it.storeId }
                if (storeFilter != null && storeIds.isNotEmpty() && storeFilter !in storeIds) return@mapNotNull null
                ListItemUi(
                    entry = entry,
                    stores = storeIds.mapNotNull { storesById[it] }.sortedBy { it.sortIndex },
                    prices = StorePrice.pricesOf(links),
                )
            }
            .groupBy { it.entry.sectionId?.takeIf { id -> id in sectionsById } }
            .entries
            .sortedBy { sectionRank(it.key) }
            .map { (sectionId, items) ->
                SectionGroup(
                    section = sectionId?.let { sectionsById[it] },
                    items = items.sortedWith(compareBy({ it.entry.checked }, { it.entry.name.lowercase() })),
                )
            }
    }

    /**
     * The store with the lowest known price for this item, or null when no store has a price.
     * When every priced store has a size of the same kind (all weights, all volumes or all
     * counts) they are compared per unit, so 12 oz for $3 beats 8 oz for $2.50; otherwise the
     * sticker prices are compared. Ties keep the item's store order.
     */
    fun cheapestStore(item: ListItemUi): Pair<Store, StorePrice>? =
        cheapestStore(item.stores, item.prices)

    fun cheapestStore(stores: List<Store>, prices: Map<Long, StorePrice>): Pair<Store, StorePrice>? =
        stores.mapNotNull { store -> prices[store.id]?.let { store to it } }.let { priced ->
            if (comparablePerUnit(priced.map { it.second })) priced.minByOrNull { it.second.perBase!! }
            else priced.minByOrNull { it.second.cents }
        }

    /** True when all [prices] have sizes of one dimension, so their unit prices can be compared. */
    fun comparablePerUnit(prices: Collection<StorePrice>): Boolean =
        prices.isNotEmpty() && prices.all { it.size != null } && prices.map { it.size!!.unit.dimension }.distinct().size == 1

    /** Orders stores by their count, highest first; ties keep the given order. */
    fun sortByCount(stores: List<Store>, counts: Map<Long, Int>): List<Store> =
        stores.sortedByDescending { counts[it.id] ?: 0 }

    /** Unchecked entry counts per store (entries with no store count toward every store). */
    fun countsByStore(entries: List<ListEntryRow>, itemStores: List<ItemStore>, stores: List<Store>): Map<Long, Int> {
        val storeIdsByItem = itemStores.groupBy({ it.itemId }, { it.storeId })
        val open = entries.filterNot { it.checked }
        return stores.associate { store ->
            store.id to open.count { e ->
                val ids = storeIdsByItem[e.itemId].orEmpty()
                ids.isEmpty() || store.id in ids
            }
        }
    }
}
