package com.yehleh.aislesense.data.repo

import com.yehleh.aislesense.data.db.dao.ListEntryRow
import com.yehleh.aislesense.data.db.entities.Section
import com.yehleh.aislesense.data.db.entities.ItemStore
import com.yehleh.aislesense.data.db.entities.Store
import com.yehleh.aislesense.data.price.PackageSize
import com.yehleh.aislesense.data.price.SizeUnit
import com.yehleh.aislesense.data.price.UnitPrice

/** The last known price of an item at a particular store, and optionally the size it buys. */
data class StorePrice(val cents: Long, val updatedAt: Long?, val size: PackageSize? = null) {
    /** Cents per gram, millilitre or item; null when the size is unknown. */
    val perBase: Double? get() = size?.let { UnitPrice.perBase(cents, it) }

    companion object {
        fun of(link: ItemStore): StorePrice? = link.priceCents?.let { StorePrice(it, link.priceUpdatedAt, sizeOf(link)) }

        fun sizeOf(link: ItemStore): PackageSize? {
            val amount = link.sizeAmount?.takeIf { it > 0.0 && it.isFinite() } ?: return null
            val unit = link.sizeUnit?.let { runCatching { SizeUnit.valueOf(it) }.getOrNull() } ?: return null
            return PackageSize(amount, unit)
        }

        fun pricesOf(links: List<ItemStore>): Map<Long, StorePrice> =
            links.mapNotNull { link -> of(link)?.let { link.storeId to it } }.toMap()
    }
}

/** A price typed by the user: [cents] null clears the price; [size] null means no size given. */
data class PriceInput(val cents: Long?, val size: PackageSize? = null)

/** What the app remembers about an item: its section, the stores it can be bought at, and prices. */
data class ItemKnowledge(
    val itemId: Long,
    val name: String,
    val sectionId: Long?,
    val storeIds: Set<Long>,
    val note: String? = null,
    val prices: Map<Long, StorePrice> = emptyMap(),
)

data class CatalogEntry(
    val id: Long,
    val name: String,
    val sectionId: Long?,
    val sectionName: String?,
    val stores: List<Store>,
    val prices: Map<Long, StorePrice> = emptyMap(),
)

data class ListItemUi(
    val entry: ListEntryRow,
    val stores: List<Store>,
    val prices: Map<Long, StorePrice> = emptyMap(),
)

data class SectionGroup(
    /** Null for items without a section. */
    val section: Section?,
    val items: List<ListItemUi>,
)

/** A store's sections split into active (in walking order) and hidden (excluded from this store). */
data class StoreSections(
    val visible: List<Section>,
    val hidden: List<Section>,
)

data class SectionWithCount(
    val section: Section,
    val itemCount: Int,
    /** True for the catch-all "Other" section, which cannot be renamed or deleted. */
    val isProtected: Boolean,
)

class DuplicateItemNameException(val existingName: String) :
    IllegalArgumentException("An item named \"$existingName\" already exists")

class DuplicateSectionNameException(val existingName: String) :
    IllegalArgumentException("A section named \"$existingName\" already exists")
