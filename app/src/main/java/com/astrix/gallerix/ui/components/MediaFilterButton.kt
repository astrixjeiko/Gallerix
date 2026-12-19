package com.astrix.gallerix.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.FilterList
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.astrix.gallerix.data.DateFilter
import com.astrix.gallerix.data.GalleryItem
import com.astrix.gallerix.data.MediaFilter
import com.astrix.gallerix.ui.theme.gallerix
import java.time.Instant
import java.time.YearMonth
import java.time.ZoneId

/**
 * The round filter button of Recent, the Albums tab and every folder. Tap it and a sheet opens with two parts:
 * what to show (All, Photos, Videos, GIFs) and WHEN it was taken (Any time, Today, Last 7 days, Last 30 days,
 * a year, or one month). While anything is filtered the button is sunken and bright.
 *
 * [scope] is what the screen is about to filter (the library, or one folder). It is only used to list the years
 * and months that really have pictures, and to show how many each choice would give.
 * The old two-argument call still compiles: it shows the type choices only.
 */
@Composable
fun MediaFilterButton(
    filter: MediaFilter,
    onPick: (MediaFilter) -> Unit,
    dateFilter: DateFilter? = null,
    onPickDate: (DateFilter) -> Unit = {},
    scope: List<GalleryItem> = emptyList()
) {
    var open by remember { mutableStateOf(false) }
    val x = MaterialTheme.gallerix
    val active = filter != MediaFilter.ALL || (dateFilter?.isOn == true)
    Box(
        Modifier
            .size(38.dp)
            .then(if (active) Modifier.neuInset(999.dp) else Modifier.neuRaised(999.dp, NeuDepth.Button))
            .clip(CircleShape)
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { open = true },
        contentAlignment = Alignment.Center
    ) {
        Icon(
            Icons.Outlined.FilterList, contentDescription = "Filter",
            tint = if (active) x.accent else MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.size(18.dp)
        )
    }
    if (open) {
        FilterSheet(
            filter = filter, onPick = onPick,
            dateFilter = dateFilter, onPickDate = onPickDate,
            scope = scope, onDone = { open = false }
        )
    }
}

@Composable
private fun FilterSheet(
    filter: MediaFilter,
    onPick: (MediaFilter) -> Unit,
    dateFilter: DateFilter?,
    onPickDate: (DateFilter) -> Unit,
    scope: List<GalleryItem>,
    onDone: () -> Unit
) {
    val x = MaterialTheme.gallerix
    val date = dateFilter ?: DateFilter.ANY
    // Counts follow the chosen type, so "Videos" + "March" shows how many videos March has
    val typed = remember(scope, filter) { if (filter == MediaFilter.ALL) scope else scope.filter { filter.accepts(it) } }
    val zone = remember { ZoneId.systemDefault() }
    val months = remember(typed) {
        typed.groupingBy { YearMonth.from(Instant.ofEpochMilli(it.dateCreated).atZone(zone)) }
            .eachCount().toList().sortedByDescending { it.first }
    }
    val years = remember(months) {
        months.groupBy({ it.first.year }, { it.second }).map { (y, counts) -> y to counts.sum() }
    }
    val presetCounts = remember(typed) {
        DateFilter.PRESETS.associateWith { k -> val f = DateFilter(k); typed.count { f.accepts(it) } }
    }

    NeuDialogFrame(onDismissRequest = onDone) {
        Text("Filter", fontSize = 20.sp, lineHeight = 26.sp, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(14.dp))
        SegmentedControl(
            options = MediaFilter.entries.map { it.name to it.label },
            selected = filter.name,
            onSelect = { name -> MediaFilter.entries.firstOrNull { it.name == name }?.let(onPick) }
        )
        if (dateFilter != null) {
            Text(
                "DATE TAKEN", fontSize = 11.sp, lineHeight = 14.sp, fontWeight = FontWeight.SemiBold,
                letterSpacing = 1.2.sp, color = x.textTertiary,
                modifier = Modifier.padding(start = 6.dp, top = 18.dp, bottom = 2.dp)
            )
            Column(Modifier.weight(1f, fill = false).heightIn(max = 300.dp).verticalScroll(rememberScrollState())) {
                FilterRow("Any time", typed.size, !date.isOn) { onPickDate(DateFilter.ANY) }
                DateFilter.PRESETS.forEach { k ->
                    FilterRow(DateFilter(k).label, presetCounts[k] ?: 0, date.key == k) { onPickDate(DateFilter(k)) }
                }
                if (years.isNotEmpty()) {
                    SheetLabel("BY YEAR")
                    years.forEach { (y, n) -> FilterRow("$y", n, date.key == "y:$y") { onPickDate(DateFilter.year(y)) } }
                }
                if (months.isNotEmpty()) {
                    SheetLabel("BY MONTH")
                    months.forEach { (m, n) ->
                        FilterRow(DateFilter.monthName(m), n, date.key == "m:$m") { onPickDate(DateFilter.month(m)) }
                    }
                }
            }
        }
        Row(
            Modifier.fillMaxWidth().padding(top = 18.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (filter != MediaFilter.ALL || date.isOn) {
                DialogTextButton(onClick = {
                    onPick(MediaFilter.ALL)
                    if (dateFilter != null) onPickDate(DateFilter.ANY)
                }) { Text("Clear all") }
            }
            DialogButton(onClick = onDone) { Text("Done") }
        }
    }
}

@Composable
private fun SheetLabel(text: String) {
    Text(
        text, fontSize = 11.sp, lineHeight = 14.sp, fontWeight = FontWeight.SemiBold,
        letterSpacing = 1.2.sp, color = MaterialTheme.gallerix.textTertiary,
        modifier = Modifier.padding(start = 6.dp, top = 14.dp, bottom = 4.dp)
    )
}

/** A choice: radio, name, and how many pictures it would show. */
@Composable
private fun FilterRow(label: String, count: Int, selected: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClick)
            .padding(vertical = 11.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        NeuRadio(selected = selected, onClick = onClick)
        Spacer(Modifier.width(14.dp))
        Text(label, fontSize = 15.sp, lineHeight = 20.sp, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
        Text("$count", fontSize = 12.sp, lineHeight = 16.sp, color = MaterialTheme.gallerix.textTertiary)
    }
}