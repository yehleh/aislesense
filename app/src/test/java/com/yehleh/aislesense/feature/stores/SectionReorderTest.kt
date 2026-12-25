package com.yehleh.aislesense.feature.stores

import org.junit.Assert.assertEquals
import org.junit.Test

class SectionReorderTest {

    @Test fun `moves an item forward and backward`() {
        val list = listOf("Produce", "Deli", "Dairy", "Frozen")
        assertEquals(listOf("Produce", "Dairy", "Frozen", "Deli"), list.moved(1, 3))
        assertEquals(listOf("Frozen", "Produce", "Deli", "Dairy"), list.moved(3, 0))
    }

    @Test fun `no-op when indices match or are out of bounds`() {
        val list = listOf("Produce", "Deli")
        assertEquals(list, list.moved(0, 0))
        assertEquals(list, list.moved(-1, 1))
        assertEquals(list, list.moved(0, 5))
    }
}
