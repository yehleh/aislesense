package com.yehleh.aislesense.data

import com.yehleh.aislesense.data.price.PackageSize
import com.yehleh.aislesense.data.price.SizeUnit
import com.yehleh.aislesense.data.price.UnitPrice
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.util.Locale

class PackageSizeTest {
    @Test fun `parses common sizes`() {
        assertEquals(PackageSize(12.0, SizeUnit.OZ), PackageSize.parse("12 oz"))
        assertEquals(PackageSize(1.5, SizeUnit.LB), PackageSize.parse("1.5lb"))
        assertEquals(PackageSize(1.0, SizeUnit.LB), PackageSize.parse("per lb"))
        assertEquals(PackageSize(1.0, SizeUnit.KG), PackageSize.parse("/kg"))
        assertEquals(PackageSize(64.0, SizeUnit.FL_OZ), PackageSize.parse("64 fl. oz."))
        assertEquals(PackageSize(1.0, SizeUnit.DOZEN), PackageSize.parse("Dozen"))
        assertEquals(PackageSize(6.0, SizeUnit.PACK), PackageSize.parse("6-pack"))
        assertEquals(PackageSize(6.0, SizeUnit.PACK), PackageSize.parse("pack of 6"))
        assertEquals(PackageSize(1.0, SizeUnit.EACH), PackageSize.parse("each"))
        assertEquals(PackageSize(1.0, SizeUnit.EACH), PackageSize.parse("per count"))
        assertEquals(PackageSize(24.0, SizeUnit.EACH), PackageSize.parse("24 ct"))
        assertEquals(PackageSize(6.0, SizeUnit.EACH), PackageSize.parse("6"))
    }

    @Test fun `rejects blank and unknown sizes`() {
        assertNull(PackageSize.parse(""))
        assertNull(PackageSize.parse("12 bananas"))
        assertNull(PackageSize.parse("0 oz"))
    }

    @Test fun `formats sizes back to editable text that parses again`() {
        listOf("12 oz", "lb", "dozen", "6 pack", "ea", "12 ea", "1.5 L").forEach { text ->
            val size = PackageSize.parse(text)!!
            assertEquals(size, PackageSize.parse(size.format()))
        }
        assertEquals("lb", PackageSize(1.0, SizeUnit.LB).format())
        assertEquals("ea", PackageSize(1.0, SizeUnit.EACH).format())
        assertEquals("6 pack", PackageSize(6.0, SizeUnit.PACK).format())
    }

    @Test fun `unit prices use a sensible display unit`() {
        assertEquals("$0.29/oz", UnitPrice.format(349, PackageSize(12.0, SizeUnit.OZ), Locale.US))
        assertEquals("$6.00/kg", UnitPrice.format(300, PackageSize(500.0, SizeUnit.G), Locale.US))
        assertEquals("$0.33/ea", UnitPrice.format(399, PackageSize(1.0, SizeUnit.DOZEN), Locale.US))
        assertEquals("$0.050/fl oz", UnitPrice.format(320, PackageSize(64.0, SizeUnit.FL_OZ), Locale.US))
    }

    @Test fun `sizes in different units of one dimension compare on a common base`() {
        val perLb = UnitPrice.perBase(400, PackageSize(1.0, SizeUnit.LB))
        val per16oz = UnitPrice.perBase(400, PackageSize(16.0, SizeUnit.OZ))
        assertEquals(perLb, per16oz, 1e-9)
    }
}
