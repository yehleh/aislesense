package com.yehleh.aislesense.data

import com.yehleh.aislesense.data.db.dao.ListEntryRow
import com.yehleh.aislesense.data.db.entities.ItemStore
import com.yehleh.aislesense.data.db.entities.Section
import com.yehleh.aislesense.data.db.entities.Store
import com.yehleh.aislesense.data.db.entities.StoreSectionOrder
import com.yehleh.aislesense.data.repo.ListGrouper
import org.junit.Assert.assertEquals
import org.junit.Test

class ListGrouperTest {
    private val produce = Section(1, "Produce", 0)
    private val dairy = Section(2, "Dairy", 1)
    private val snacks = Section(3, "Snacks", 2)
    private val sections = listOf(produce, dairy, snacks)
    private val costco = Store(10, "Costco", sortIndex = 0)
    private val shoprite = Store(11, "ShopRite", sortIndex = 1)
    private val stores = listOf(costco, shoprite)

    private fun entry(id: Long, name: String, section: Section?, checked: Boolean = false) =
        ListEntryRow(id, itemId = id, name = name, quantity = null, note = null, checked = checked, addedAt = 0,
            sectionId = section?.id, sectionName = section?.name, sectionDefaultOrder = section?.defaultOrder)

    private val entries = listOf(
        entry(1, "Milk", dairy),
        entry(2, "Apples", produce),
        entry(3, "Chips", snacks),
        entry(4, "Batteries", null),
        entry(5, "Bananas", produce, checked = true),
    )
    private val itemStores = listOf(
        ItemStore(1, costco.id), ItemStore(1, shoprite.id),
        ItemStore(2, shoprite.id),
        ItemStore(3, costco.id),
        // 4 and 5 have no store: available anywhere.
    )

    private fun names(storeFilter: Long?, orders: List<StoreSectionOrder> = emptyList()) =
        ListGrouper.group(entries, itemStores, stores, sections, orders, storeFilter)
            .map { g -> (g.section?.name ?: "Unsorted") to g.items.map { it.entry.name } }

    @Test fun `all view groups every entry by default section order, unsorted last, checked items last`() {
        assertEquals(
            listOf(
                "Produce" to listOf("Apples", "Bananas"),
                "Dairy" to listOf("Milk"),
                "Snacks" to listOf("Chips"),
                "Unsorted" to listOf("Batteries"),
            ),
            names(null),
        )
    }

    @Test fun `store view keeps items sold there plus items with no store`() {
        assertEquals(
            listOf(
                "Produce" to listOf("Bananas"),
                "Dairy" to listOf("Milk"),
                "Snacks" to listOf("Chips"),
                "Unsorted" to listOf("Batteries"),
            ),
            names(costco.id),
        )
    }

    @Test fun `store view follows that store's aisle order`() {
        val orders = listOf(
            StoreSectionOrder(shoprite.id, snacks.id, 0),
            StoreSectionOrder(shoprite.id, dairy.id, 1),
            StoreSectionOrder(shoprite.id, produce.id, 2),
        )
        assertEquals(listOf("Dairy", "Produce", "Unsorted"), names(shoprite.id, orders).map { it.first })
        // Another store's order doesn't leak into this one.
        assertEquals(listOf("Produce", "Dairy", "Snacks", "Unsorted"), names(costco.id, orders).map { it.first })
    }

    @Test fun `store view sorts hidden sections after visible ones and before unsorted`() {
        val orders = listOf(
            StoreSectionOrder(costco.id, produce.id, 0, hidden = true),
            StoreSectionOrder(costco.id, snacks.id, 0, hidden = false),
            // Dairy has no row -> unranked visible, should still come before hidden Produce.
        )
        assertEquals(
            listOf("Snacks", "Dairy", "Produce", "Unsorted"),
            names(costco.id, orders).map { it.first },
        )
        // All view ignores per-store hiding.
        assertEquals(
            listOf("Produce", "Dairy", "Snacks", "Unsorted"),
            names(null, orders).map { it.first },
        )
    }

    @Test fun `cheapest store is the one with the lowest known price`() {
        val priced = listOf(
            ItemStore(1, costco.id, priceCents = 349, priceUpdatedAt = 1),
            ItemStore(1, shoprite.id, priceCents = 299, priceUpdatedAt = 2),
        )
        val item = ListGrouper.group(entries.filter { it.id == 1L }, priced, stores, sections, emptyList(), null)
            .single().items.single()

        val best = ListGrouper.cheapestStore(item)!!
        assertEquals(shoprite.id, best.first.id)
        assertEquals(299L, best.second.cents)
    }

    @Test fun `cheapest store compares per unit when sizes are comparable`() {
        val priced = listOf(
            ItemStore(1, costco.id, priceCents = 500, sizeAmount = 2.0, sizeUnit = "LB"),
            ItemStore(1, shoprite.id, priceCents = 399, sizeAmount = 24.0, sizeUnit = "OZ"),
        )
        val item = ListGrouper.group(entries.filter { it.id == 1L }, priced, stores, sections, emptyList(), null)
            .single().items.single()
        // $2.50/lb at Costco beats $2.66/lb at ShopRite despite the higher sticker price.
        assertEquals(costco, ListGrouper.cheapestStore(item)!!.first)
    }

    @Test fun `cheapest store falls back to sticker price when sizes are missing or mixed`() {
        val priced = listOf(
            ItemStore(1, costco.id, priceCents = 500, sizeAmount = 2.0, sizeUnit = "LB"),
            ItemStore(1, shoprite.id, priceCents = 399, sizeAmount = 1.0, sizeUnit = "DOZEN"),
        )
        val item = ListGrouper.group(entries.filter { it.id == 1L }, priced, stores, sections, emptyList(), null)
            .single().items.single()
        assertEquals(shoprite, ListGrouper.cheapestStore(item)!!.first)
    }

    @Test fun `cheapest store ignores stores without a price`() {
        val priced = listOf(
            ItemStore(1, costco.id, priceCents = 349, priceUpdatedAt = 1),
            ItemStore(1, shoprite.id),
        )
        val item = ListGrouper.group(entries.filter { it.id == 1L }, priced, stores, sections, emptyList(), null)
            .single().items.single()

        assertEquals(costco.id, ListGrouper.cheapestStore(item)!!.first.id)
    }

    @Test fun `cheapest store is null when no store has a price`() {
        val item = ListGrouper.group(entries.filter { it.id == 1L }, itemStores, stores, sections, emptyList(), null)
            .single().items.single()

        assertEquals(null, ListGrouper.cheapestStore(item))
    }

    @Test fun `cheapest store breaks ties by store order`() {
        val priced = listOf(
            ItemStore(1, shoprite.id, priceCents = 299),
            ItemStore(1, costco.id, priceCents = 299),
        )
        val item = ListGrouper.group(entries.filter { it.id == 1L }, priced, stores, sections, emptyList(), null)
            .single().items.single()

        // Stores are sorted by sortIndex, so Costco comes first despite the link order.
        assertEquals(costco.id, ListGrouper.cheapestStore(item)!!.first.id)
    }

    @Test fun `counts include unchecked entries available at each store`() {
        assertEquals(mapOf(costco.id to 3, shoprite.id to 3), ListGrouper.countsByStore(entries, itemStores, stores))
    }

    @Test fun `stores are ordered by count descending, ties keep existing order`() {
        val other = Store(12, "Aldi", sortIndex = 2)
        val all = listOf(costco, shoprite, other)
        val counts = mapOf(costco.id to 1, shoprite.id to 5, other.id to 1)
        assertEquals(
            listOf(shoprite.id, costco.id, other.id),
            ListGrouper.sortByCount(all, counts).map { it.id },
        )
    }
}
