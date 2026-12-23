package com.yehleh.aislesense.data.price

import java.math.BigDecimal
import java.text.NumberFormat
import java.util.Locale

enum class Dimension { WEIGHT, VOLUME, COUNT }

/**
 * Units a price can be quoted per. [toBase] converts one of this unit into the dimension's base
 * (grams, millilitres or single items) so sizes in different units can be compared. [perUnit] is
 * the unit a unit price is shown in, so tiny units like grams read as a per-kg price.
 */
enum class SizeUnit(val label: String, val dimension: Dimension, val toBase: Double, private val per: String? = null) {
    OZ("oz", Dimension.WEIGHT, 28.349523125),
    LB("lb", Dimension.WEIGHT, 453.59237),
    G("g", Dimension.WEIGHT, 1.0, "KG"),
    KG("kg", Dimension.WEIGHT, 1000.0),
    FL_OZ("fl oz", Dimension.VOLUME, 29.5735295625),
    PT("pt", Dimension.VOLUME, 473.176473),
    QT("qt", Dimension.VOLUME, 946.352946),
    GAL("gal", Dimension.VOLUME, 3785.411784),
    ML("ml", Dimension.VOLUME, 1.0, "L"),
    L("L", Dimension.VOLUME, 1000.0),
    EACH("ea", Dimension.COUNT, 1.0),
    DOZEN("dozen", Dimension.COUNT, 12.0, "EACH"),
    PACK("pack", Dimension.COUNT, 1.0, "EACH"),
    ;

    val perUnit: SizeUnit get() = per?.let { valueOf(it) } ?: this
}

/** What a price buys, e.g. 12 oz, 1 lb, a dozen or a 6 pack. */
data class PackageSize(val amount: Double, val unit: SizeUnit) {
    val baseAmount: Double get() = amount * unit.toBase

    fun format(): String {
        val n = BigDecimal.valueOf(amount).stripTrailingZeros().toPlainString()
        return when {
            unit == SizeUnit.PACK -> "$n pack"
            amount == 1.0 -> unit.label
            else -> "$n ${unit.label}"
        }
    }

    companion object {
        private val PATTERN = Regex("""^(\d+(?:\.\d+)?|\.\d+)?\s*-?\s*([a-z. ]*)$""")
        private val PACK_OF = Regex("""^(?:pack|packs|pk)\s+of\s+(\d+(?:\.\d+)?)$""")

        private val ALIASES: Map<String, SizeUnit> = buildMap {
            listOf("oz", "ounce", "ounces").forEach { put(it, SizeUnit.OZ) }
            listOf("lb", "lbs", "pound", "pounds").forEach { put(it, SizeUnit.LB) }
            listOf("g", "gr", "gram", "grams").forEach { put(it, SizeUnit.G) }
            listOf("kg", "kgs", "kilo", "kilos", "kilogram", "kilograms").forEach { put(it, SizeUnit.KG) }
            listOf("floz", "fl oz", "fluid oz", "fluid ounce", "fluid ounces").forEach { put(it, SizeUnit.FL_OZ) }
            listOf("pt", "pint", "pints").forEach { put(it, SizeUnit.PT) }
            listOf("qt", "quart", "quarts").forEach { put(it, SizeUnit.QT) }
            listOf("gal", "gallon", "gallons").forEach { put(it, SizeUnit.GAL) }
            listOf("ml", "milliliter", "milliliters", "millilitre", "millilitres").forEach { put(it, SizeUnit.ML) }
            listOf("l", "liter", "liters", "litre", "litres").forEach { put(it, SizeUnit.L) }
            listOf("", "ea", "each", "ct", "count", "pc", "pcs", "piece", "pieces", "unit", "units", "item", "items")
                .forEach { put(it, SizeUnit.EACH) }
            listOf("dz", "doz", "dozen").forEach { put(it, SizeUnit.DOZEN) }
            listOf("pk", "pack", "packs").forEach { put(it, SizeUnit.PACK) }
        }

        /**
         * Parses what users type for "per", e.g. "12 oz", "1.5lb", "lb", "dozen", "6 pack" or
         * "each". A missing amount means 1. Returns null for blank or unrecognised text.
         */
        fun parse(text: String): PackageSize? {
            val cleaned = text.trim().lowercase().removePrefix("per ").removePrefix("/").trim()
                .replace(Regex("\\s+"), " ")
            if (cleaned.isEmpty()) return null
            PACK_OF.matchEntire(cleaned)?.let { m ->
                val count = m.groupValues[1].toDoubleOrNull()?.takeIf { it > 0.0 } ?: return null
                return PackageSize(count, SizeUnit.PACK)
            }
            val match = PATTERN.matchEntire(cleaned) ?: return null
            val amount = match.groupValues[1].takeIf { it.isNotEmpty() }?.toDoubleOrNull() ?: 1.0
            val unitText = match.groupValues[2].trim().trimEnd('.').replace(".", "")
            val unit = ALIASES[unitText] ?: return null
            if (amount <= 0.0) return null
            // A bare number with no unit ("6") reads as a count.
            return PackageSize(amount, unit)
        }
    }
}

object UnitPrice {
    /** Price in cents for one base unit (gram, millilitre or item). */
    fun perBase(cents: Long, size: PackageSize): Double = cents / size.baseAmount

    /** Price in cents for one of [size]'s display unit, e.g. per oz for "12 oz". */
    fun perDisplayUnit(cents: Long, size: PackageSize): Double = perBase(cents, size) * size.unit.perUnit.toBase

    /** e.g. "$0.29/oz". Shows a third decimal for prices under a dime so small differences survive. */
    fun format(cents: Long, size: PackageSize, locale: Locale = Locale.getDefault()): String {
        val dollars = perDisplayUnit(cents, size) / 100.0
        val fmt = NumberFormat.getCurrencyInstance(locale).apply {
            val digits = if (dollars > 0.0 && dollars < 0.10) 3 else 2
            minimumFractionDigits = digits
            maximumFractionDigits = digits
        }
        return "${fmt.format(dollars)}/${size.unit.perUnit.label}"
    }
}
