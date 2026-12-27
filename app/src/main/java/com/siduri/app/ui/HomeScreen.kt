package com.siduri.app.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.AutoStories
import androidx.compose.material.icons.filled.Bedtime
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.NightsStay
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material.icons.filled.WbTwilight
import androidx.compose.material.icons.outlined.Restaurant
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.siduri.app.data.AppSettings
import com.siduri.app.prayer.DayModel
import com.siduri.app.prayer.Prayer
import com.siduri.app.prayer.orderedPrayers
import com.siduri.app.zmanim.ZmanKey
import com.siduri.app.zmanim.ZmanimCalc
import kotlinx.coroutines.delay
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

fun prayerIcon(p: Prayer): ImageVector = when {
    p.id == "svc:shacharit" -> Icons.Filled.WbSunny
    p.id == "svc:mincha" -> Icons.Filled.WbTwilight
    p.id == "svc:maariv" -> Icons.Filled.NightsStay
    p.id == "svc:omer" -> Icons.Filled.AutoAwesome
    p.id == "svc:slichot" -> Icons.Filled.Bedtime
    p.isCustom -> Icons.Filled.Edit
    p.isTehillim -> Icons.Filled.AutoStories
    p.id == "extra:hadlakat_ner_chanukah" -> Icons.Filled.LocalFireDepartment
    p.group == "ברכות הנהנין" -> Icons.Outlined.Restaurant
    else -> Icons.AutoMirrored.Filled.MenuBook
}

@Composable
fun HomeScreen(
    settings: AppSettings,
    onOpen: (Prayer) -> Unit,
    onSettings: () -> Unit,
    onZmanim: () -> Unit,
) {
    var now by remember { mutableStateOf(Date()) }
    LaunchedEffect(Unit) { while (true) { delay(30_000); now = Date() } }
    val day = remember(settings, now.time / 60_000) { DayModel.compute(settings, now) }
    val prayers = remember(day, settings) { orderedPrayers(settings, day) }
    val next = remember(day, now.time / 60_000) { nextZman(day, now) }
    val special = remember(day, settings.specialToday, settings.nusach, settings.levanaFrom) {
        if (settings.specialToday) com.siduri.app.prayer.SpecialToday.lines(settings, day, now).joinToString(" · ") else ""
    }

    ScreenScaffold(
        title = day.hebrewDate,
        onBack = null,
        actions = {
            IconButton(onClick = onZmanim) { Icon(Icons.Filled.Schedule, contentDescription = "זמני היום") }
            IconButton(onClick = onSettings) { Icon(Icons.Filled.Settings, contentDescription = "הגדרות") }
        },
        top = {
            val sub = listOfNotNull(day.dayInfo.takeIf { it.isNotBlank() }, next).joinToString(" · ")
            if (sub.isNotBlank() || special.isNotBlank()) {
                Surface(color = MaterialTheme.colorScheme.surfaceContainer, modifier = Modifier.fillMaxWidth()) {
                    androidx.compose.foundation.layout.Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 6.dp)) {
                        if (sub.isNotBlank()) Text(sub, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2, overflow = TextOverflow.Ellipsis)
                        if (special.isNotBlank()) Text(special, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary, maxLines = 3, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        },
    ) {
        if (prayers.isEmpty()) {
            item { RestDayCard(day) }
            return@ScreenScaffold
        }
        item(key = "now") { CurrentCard(prayers.first(), onOpen) }
        // the rest, in cards per group (consecutive items of the same group share a card)
        val rest = prayers.drop(1)
        var start = 0
        while (start < rest.size) {
            var end = start
            while (end + 1 < rest.size && rest[end + 1].group == rest[start].group) end++
            val chunk = rest.subList(start, end + 1)
            group(chunk.first().group, key = "g$start") {
                chunk.forEachIndexed { i, p ->
                    if (i > 0) Divider()
                    PrayerRow(p, onOpen)
                }
            }
            start = end + 1
        }
    }
}

@Composable
private fun CurrentCard(p: Prayer, onOpen: (Prayer) -> Unit) {
    Surface(
        color = MaterialTheme.colorScheme.primaryContainer,
        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        shape = RoundedCornerShape(20.dp),
        tonalElevation = 2.dp,
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp).clickable { onOpen(p) },
    ) {
        Row(Modifier.padding(horizontal = 16.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Surface(shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary) {
                Icon(prayerIcon(p), null, modifier = Modifier.padding(10.dp).size(26.dp))
            }
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text("עכשיו", style = MaterialTheme.typography.labelMedium)
                Text(p.title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            }
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, null)
        }
    }
}

@Composable
private fun RestDayCard(day: DayModel) {
    Surface(color = MaterialTheme.colorScheme.surfaceContainer, shape = RoundedCornerShape(20.dp), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(if (day.dayDate.dayOfWeek == java.time.DayOfWeek.SATURDAY) "שבת שלום" else "חג שמח",
                style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Text("בשבת ויום טוב האפליקציה אינה מציגה תפילות.", style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 8.dp))
        }
    }
}

@Composable
private fun PrayerRow(p: Prayer, onOpen: (Prayer) -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 46.dp).clickable { onOpen(p) }.padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(prayerIcon(p), null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(12.dp))
        Text(p.title, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

private fun nextZman(day: DayModel, now: Date): String? {
    val keys = setOf(
        ZmanKey.ALOS, ZmanKey.SUNRISE, ZmanKey.SOF_SHMA_GRA, ZmanKey.SOF_TFILA_GRA, ZmanKey.CHATZOS,
        ZmanKey.MINCHA_GEDOLA, ZmanKey.PLAG, ZmanKey.CANDLES, ZmanKey.SUNSET, ZmanKey.TZEIT,
    )
    val list = ZmanimCalc.zmanim(day.civilToday, day.place) + ZmanimCalc.zmanim(day.civilToday.plusDays(1), day.place)
    val z = list.filter { it.key in keys && it.time.after(now) }.minByOrNull { it.time } ?: return null
    val f = SimpleDateFormat("HH:mm", Locale.US).apply { timeZone = TimeZone.getTimeZone(day.place.tz) }
    return "${z.key.label} ${f.format(z.time)}"
}
