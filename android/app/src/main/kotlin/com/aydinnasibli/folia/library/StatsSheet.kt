package com.aydinnasibli.folia.library

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aydinnasibli.folia.FoliaApp
import com.aydinnasibli.folia.core.library.isFinished
import com.aydinnasibli.folia.core.reader.formatMinutes
import com.aydinnasibli.folia.ui.Sheet
import com.aydinnasibli.folia.ui.SheetColors
import com.aydinnasibli.folia.ui.appColors
import com.aydinnasibli.folia.ui.measure
import com.aydinnasibli.folia.ui.rememberStore
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.roundToInt

/** Average characters per word, to show speed as words per minute. */
private const val CHARS_PER_WORD = 6

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StatsSheet(visible: Boolean, onClose: () -> Unit) {
    val c = appColors()
    val lib = FoliaApp.get().lib
    val stats = rememberStore(lib.stats) { lib.stats.get() }
    val books = rememberStore(lib.library) { lib.books() }
    val today = LocalDate.now(ZoneId.systemDefault())
    val narrow = DateTimeFormatter.ofPattern("EEEEE", LocalConfiguration.current.locales[0])
    val days = (0 until 7).map { i ->
        val d = today.minusDays((6 - i).toLong())
        narrow.format(d) to (stats.days[d.toString()] ?: 0.0)
    }
    val maxDay = maxOf(days.maxOf { it.second }, 1.0)
    val totalMs = stats.books.values.sumOf { it.ms }
    val weekMs = days.sumOf { it.second }
    val todayMs = days[6].second
    val speed = lib.stats.readingSpeed()
    val wpm = (speed.cpm / CHARS_PER_WORD).roundToInt()
    val finished = books.count(::isFinished)
    fun time(ms: Double) = if (ms > 0) formatMinutes(ms / 60_000) else "—"

    Sheet(visible, onClose, SheetColors(c.elevated, c.text, c.border), title = "Reading stats", scroll = true) {
        val tiles = listOf(
            "Today" to time(todayMs),
            "Last 7 days" to time(weekMs),
            "All time" to time(totalMs),
            (if (speed.measured) "Words / minute" else "Words / minute (est.)") to wpm.toString(),
            "Books finished" to finished.toString(),
            "In library" to books.size.toString(),
        )
        FlowRow(Modifier.padding(horizontal = 14.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp), maxItemsInEachRow = 3) {
            for ((label, value) in tiles) {
                Column(Modifier.weight(1f).background(c.card, RoundedCornerShape(14.dp)).padding(12.dp)) {
                    Text(value, color = c.text, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                    Text(label, color = c.secondary, fontSize = 12.sp, modifier = Modifier.padding(top = 4.dp))
                }
            }
        }
        Row(Modifier.fillMaxWidth().height(150.dp).padding(start = 24.dp, end = 24.dp, top = 22.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            days.forEachIndexed { i, (label, ms) ->
                Column(Modifier.weight(1f).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(Modifier.weight(1f).width(14.dp).clip(RoundedCornerShape(7.dp)).background(c.chip), contentAlignment = Alignment.BottomCenter) {
                        val f = ((ms / maxDay) * 100).roundToInt() / 100f
                        if (f > 0) Box(Modifier.fillMaxWidth().fillMaxHeight(f).clip(RoundedCornerShape(7.dp)).background(if (i == 6) c.accent else c.secondary))
                    }
                    Text(label, color = c.secondary, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp))
                }
            }
        }
        Text(
            "Time counts while a book is open in front of you: breaks, other apps and flipping quickly through pages don’t count. Speed comes from pages read at a normal pace, and makes the “time left” estimates fit you.",
            color = c.secondary,
            fontSize = 12.sp,
            lineHeight = 17.sp,
            modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 16.dp).widthIn(max = measure(12f)),
        )
    }
}
