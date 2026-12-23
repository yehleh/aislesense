package com.yehleh.aislesense.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.yehleh.aislesense.data.db.entities.Store
import com.yehleh.aislesense.data.price.PackageSize
import com.yehleh.aislesense.data.price.PriceParser
import com.yehleh.aislesense.data.price.RelativeTime
import com.yehleh.aislesense.data.price.UnitPrice
import com.yehleh.aislesense.data.repo.ListGrouper
import com.yehleh.aislesense.data.repo.StorePrice

/** The cheapest known price for an item, naming the store when there is more than one. */
@Composable
fun BestPriceLine(stores: List<Store>, prices: Map<Long, StorePrice>, modifier: Modifier = Modifier) {
    val best = ListGrouper.cheapestStore(stores, prices) ?: return
    val (store, price) = best
    PriceText(priceText(price, store.takeIf { stores.size > 1 }?.name), modifier)
}

/** The known price at one particular store. */
@Composable
fun StorePriceLine(price: StorePrice, modifier: Modifier = Modifier) {
    PriceText(priceText(price, null), modifier)
}

@Composable
private fun PriceText(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier,
    )
}

private fun priceText(price: StorePrice, storeName: String?): String = buildString {
    append(PriceParser.format(price.cents))
    price.size?.let { size ->
        append(" / ${size.format()}")
        // Only show the computed unit price when it differs from the sticker price itself.
        if (size.baseAmount != size.unit.perUnit.toBase) append(" (${UnitPrice.format(price.cents, size)})")
    }
    if (storeName != null) append(" at $storeName")
    price.updatedAt?.let { append(" · ${RelativeTime.format(it)}") }
}

/** A price field and the size it buys ("12 oz", "lb", "dozen") for one store. */
@Composable
fun StorePriceFields(
    store: Store,
    price: String,
    size: String,
    onPriceChange: (String) -> Unit,
    onSizeChange: (String) -> Unit,
    isError: Boolean,
    modifier: Modifier = Modifier,
) {
    val preview = remember(price, size) {
        val cents = PriceParser.parseToCents(price)
        val parsed = PackageSize.parse(size)
        if (cents != null && parsed != null) UnitPrice.format(cents, parsed) else null
    }
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                StoreDot(store)
                Text(store.name, style = MaterialTheme.typography.labelLarge)
            }
            if (preview != null) {
                Text(
                    preview,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = price,
                onValueChange = onPriceChange,
                label = { Text("Price") },
                placeholder = { Text("3.49") },
                singleLine = true,
                isError = isError && price.isNotBlank() && PriceParser.parseToCents(price) == null,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                modifier = Modifier.weight(1f),
            )
            OutlinedTextField(
                value = size,
                onValueChange = onSizeChange,
                label = { Text("Per") },
                placeholder = { Text("12 oz") },
                singleLine = true,
                isError = isError && size.isNotBlank() && PackageSize.parse(size) == null,
                modifier = Modifier.weight(1f),
            )
        }
    }
}
