// Above the library's books: the update bar, "Adding book…", the filter chips
// (All, Reading, Finished, then the collections) and the "Continue reading" card.
package com.aydinnasibli.folia.library

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aydinnasibli.folia.core.library.BookCollection
import com.aydinnasibli.folia.core.library.BookEntry
import com.aydinnasibli.folia.core.library.Filter
import com.aydinnasibli.folia.platform.Haptics
import com.aydinnasibli.folia.platform.OpenWith
import com.aydinnasibli.folia.ui.AppColors
import com.aydinnasibli.folia.ui.Haptic
import com.aydinnasibli.folia.ui.Icon
import com.aydinnasibli.folia.ui.UpdateBanner
import com.aydinnasibli.folia.ui.tap

private data class Chip(val key: String, val label: String, val f: Filter, val onLong: (() -> Unit)? = null)

@Composable
fun LibraryHeader(
    c: AppColors,
    /** How wide the update bar and the "Continue reading" card may be. */
    topWidth: Dp,
    filter: Filter,
    onFilter: (Filter) -> Unit,
    collections: List<BookCollection>,
    onCollectionMenu: (String, String) -> Unit,
    /** The last book opened that isn't finished, if it's shown. */
    current: BookEntry?,
    /** "All books" under the card: it and books below it are both shown. */
    section: Boolean,
) {
    val view = LocalView.current
    val chips = listOf(
        Chip("all", "All", Filter.All),
        Chip("reading", "Reading", Filter.Reading),
        Chip("finished", "Finished", Filter.Finished),
    ) + collections.map { col ->
        Chip(col.id, col.name, Filter.InCollection(col.id)) {
            Haptics.select(view)
            onCollectionMenu(col.id, col.name)
        }
    }
    Column(Modifier.fillMaxWidth()) {
        UpdateBanner(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 10.dp).widthIn(max = topWidth))
        if (OpenWith.adding > 0) {
            Row(Modifier.padding(start = GAP, end = GAP, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                CircularProgressIndicator(Modifier.size(20.dp), color = c.secondary, strokeWidth = 2.dp)
                Text("Adding book…", color = c.secondary, fontSize = 14.sp)
            }
        }
        // 44-point tall touch targets around chips drawn 34 high.
        Row(
            Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = GAP).padding(bottom = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            for (ch in chips) {
                val on = ch.f == filter
                Box(
                    Modifier
                        .tap({ onFilter(ch.f) }, haptic = Haptic.SELECT, onLongClick = ch.onLong)
                        .semantics { selected = on }
                        .padding(top = 4.dp, bottom = 6.dp),
                ) {
                    Box(
                        Modifier.defaultMinSize(minHeight = 34.dp).background(if (on) c.text else c.chip, RoundedCornerShape(17.dp)).padding(horizontal = 14.dp, vertical = 6.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(ch.label, color = if (on) c.bg else c.text, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
            Box(Modifier.tap({ newCollection() }, label = "New collection").padding(top = 4.dp, bottom = 6.dp)) {
                Box(Modifier.size(width = 46.dp, height = 34.dp).background(c.chip, RoundedCornerShape(17.dp)), contentAlignment = Alignment.Center) {
                    Icon("add", 18.dp, c.text)
                }
            }
        }
        Box(Modifier.padding(top = 4.dp)) {
            if (current != null) ContinueCard(current, c, topWidth)
        }
        if (section) {
            Text("All books", color = c.text, fontSize = 20.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = GAP, end = GAP, top = 18.dp, bottom = 2.dp))
        }
    }
}
