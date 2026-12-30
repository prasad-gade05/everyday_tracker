package com.everydaytracker.app.ui.settings

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Unarchive
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavController
import com.everydaytracker.app.data.AppStore
import com.everydaytracker.app.data.PersonEntity
import com.everydaytracker.app.data.TagCategoryEntity
import com.everydaytracker.app.data.TagEntity
import com.everydaytracker.app.ui.common.ConfirmDialog
import com.everydaytracker.app.ui.common.EmptyState
import com.everydaytracker.app.ui.common.ScreenTopBar
import com.everydaytracker.app.ui.mood.MoodColors
import com.everydaytracker.app.ui.mood.TagEditDialog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.Normalizer

private val DIACRITICS_REGEX = Regex("\\p{Mn}+")

private fun accentInsensitiveContains(haystack: String, needle: String): Boolean {
    fun norm(s: String): String =
        Normalizer.normalize(s.lowercase(), Normalizer.Form.NFD).replace(DIACRITICS_REGEX, "")
    return norm(haystack).contains(norm(needle))
}

@Composable
fun TagsManagerScreen(nav: NavController) {
    val store = AppStore.get()
    val tags by store.tags.collectAsStateWithLifecycle()
    val categories by store.tagCategories.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var query by remember { mutableStateOf("") }
    var showCreate by remember { mutableStateOf(false) }
    var editingTag by remember { mutableStateOf<TagEntity?>(null) }
    var deletingTag by remember { mutableStateOf<TagEntity?>(null) }
    var renamingCategory by remember { mutableStateOf<TagCategoryEntity?>(null) }
    var deletingCategory by remember { mutableStateOf<TagCategoryEntity?>(null) }
    var showArchived by remember { mutableStateOf(false) }

    val activeCount = remember(tags) { tags.count { !it.isArchived } }
    val sortedCats = remember(categories) { categories.sortedBy { it.position } }
    val visibleTags = remember(tags, sortedCats, query) {
        val catById = sortedCats.associateBy { it.id }
        tags.filter { t ->
            query.isBlank() ||
                accentInsensitiveContains(t.title, query) ||
                catById[t.categoryId]?.let { accentInsensitiveContains(it.title, query) } == true
        }
    }

    Column(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp)) {
        ScreenTopBar("Tags", onBack = { nav.popBackStack() }) {
            Button(onClick = {
                if (activeCount >= 50) Toast.makeText(context, "Maximum 50 tags reached", Toast.LENGTH_SHORT).show()
                else showCreate = true
            }) { Icon(Icons.Filled.Add, null); Text(" Tag") }
        }
        Text("$activeCount / 50 tags", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        OutlinedTextField(value = query, onValueChange = { query = it }, label = { Text("Search tags or categories") }, singleLine = true, modifier = Modifier.fillMaxWidth().padding(top = 10.dp))

        // Categories
        Text("Categories", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 18.dp, bottom = 6.dp))
        Text("General is built in and can't be renamed or deleted. New categories aren't created in Pixy — reuse existing ones.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        sortedCats.forEachIndexed { idx, cat ->
            val isGeneral = cat.id == "general"
            Card(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
                Row(modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(cat.title, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                    if (!isGeneral) {
                        IconButton(onClick = { renamingCategory = cat }) { Icon(Icons.Filled.Edit, "Rename category") }
                        IconButton(onClick = { deletingCategory = cat }) { Icon(Icons.Filled.Delete, "Delete category", tint = MaterialTheme.colorScheme.error) }
                    } else {
                        Text("Built-in", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    IconButton(enabled = idx > 0, onClick = {
                        val prev = sortedCats[idx - 1]
                        scope.launch(Dispatchers.IO) { store.upsertCategory(cat.copy(position = prev.position)); store.upsertCategory(prev.copy(position = cat.position)) }
                    }) { Icon(Icons.Filled.KeyboardArrowUp, "Move up") }
                    IconButton(enabled = idx < sortedCats.lastIndex, onClick = {
                        val next = sortedCats[idx + 1]
                        scope.launch(Dispatchers.IO) { store.upsertCategory(cat.copy(position = next.position)); store.upsertCategory(next.copy(position = cat.position)) }
                    }) { Icon(Icons.Filled.KeyboardArrowDown, "Move down") }
                }
            }
        }

        // Tags grouped
        sortedCats.forEach { cat ->
            val inCat = visibleTags.filter { it.categoryId == cat.id && !it.isArchived }.sortedBy { it.position }
            if (inCat.isEmpty()) return@forEach
            Text(cat.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 16.dp, bottom = 6.dp))
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                inCat.forEachIndexed { idx, tag ->
                    TagManagerRow(
                        tag = tag,
                        canMoveUp = idx > 0,
                        canMoveDown = idx < inCat.lastIndex,
                        onEdit = { editingTag = tag },
                        onArchiveToggle = {
                            scope.launch(Dispatchers.IO) { store.upsertTag(tag.copy(isArchived = !tag.isArchived)) }
                        },
                        onDelete = { deletingTag = tag },
                        onMove = { dir ->
                            val target = inCat.getOrNull(idx + dir) ?: return@TagManagerRow
                            scope.launch(Dispatchers.IO) {
                                store.upsertTag(tag.copy(position = target.position))
                                store.upsertTag(target.copy(position = tag.position))
                            }
                        }
                    )
                }
            }
        }
        // Ungrouped (shouldn't happen, but show)
        val ungrouped = visibleTags.filter { t -> sortedCats.none { it.id == t.categoryId } && !t.isArchived }
        if (ungrouped.isNotEmpty()) {
            Text("Other", style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 16.dp, bottom = 6.dp))
            ungrouped.forEach { tag ->
                TagManagerRow(tag, false, false, onEdit = { editingTag = tag }, onArchiveToggle = {
                    scope.launch(Dispatchers.IO) { store.upsertTag(tag.copy(isArchived = !tag.isArchived)) }
                }, onDelete = { deletingTag = tag }, onMove = {})
            }
        }

        // Archived
        val archived = tags.filter { it.isArchived && (query.isBlank() || accentInsensitiveContains(it.title, query)) }
        if (archived.isNotEmpty()) {
            TextButton(onClick = { showArchived = !showArchived }) { Text(if (showArchived) "Hide archived (${archived.size})" else "Archived tags (${archived.size})") }
            if (showArchived) {
                archived.sortedBy { it.title.lowercase() }.forEach { tag ->
                    TagManagerRow(tag, false, false, onEdit = { editingTag = tag }, onArchiveToggle = {
                        scope.launch(Dispatchers.IO) { store.upsertTag(tag.copy(isArchived = false)) }
                    }, onDelete = { deletingTag = tag }, onMove = {})
                }
            }
        }
        if (tags.isEmpty()) EmptyState("No tags yet. Create your first tag.")
        Spacer(Modifier.height(20.dp))
    }

    if (showCreate || editingTag != null) {
        TagEditDialog(
            initial = editingTag,
            categories = categories,
            onDismiss = { showCreate = false; editingTag = null },
            onSave = { title, colorName, catId ->
                if (editingTag == null && activeCount >= 50) {
                    Toast.makeText(context, "Maximum 50 tags reached", Toast.LENGTH_SHORT).show()
                    showCreate = false
                    return@TagEditDialog
                }
                val ex = editingTag
                val tag = if (ex != null) ex.copy(title = title, color = colorName, categoryId = catId)
                else TagEntity(title = title, color = colorName, categoryId = catId, position = tags.size)
                scope.launch(Dispatchers.IO) { store.upsertTag(tag) }
                showCreate = false; editingTag = null
            }
        )
    }
    deletingTag?.let { tag ->
        ConfirmDialog(
            title = "Delete tag?",
            text = "\"${tag.title}\" will be removed from the picker and from all entries that use it.",
            confirmText = "Delete tag",
            onDismiss = { deletingTag = null },
            onConfirm = {
                scope.launch(Dispatchers.IO) {
                    store.deleteTag(tag.id)
                    withContext(Dispatchers.Main) { Toast.makeText(context, "Tag deleted", Toast.LENGTH_SHORT).show() }
                }
                deletingTag = null
            }
        )
    }
    renamingCategory?.let { cat ->
        var name by remember(cat.id) { mutableStateOf(cat.title) }
        AlertDialog(
            onDismissRequest = { renamingCategory = null },
            title = { Text("Rename category") },
            text = { OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Title") }, singleLine = true) },
            confirmButton = {
                Button(onClick = {
                    val n = name.trim()
                    if (n.isNotEmpty()) scope.launch(Dispatchers.IO) { store.upsertCategory(cat.copy(title = n)) }
                    renamingCategory = null
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { renamingCategory = null }) { Text("Cancel") } }
        )
    }
    deletingCategory?.let { cat ->
        ConfirmDialog(
            title = "Delete category?",
            text = "\"${cat.title}\" will be removed. Its tags move back to General.",
            confirmText = "Delete category",
            onDismiss = { deletingCategory = null },
            onConfirm = {
                scope.launch(Dispatchers.IO) { store.deleteCategory(cat.id) }
                deletingCategory = null
            }
        )
    }
}

@Composable
private fun TagManagerRow(
    tag: TagEntity,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onEdit: () -> Unit,
    onArchiveToggle: () -> Unit,
    onDelete: () -> Unit,
    onMove: (Int) -> Unit
) {
    Card(modifier = Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
        Row(modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(modifier = Modifier.size(14.dp).clip(CircleShape).background(MoodColors.tagColor(tag.color)))
            Text(" ${tag.title}", style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f).clickable(onClick = onEdit))
            if (tag.isArchived) Text("Archived  ", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            IconButton(enabled = canMoveUp, onClick = { onMove(-1) }) { Icon(Icons.Filled.KeyboardArrowUp, "Move up") }
            IconButton(enabled = canMoveDown, onClick = { onMove(1) }) { Icon(Icons.Filled.KeyboardArrowDown, "Move down") }
            IconButton(onClick = onEdit) { Icon(Icons.Filled.Edit, "Edit tag") }
            IconButton(onClick = onArchiveToggle) { Icon(if (tag.isArchived) Icons.Filled.Unarchive else Icons.Filled.Archive, if (tag.isArchived) "Unarchive" else "Archive") }
            IconButton(onClick = onDelete) { Icon(Icons.Filled.Delete, "Delete tag", tint = MaterialTheme.colorScheme.error) }
        }
    }
}

@Composable
fun PeopleManagerScreen(nav: NavController) {
    val store = AppStore.get()
    val people by store.people.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var query by remember { mutableStateOf("") }
    var showCreate by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<PersonEntity?>(null) }
    var deleting by remember { mutableStateOf<PersonEntity?>(null) }
    var showArchived by remember { mutableStateOf(false) }

    val active = remember(people) { people.filter { !it.isArchived }.sortedBy { it.position } }
    val activeCount = active.size

    Column(modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp)) {
        ScreenTopBar("People", onBack = { nav.popBackStack() }) {
            Button(onClick = {
                if (activeCount >= 50) Toast.makeText(context, "Maximum 50 people reached", Toast.LENGTH_SHORT).show()
                else showCreate = true
            }) { Icon(Icons.Filled.Add, null); Text(" Person") }
        }
        Text("$activeCount / 50 people", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        OutlinedTextField(value = query, onValueChange = { query = it }, label = { Text("Search people") }, singleLine = true, modifier = Modifier.fillMaxWidth().padding(top = 10.dp))
        val filtered = active.filter { query.isBlank() || accentInsensitiveContains(it.name, query) }
        if (filtered.isEmpty()) {
            EmptyState(if (people.isEmpty()) "No people yet. Add someone who plays a part in your days." else "No people match your search.")
        } else {
            filtered.forEachIndexed { idx, person ->
                val globalIdx = active.indexOf(person)
                PersonManagerRow(
                    person = person,
                    canMoveUp = globalIdx > 0,
                    canMoveDown = globalIdx < active.lastIndex,
                    onEdit = { editing = person },
                    onArchiveToggle = {
                        scope.launch(Dispatchers.IO) { store.upsertPerson(person.copy(isArchived = !person.isArchived)) }
                    },
                    onDelete = { deleting = person },
                    onMove = { dir ->
                        val target = active.getOrNull(globalIdx + dir) ?: return@PersonManagerRow
                        val a = active[globalIdx]
                        scope.launch(Dispatchers.IO) {
                            store.upsertPerson(a.copy(position = target.position))
                            store.upsertPerson(target.copy(position = a.position))
                        }
                    }
                )
            }
        }
        val archived = people.filter { it.isArchived && (query.isBlank() || accentInsensitiveContains(it.name, query)) }
        if (archived.isNotEmpty()) {
            TextButton(onClick = { showArchived = !showArchived }) { Text(if (showArchived) "Hide archived (${archived.size})" else "Archived people (${archived.size})") }
            if (showArchived) {
                archived.sortedBy { it.name.lowercase() }.forEach { person ->
                    PersonManagerRow(person, false, false, onEdit = { editing = person }, onArchiveToggle = {
                        scope.launch(Dispatchers.IO) { store.upsertPerson(person.copy(isArchived = false)) }
                    }, onDelete = { deleting = person }, onMove = {})
                }
            }
        }
        Spacer(Modifier.height(20.dp))
    }

    if (showCreate || editing != null) {
        PersonEditDialog(
            initial = editing,
            onDismiss = { showCreate = false; editing = null },
            onSave = { name, role ->
                if (editing == null && activeCount >= 50) {
                    Toast.makeText(context, "Maximum 50 people reached", Toast.LENGTH_SHORT).show(); showCreate = false; return@PersonEditDialog
                }
                val ex = editing
                val person = if (ex != null) ex.copy(name = name, role = role)
                else PersonEntity(name = name, role = role, createdAtMs = System.currentTimeMillis(), position = people.size)
                scope.launch(Dispatchers.IO) { store.upsertPerson(person) }
                showCreate = false; editing = null
            }
        )
    }
    deleting?.let { person ->
        ConfirmDialog(
            title = "Delete person?",
            text = "\"${person.name}\" will be removed from entries and deleted. This cannot be undone — archiving hides them without losing history.",
            confirmText = "Delete",
            onDismiss = { deleting = null },
            onConfirm = {
                scope.launch(Dispatchers.IO) {
                    store.deletePerson(person.id)
                    withContext(Dispatchers.Main) { Toast.makeText(context, "Person deleted", Toast.LENGTH_SHORT).show() }
                }
                deleting = null
            }
        )
    }
}

@Composable
private fun PersonManagerRow(
    person: PersonEntity,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onEdit: () -> Unit,
    onArchiveToggle: () -> Unit,
    onDelete: () -> Unit,
    onMove: (Int) -> Unit
) {
    Card(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp), colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)) {
        Row(modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(modifier = Modifier.size(40.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary), contentAlignment = Alignment.Center) {
                Text(person.name.take(1).uppercase(), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onPrimary)
            }
            Column(modifier = Modifier.weight(1f).padding(horizontal = 10.dp).clickable(onClick = onEdit)) {
                Text(person.name, style = MaterialTheme.typography.bodyLarge)
                Text(
                    (person.role?.replaceFirstChar { it.uppercase() } ?: "No role") + if (person.isArchived) " • Archived" else "",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            IconButton(enabled = canMoveUp, onClick = { onMove(-1) }) { Icon(Icons.Filled.KeyboardArrowUp, "Move up") }
            IconButton(enabled = canMoveDown, onClick = { onMove(1) }) { Icon(Icons.Filled.KeyboardArrowDown, "Move down") }
            IconButton(onClick = onEdit) { Icon(Icons.Filled.Edit, "Edit person") }
            IconButton(onClick = onArchiveToggle) { Icon(if (person.isArchived) Icons.Filled.Unarchive else Icons.Filled.Archive, if (person.isArchived) "Unarchive" else "Archive") }
            IconButton(onClick = onDelete) { Icon(Icons.Filled.Delete, "Delete person", tint = MaterialTheme.colorScheme.error) }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PersonEditDialog(
    initial: PersonEntity?,
    onDismiss: () -> Unit,
    onSave: (String, String?) -> Unit
) {
    var name by remember { mutableStateOf(initial?.name ?: "") }
    var role by remember { mutableStateOf(initial?.role) }
    var error by remember { mutableStateOf<String?>(null) }
    val roles = listOf("partner", "parent", "child", "sibling", "friend", "flatmate", "colleague", "other")
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "New person" else "Edit person") },
        text = {
            Column {
                OutlinedTextField(value = name, onValueChange = { if (it.length <= 30) name = it }, label = { Text("Name (max 30)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Text("${name.trim().length}/30", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (error != null) Text(error!!, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                Text("Role (optional)", style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 12.dp, bottom = 6.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    roles.forEach { r ->
                        val sel = role == r
                        Box(
                            modifier = Modifier.clip(RoundedCornerShape(50)).background(if (sel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainerHigh)
                                .clickable { role = if (sel) null else r }.padding(horizontal = 12.dp, vertical = 8.dp)
                        ) { Text(r.replaceFirstChar { it.uppercase() }, style = MaterialTheme.typography.labelLarge, color = if (sel) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface) }
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                val n = name.trim()
                if (n.isEmpty()) error = "Name is required."
                else onSave(n.take(30), role)
            }) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
