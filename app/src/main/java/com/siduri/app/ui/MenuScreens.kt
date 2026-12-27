package com.siduri.app.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.siduri.app.data.AppSettings
import com.siduri.app.data.CustomPrayer
import com.siduri.app.data.SettingsRepo
import com.siduri.app.prayer.Prayer
import com.siduri.app.prayer.allPrayers
import com.siduri.app.widget.Widgets
import kotlinx.coroutines.launch

/** Order and visibility of the prayers in the main menu. Up/down buttons work with a D-pad too. */
@Composable
fun HomeOrderScreen(settings: AppSettings, repo: SettingsRepo, onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    val all = com.siduri.app.prayer.homePrayers(settings)
    // current order: saved order first, then anything new in the default order
    val order: List<Prayer> = run {
        val rank = settings.homeOrder.withIndex().associate { (i, id) -> id to i }
        all.withIndex().sortedWith(compareBy({ rank[it.value.id] ?: Int.MAX_VALUE }, { it.index })).map { it.value }
    }
    fun save(block: (AppSettings) -> AppSettings) = scope.launch { repo.update(block) }
    fun move(i: Int, d: Int) {
        val j = i + d
        if (j !in order.indices) return
        val ids = order.map { it.id }.toMutableList()
        ids[i] = ids[j].also { ids[j] = ids[i] }
        save { it.copy(homeOrder = ids) }
    }

    ScreenScaffold(
        title = "סדר התפריט הראשי",
        onBack = onBack,
        actions = {
            IconButton(onClick = { save { it.copy(homeOrder = emptyList(), homeHidden = emptySet()) } }) {
                Icon(Icons.Filled.Restore, contentDescription = "חזרה לסדר האוטומטי")
            }
        },
    ) {
        group(null, key = "opts") {
            SwitchRow("התפילה הנוכחית תמיד ראשונה", settings.currentFirst, sub = "לפי זמני היום") { v ->
                save { it.copy(currentFirst = v) }
            }
        }
        group("סדר והצגה", key = "order") {
            order.forEachIndexed { i, p ->
                if (i > 0) Divider()
                val hidden = p.id in settings.homeHidden
                Row(Modifier.fillMaxWidth().heightIn(min = 44.dp).padding(start = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(prayerIcon(p), null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(p.title, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis,
                        color = if (hidden) MaterialTheme.colorScheme.outline else MaterialTheme.colorScheme.onSurface)
                    IconButton(onClick = {
                        save { s -> s.copy(homeHidden = if (hidden) s.homeHidden - p.id else s.homeHidden + p.id, homeOrder = order.map { it.id }) }
                    }) { Icon(if (hidden) Icons.Filled.VisibilityOff else Icons.Filled.Visibility, contentDescription = if (hidden) "הצגה" else "הסתרה") }
                    IconButton(onClick = { move(i, -1) }, enabled = i > 0) { Icon(Icons.Filled.KeyboardArrowUp, "למעלה") }
                    IconButton(onClick = { move(i, 1) }, enabled = i < order.lastIndex) { Icon(Icons.Filled.KeyboardArrowDown, "למטה") }
                }
            }
        }
    }
}

/** The user's own prayers: listed in the main menu and opened in the reader like any other. */
@Composable
fun CustomPrayersScreen(settings: AppSettings, repo: SettingsRepo, onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    val context = androidx.compose.ui.platform.LocalContext.current
    var editing by remember { mutableStateOf<CustomPrayer?>(null) }
    fun save(block: (List<CustomPrayer>) -> List<CustomPrayer>) = scope.launch {
        repo.update { it.copy(customPrayers = block(it.customPrayers)) }
        Widgets.updateAll(context)
    }

    ScreenScaffold(
        title = "תפילות אישיות",
        onBack = onBack,
        actions = {
            IconButton(onClick = { editing = CustomPrayer("c" + System.currentTimeMillis(), "", "") }) {
                Icon(Icons.Filled.Add, contentDescription = "תפילה חדשה")
            }
        },
    ) {
        if (settings.customPrayers.isEmpty()) {
            item {
                Text(
                    "אין עדיין תפילות אישיות. לחצו על + כדי להוסיף תפילה משלכם; היא תופיע בתפריט הראשי.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(16.dp),
                )
            }
        } else {
            group(null, key = "list") {
                settings.customPrayers.forEachIndexed { i, c ->
                    if (i > 0) Divider()
                    LinkRow(c.title.ifBlank { "ללא שם" }, c.text.lineSequence().firstOrNull { it.isNotBlank() }?.take(40)) { editing = c }
                }
            }
        }
    }

    editing?.let { c ->
        val isNew = settings.customPrayers.none { it.id == c.id }
        CustomPrayerDialog(
            initial = c,
            isNew = isNew,
            onDismiss = { editing = null },
            onDelete = { save { l -> l.filterNot { it.id == c.id } }; editing = null },
            onSave = { n ->
                save { l -> if (l.any { it.id == n.id }) l.map { if (it.id == n.id) n else it } else l + n }
                editing = null
            },
        )
    }
}

@Composable
private fun CustomPrayerDialog(
    initial: CustomPrayer,
    isNew: Boolean,
    onDismiss: () -> Unit,
    onDelete: () -> Unit,
    onSave: (CustomPrayer) -> Unit,
) {
    var title by remember { mutableStateOf(initial.title) }
    var text by remember { mutableStateOf(initial.text) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isNew) "תפילה חדשה" else "עריכת תפילה") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()).imePadding()) {
                OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("שם התפילה") },
                    singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = text, onValueChange = { text = it }, label = { Text("נוסח התפילה") },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 160.dp).padding(top = 8.dp))
                Text(
                    "שורה שמתחילה ב-# היא כותרת (לניווט), שורה שמתחילה ב-> היא הנחיה, ושורה ריקה פותחת פסקה חדשה.",
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 6.dp),
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(initial.copy(title = title.trim(), text = text)) }, enabled = title.isNotBlank() || text.isNotBlank()) {
                Text("שמירה")
            }
        },
        dismissButton = {
            Row {
                if (!isNew) IconButton(onClick = onDelete) { Icon(Icons.Filled.Delete, contentDescription = "מחיקה") }
                TextButton(onClick = onDismiss) { Text("ביטול") }
            }
        },
    )
}
