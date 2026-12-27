package com.yehleh.aislesense.data

import com.yehleh.aislesense.data.db.AppDatabase
import com.yehleh.aislesense.data.price.PackageSize
import com.yehleh.aislesense.data.price.SizeUnit
import com.yehleh.aislesense.data.repo.CatalogRepository
import com.yehleh.aislesense.data.repo.DuplicateItemNameException
import com.yehleh.aislesense.data.repo.DuplicateSectionNameException
import com.yehleh.aislesense.data.repo.PriceInput
import com.yehleh.aislesense.data.repo.ShoppingRepository
import com.yehleh.aislesense.data.repo.StoreRepository
import com.yehleh.aislesense.inMemoryDb
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class RepositoryTest {
    private lateinit var db: AppDatabase
    private lateinit var catalog: CatalogRepository
    private lateinit var shopping: ShoppingRepository
    private lateinit var storeRepo: StoreRepository

    @Before fun setUp() {
        db = inMemoryDb()
        catalog = CatalogRepository(db)
        shopping = ShoppingRepository(db, catalog)
        storeRepo = StoreRepository(db)
    }

    @After fun tearDown() = db.close()

    @Test fun `default sections are seeded in shopping order`() = runTest {
        val names = storeRepo.getSections().map { it.name }
        assertEquals(
            listOf(
                "Produce", "Deli", "Dairy", "Meat & Fish", "Dry Goods", "Canned & Jarred",
                "Spices & Baking", "Frozen", "Snacks", "Bakery", "Beverages", "Household",
                "Personal Care", "Other",
            ),
            names,
        )
    }

    @Test fun `stores picked for an item are remembered the next time it is added`() = runTest {
        val a = storeRepo.addStore("Costco", "Warehouse")
        val b = storeRepo.addStore("ShopRite", null)
        val dairy = storeRepo.getSections().first { it.name == "Dairy" }.id

        shopping.addToList("Milk", "2", dairy, setOf(a, b))
        val entry = shopping.observeEntries().first().single()
        shopping.remove(entry.id)

        val remembered = catalog.findByName("milk ")!!
        assertEquals(setOf(a, b), remembered.storeIds)
        assertEquals(dairy, remembered.sectionId)
        assertEquals("Milk", remembered.name)
    }

    @Test fun `clearing checked items can be undone without duplicating re-added items`() = runTest {
        shopping.addToList("Milk", null, null, emptySet())
        shopping.addToList("Bread", null, null, emptySet())
        shopping.addToList("Eggs", null, null, emptySet())
        shopping.observeEntries().first().filter { it.name != "Eggs" }.forEach { shopping.setChecked(it.id, true) }

        val cleared = shopping.clearChecked()
        assertEquals(listOf("Eggs"), shopping.observeEntries().first().map { it.name })

        shopping.addToList("Milk", null, null, emptySet())
        shopping.restoreCleared(cleared)

        val entries = shopping.observeEntries().first()
        assertEquals(listOf("Bread", "Eggs", "Milk"), entries.map { it.name }.sorted())
        assertTrue(entries.single { it.name == "Bread" }.checked)
        assertFalse(entries.single { it.name == "Milk" }.checked)
    }

    @Test fun `adding again updates the remembered stores and does not duplicate the entry`() = runTest {
        val a = storeRepo.addStore("Costco", null)
        val b = storeRepo.addStore("ShopRite", null)

        shopping.addToList("Eggs", null, null, setOf(a))
        val first = shopping.observeEntries().first().single()
        shopping.setChecked(first.id, true)
        shopping.addToList("egg", "12", null, setOf(b))

        val entries = shopping.observeEntries().first()
        assertEquals(1, entries.size)
        assertFalse(entries.single().checked)
        assertEquals("12", entries.single().quantity)
        assertEquals(setOf(b), catalog.findByName("Eggs")!!.storeIds)
    }

    @Test fun `editing an item's stores is used on the next add`() = runTest {
        val a = storeRepo.addStore("Costco", null)
        val b = storeRepo.addStore("Target", null)
        val id = shopping.addToList("Paper towels", null, null, setOf(a))

        catalog.update(id, "Paper towels", null, setOf(b))

        assertEquals(setOf(b), catalog.findByName("paper towel")!!.storeIds)
    }

    @Test fun `a note is remembered with the item and shown on the list`() = runTest {
        val id = shopping.addToList("Milk", null, null, emptySet())

        catalog.setNote(id, "  $3.49 at ShopRite  ")

        assertEquals("$3.49 at ShopRite", catalog.findByName("milk")!!.note)
        assertEquals("$3.49 at ShopRite", shopping.observeEntries().first().single().note)
    }

    @Test fun `a blank note clears it`() = runTest {
        val id = shopping.addToList("Milk", null, null, emptySet())
        catalog.setNote(id, "price")

        catalog.setNote(id, "   ")

        assertNull(catalog.findByName("milk")!!.note)
    }

    @Test fun `a note survives re-adding and editing the item`() = runTest {
        val id = shopping.addToList("Milk", null, null, emptySet())
        catalog.setNote(id, "price")

        shopping.addToList("milk", "2", null, emptySet())
        assertEquals("price", catalog.findByName("Milk")!!.note)

        catalog.update(id, "Whole milk", null, emptySet(), "price")
        assertEquals("price", catalog.findByName("Whole milk")!!.note)
    }

    @Test fun `a price is remembered per store and survives re-adding the item`() = runTest {
        val a = storeRepo.addStore("Costco", null)
        val b = storeRepo.addStore("ShopRite", null)
        val id = shopping.addToList("Milk", null, null, setOf(a, b))

        catalog.update(id, "Milk", null, setOf(a, b), null, mapOf(a to PriceInput(349L), b to PriceInput(299L)))
        assertEquals(349L, catalog.findByName("milk")!!.prices.getValue(a).cents)
        assertEquals(299L, catalog.findByName("milk")!!.prices.getValue(b).cents)

        shopping.addToList("milk", "2", null, setOf(a, b))
        assertEquals(349L, catalog.findByName("milk")!!.prices.getValue(a).cents)
        assertEquals(299L, catalog.findByName("milk")!!.prices.getValue(b).cents)
    }

    @Test fun `an unchanged price keeps its timestamp and a new one is recorded`() = runTest {
        val a = storeRepo.addStore("Costco", null)
        val id = shopping.addToList("Milk", null, null, setOf(a))

        catalog.update(id, "Milk", null, setOf(a), null, mapOf(a to PriceInput(349L)))
        val first = catalog.findByName("milk")!!.prices.getValue(a)
        catalog.update(id, "Milk", null, setOf(a), null, mapOf(a to PriceInput(349L)))
        assertEquals(first.updatedAt, catalog.findByName("milk")!!.prices.getValue(a).updatedAt)

        catalog.update(id, "Milk", null, setOf(a), null, mapOf(a to PriceInput(399L)))
        val changed = catalog.findByName("milk")!!.prices.getValue(a)
        assertEquals(399L, changed.cents)
        assertFalse(changed.updatedAt == null)
    }

    @Test fun `a blank price clears it while an absent entry keeps it`() = runTest {
        val a = storeRepo.addStore("Costco", null)
        val id = shopping.addToList("Milk", null, null, setOf(a))
        catalog.update(id, "Milk", null, setOf(a), null, mapOf(a to PriceInput(349L)))

        catalog.update(id, "Milk", null, setOf(a), null, emptyMap())
        assertEquals(349L, catalog.findByName("milk")!!.prices.getValue(a).cents)

        catalog.update(id, "Milk", null, setOf(a), null, mapOf(a to PriceInput(null)))
        assertNull(catalog.findByName("milk")!!.prices[a])
    }

    @Test fun `quick details update sets note and prices without changing stores or section`() = runTest {
        val a = storeRepo.addStore("Costco", null)
        val b = storeRepo.addStore("ShopRite", null)
        val dairy = storeRepo.getSections().first { it.name == "Dairy" }.id
        val id = shopping.addToList("Milk", null, dairy, setOf(a, b))

        catalog.setDetails(id, "Get 2%", mapOf(a to PriceInput(349L), b to PriceInput(null)))

        val known = catalog.findByName("milk")!!
        assertEquals("Get 2%", known.note)
        assertEquals(setOf(a, b), known.storeIds)
        assertEquals(dairy, known.sectionId)
        assertEquals(349L, known.prices.getValue(a).cents)
        assertNull(known.prices[b])
    }

    @Test fun `a price remembers its size, and changing only the size bumps the timestamp`() = runTest {
        val a = storeRepo.addStore("Costco", null)
        val id = catalog.remember("Coffee", null, setOf(a))
        val oz12 = PackageSize(12.0, SizeUnit.OZ)
        catalog.update(id, "Coffee", null, setOf(a), null, mapOf(a to PriceInput(899L, oz12)))
        val first = catalog.findByName("coffee")!!.prices.getValue(a)
        assertEquals(oz12, first.size)

        Thread.sleep(5)
        catalog.update(id, "Coffee", null, setOf(a), null, mapOf(a to PriceInput(899L, oz12.copy(amount = 16.0))))
        val changed = catalog.findByName("coffee")!!.prices.getValue(a)
        assertEquals(16.0, changed.size!!.amount, 0.0)
        assert(changed.updatedAt!! > first.updatedAt!!)

        catalog.update(id, "Coffee", null, setOf(a), null, mapOf(a to PriceInput(null, oz12)))
        assertNull(catalog.findByName("coffee")!!.prices[a])
    }

    @Test fun `removing a store drops its remembered price`() = runTest {
        val a = storeRepo.addStore("Costco", null)
        val b = storeRepo.addStore("ShopRite", null)
        val id = shopping.addToList("Milk", null, null, setOf(a, b))
        catalog.update(id, "Milk", null, setOf(a, b), null, mapOf(a to PriceInput(349L), b to PriceInput(299L)))

        catalog.update(id, "Milk", null, setOf(b), null, emptyMap())

        val prices = catalog.findByName("milk")!!.prices
        assertNull(prices[a])
        assertEquals(299L, prices.getValue(b).cents)
    }

    @Test(expected = DuplicateItemNameException::class)
    fun `renaming onto an existing item is rejected`() = runTest {
        shopping.addToList("Apples", null, null, emptySet())
        val id = shopping.addToList("Pears", null, null, emptySet())
        catalog.update(id, "apple", null, emptySet())
    }

    @Test fun `creating a catalog item saves details without putting it on the list`() = runTest {
        val store = storeRepo.addStore("Costco", null)
        val dairy = storeRepo.getSections().first { it.name == "Dairy" }.id

        val id = catalog.create(
            name = "  Greek   Yogurt ",
            sectionId = dairy,
            storeIds = setOf(store),
            note = "Plain 32 oz",
            prices = mapOf(store to PriceInput(549L, PackageSize(32.0, SizeUnit.OZ))),
        )

        assertTrue(shopping.observeEntries().first().isEmpty())
        val saved = catalog.getKnowledge(id)!!
        assertEquals("Greek Yogurt", saved.name)
        assertEquals(dairy, saved.sectionId)
        assertEquals(setOf(store), saved.storeIds)
        assertEquals("Plain 32 oz", saved.note)
        assertEquals(549L, saved.prices.getValue(store).cents)
        assertEquals(PackageSize(32.0, SizeUnit.OZ), saved.prices.getValue(store).size)
    }

    @Test(expected = DuplicateItemNameException::class)
    fun `creating a duplicate catalog item is rejected`() = runTest {
        catalog.create("Apples", null, emptySet())
        catalog.create("apple", null, emptySet())
    }

    @Test fun `deleting a store removes it from items`() = runTest {
        val a = storeRepo.addStore("Costco", null)
        shopping.addToList("Rice", null, null, setOf(a))
        storeRepo.deleteStore(a)
        assertEquals(emptySet<Long>(), catalog.findByName("rice")!!.storeIds)
    }

    @Test fun `deleting a catalog item removes it from the list`() = runTest {
        val id = shopping.addToList("Bread", null, null, emptySet())
        catalog.delete(id)
        assertEquals(0, shopping.observeEntries().first().size)
        assertNull(catalog.findByName("bread"))
    }

    @Test fun `custom section order is applied per store`() = runTest {
        val store = storeRepo.addStore("Aldi", null)
        val sections = storeRepo.getSections()
        val reversed = sections.reversed().map { it.id }
        storeRepo.setSectionOrder(store, reversed)
        assertEquals(reversed, storeRepo.observeSectionOrder(store).first().map { it.id })

        storeRepo.resetSectionOrder(store)
        assertEquals(sections.map { it.id }, storeRepo.observeSectionOrder(store).first().map { it.id })
    }

    @Test fun `adding a global section places it just before Other`() = runTest {
        val id = storeRepo.addSection("  Pet   Supplies ")
        val sections = storeRepo.getSections()
        assertEquals("Pet Supplies", sections[sections.lastIndex - 1].name)
        assertEquals(id, sections[sections.lastIndex - 1].id)
        assertEquals("Other", sections.last().name)
    }

    @Test(expected = DuplicateSectionNameException::class)
    fun `adding a duplicate section name is rejected case-insensitively`() = runTest {
        storeRepo.addSection("dairy")
    }

    @Test fun `renaming a section updates its name and rejects duplicates`() = runTest {
        val id = storeRepo.addSection("Pet")
        storeRepo.renameSection(id, "Pet Supplies")
        assertEquals("Pet Supplies", storeRepo.getSections().first { it.id == id }.name)

        var threw = false
        try {
            storeRepo.renameSection(id, "DAIRY")
        } catch (_: DuplicateSectionNameException) {
            threw = true
        }
        assertTrue(threw)
    }

    @Test fun `deleting a section reassigns its items to Other and removes store order rows`() = runTest {
        val store = storeRepo.addStore("Costco", null)
        val petId = storeRepo.addSection("Pet")
        val otherId = storeRepo.otherSectionId()!!
        shopping.addToList("Dog food", null, petId, setOf(store))
        storeRepo.setSectionHidden(store, petId, hidden = true)

        storeRepo.deleteSection(petId)

        assertFalse(storeRepo.getSections().any { it.id == petId })
        assertEquals(otherId, catalog.findByName("dog food")!!.sectionId)
        assertFalse(storeRepo.observeStoreSections(store).first().hidden.any { it.id == petId })
    }

    @Test(expected = IllegalArgumentException::class)
    fun `Other section cannot be deleted`() = runTest {
        storeRepo.deleteSection(storeRepo.otherSectionId()!!)
    }

    @Test fun `restoring defaults only adds missing defaults and keeps custom sections`() = runTest {
        val store = storeRepo.addStore("Aldi", null)
        val deli = storeRepo.getSections().first { it.name == "Deli" }.id
        val bakery = storeRepo.getSections().first { it.name == "Bakery" }.id
        val pet = storeRepo.addSection("Pet")
        storeRepo.setSectionHidden(store, pet, hidden = true)

        assertEquals(0, storeRepo.restoreDefaultSections())

        storeRepo.deleteSection(deli)
        storeRepo.deleteSection(bakery)
        assertEquals(2, storeRepo.restoreDefaultSections())

        val names = storeRepo.getSections().map { it.name }
        assertTrue("Deli" in names)
        assertTrue("Bakery" in names)
        assertTrue("Pet" in names)
        assertEquals("Other", names.last())
        // Existing per-store customizations stay intact.
        assertEquals(listOf(pet), storeRepo.observeStoreSections(store).first().hidden.map { it.id })
        assertEquals(0, storeRepo.restoreDefaultSections())
    }

    @Test fun `hiding sections is per store, survives reordering, and clears on reset`() = runTest {
        val cvs = storeRepo.addStore("CVS", "Pharmacy")
        val aldi = storeRepo.addStore("Aldi", "Grocery")
        val deli = storeRepo.getSections().first { it.name == "Deli" }.id
        val meat = storeRepo.getSections().first { it.name == "Meat & Fish" }.id

        storeRepo.setSectionHidden(cvs, deli, hidden = true)
        storeRepo.setSectionHidden(cvs, meat, hidden = true)

        val cvsSplit = storeRepo.observeStoreSections(cvs).first()
        assertEquals(setOf(deli, meat), cvsSplit.hidden.map { it.id }.toSet())
        assertFalse(cvsSplit.visible.any { it.id == deli || it.id == meat })
        // Other stores are unaffected.
        assertTrue(storeRepo.observeStoreSections(aldi).first().hidden.isEmpty())

        // Reordering visible sections keeps hidden sections hidden.
        val reversedVisible = cvsSplit.visible.reversed().map { it.id }
        storeRepo.setSectionOrder(cvs, reversedVisible)
        val afterReorder = storeRepo.observeStoreSections(cvs).first()
        assertEquals(reversedVisible, afterReorder.visible.map { it.id })
        assertEquals(setOf(deli, meat), afterReorder.hidden.map { it.id }.toSet())

        // Unhiding moves a section back to visible.
        storeRepo.setSectionHidden(cvs, deli, hidden = false)
        val afterShow = storeRepo.observeStoreSections(cvs).first()
        assertEquals(listOf(meat), afterShow.hidden.map { it.id })
        assertEquals(deli, afterShow.visible.last().id)

        // Reset restores default order and unhides everything.
        storeRepo.resetSectionOrder(cvs)
        val afterReset = storeRepo.observeStoreSections(cvs).first()
        assertTrue(afterReset.hidden.isEmpty())
        assertEquals(storeRepo.getSections().map { it.id }, afterReset.visible.map { it.id })
    }

    @Test fun `new stores get distinct colors and keep a chosen one`() = runTest {
        val a = storeRepo.addStore("Costco", null)
        val b = storeRepo.addStore("ShopRite", null)
        val chosen = com.yehleh.aislesense.data.StorePalette.COLORS[5]
        val c = storeRepo.addStore("Target", null, chosen)
        val colors = storeRepo.observeStores().first().associate { it.id to it.color }
        assertEquals(com.yehleh.aislesense.data.StorePalette.COLORS[0], colors[a])
        assertEquals(com.yehleh.aislesense.data.StorePalette.COLORS[1], colors[b])
        assertEquals(chosen, colors[c])
    }
}
