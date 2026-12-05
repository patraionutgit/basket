package app.basket.shopping.ui

import android.content.Context
import android.content.Intent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridItemSpanScope
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AssistChip
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Surface
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.basket.shopping.R
import app.basket.shopping.data.ShoppingStore
import app.basket.shopping.domain.Category
import app.basket.shopping.domain.Item
import app.basket.shopping.domain.Lists
import app.basket.shopping.domain.parseInput
import app.basket.shopping.domain.weekStart
import app.basket.shopping.store
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.format.DateTimeFormatter

val Category.labelRes: Int
    get() = when (this) {
        Category.PRODUCE -> R.string.cat_produce
        Category.BAKERY -> R.string.cat_bakery
        Category.MEAT -> R.string.cat_meat
        Category.DAIRY -> R.string.cat_dairy
        Category.PANTRY -> R.string.cat_pantry
        Category.FROZEN -> R.string.cat_frozen
        Category.SNACKS -> R.string.cat_snacks
        Category.DRINKS -> R.string.cat_drinks
        Category.HOUSEHOLD -> R.string.cat_household
        Category.PERSONAL -> R.string.cat_personal
        Category.OTHER -> R.string.cat_other
    }

/** The one screen of the app: the list of the selected week, with the add bar at the bottom. */
@Composable
fun ListScreen() {
    val context = LocalContext.current
    val store = context.store
    val data by store.data.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val snackbar = remember { SnackbarHostState() }

    var today by rememberSaveable { mutableStateOf(LocalDate.now().toString()) }
    LifecycleResumeEffect(Unit) {
        today = LocalDate.now().toString()
        onPauseOrDispose { }
    }
    val currentWeek = weekStart(LocalDate.parse(today))
    var weekText by rememberSaveable { mutableStateOf(currentWeek.toString()) }
    val week = LocalDate.parse(weekText)

    val sharing by store.sharing.collectAsStateWithLifecycle()
    val members by store.members.collectAsStateWithLifecycle()
    var showSharing by rememberSaveable { mutableStateOf(false) }
    var editing by rememberSaveable { mutableStateOf<String?>(null) }
    var cartOpen by rememberSaveable { mutableStateOf(true) }
    var dismissedLeftovers by rememberSaveable { mutableStateOf("") }
    // List or cards: a device preference, kept across launches.
    val prefs = remember { context.getSharedPreferences(PREFS, Context.MODE_PRIVATE) }
    var cards by remember { mutableStateOf(prefs.getBoolean(PREF_CARDS, false)) }

    val items = data.items(week)
    val open = items.filter { !it.checked }
    val bought = items.filter { it.checked }
    val leftovers = if (week >= currentWeek) Lists.leftovers(data, week.minusWeeks(1), week) else emptyList()

    fun change(transform: (app.basket.shopping.domain.ShoppingData) -> app.basket.shopping.domain.ShoppingData) {
        scope.launch { store.update(transform) }
    }

    fun undoable(message: String, before: List<Item>, after: (app.basket.shopping.domain.ShoppingData) -> app.basket.shopping.domain.ShoppingData) {
        change(after)
        scope.showUndo(snackbar, message, context.getString(R.string.undo)) {
            change { Lists.setWeek(it, week, before) }
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        bottomBar = {
            AddBar(
                suggestions = { query -> Lists.suggestions(data, week, query).map { it.name } },
                onAdd = { text ->
                    val parsed = parseInput(text)
                    val today2 = LocalDate.parse(today)
                    change { Lists.add(it, week, ShoppingStore.newId(), parsed.name, parsed.quantity, today2) }
                },
            )
        },
        containerColor = MaterialTheme.colorScheme.background,
    ) { padding ->
        // One grid for both looks: a single column for the list, cards side by side otherwise.
        // Everything that is not an item spans the whole width.
        val full: (LazyGridItemSpanScope.() -> GridItemSpan) = { GridItemSpan(maxLineSpan) }
        @Composable
        fun Entry(item: Item, modifier: Modifier) {
            val onToggle = { change { Lists.toggle(it, week, item.id) } }
            val onEdit = { editing = item.id }
            val onDelete = { deleteWithUndo(scope, snackbar, context, store, week, items, item) }
            if (cards) {
                ItemCard(item, onToggle, onEdit, onDelete, modifier)
            } else {
                ItemRow(item, onToggle, onEdit, onDelete, modifier)
            }
        }
        LazyVerticalGrid(
            columns = if (cards) GridCells.Adaptive(150.dp) else GridCells.Fixed(1),
            // Clipped below the status bar, so the list never scrolls under the clock.
            modifier = Modifier.fillMaxSize().statusBarsPadding(),
            contentPadding = PaddingValues(
                start = 16.dp,
                end = 16.dp,
                bottom = padding.calculateBottomPadding() + 16.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(if (cards) 10.dp else 6.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item(key = "header", span = full) {
                Header(
                    week = week,
                    currentWeek = currentWeek,
                    hasItems = items.isNotEmpty(),
                    hasBought = bought.isNotEmpty(),
                    cards = cards,
                    onToggleView = {
                        cards = !cards
                        prefs.edit().putBoolean(PREF_CARDS, cards).apply()
                    },
                    sharedWith = if (sharing != null) members else null,
                    onSharing = { showSharing = true },
                    onWeek = { weekText = it.toString() },
                    onShare = { share(context, week, currentWeek, items) },
                    onClearChecked = {
                        undoable(context.getString(R.string.cleared_checked), items) { Lists.clearChecked(it, week) }
                    },
                    onClearAll = {
                        undoable(context.getString(R.string.cleared), items) { Lists.clearAll(it, week) }
                    },
                )
            }
            if (items.isNotEmpty()) {
                item(key = "progress", span = full) { Progress(bought.size, items.size) }
            }
            if (leftovers.isNotEmpty() && dismissedLeftovers != week.toString()) {
                item(key = "leftovers", span = full) {
                    LeftoversCard(
                        count = leftovers.size,
                        onAdd = { change { Lists.carryOver(it, week.minusWeeks(1), week, ShoppingStore::newId) } },
                        onDismiss = { dismissedLeftovers = week.toString() },
                    )
                }
            }
            if (items.isEmpty()) {
                item(key = "empty", span = full) { EmptyState() }
            }
            if (cards) {
                // Cards show their section's emoji, so they flow as one grid (still in section order)
                // instead of leaving half-empty rows under each section title.
                if (open.isNotEmpty()) item(key = "cards-top", span = full) { Spacer(Modifier.height(8.dp)) }
                gridItems(open.sortedBy { it.category }, key = { it.id }) { item -> Entry(item, Modifier.animateItem()) }
            } else {
                for ((category, group) in open.groupBy { it.category }.toSortedMap()) {
                    item(key = "section:$category", span = full) { SectionHeader(category, group.size) }
                    gridItems(group, key = { it.id }) { item -> Entry(item, Modifier.animateItem()) }
                }
            }
            if (bought.isNotEmpty()) {
                item(key = "cart", span = full) {
                    CartHeader(
                        count = bought.size,
                        open = cartOpen,
                        onToggle = { cartOpen = !cartOpen },
                        onClear = {
                            undoable(context.getString(R.string.cleared_checked), items) { Lists.clearChecked(it, week) }
                        },
                    )
                }
                if (cartOpen) {
                    gridItems(bought, key = { it.id }) { item -> Entry(item, Modifier.animateItem()) }
                }
            }
        }
    }

    val editedItem = editing?.let { id -> items.firstOrNull { it.id == id } }
    if (editing != null && editedItem == null) editing = null
    if (editedItem != null) {
        EditSheet(
            item = editedItem,
            onSave = { saved ->
                val today2 = LocalDate.parse(today)
                change { Lists.edit(it, week, saved, today2) }
                editing = null
            },
            onDelete = {
                editing = null
                deleteWithUndo(scope, snackbar, context, store, week, items, editedItem)
            },
            onForget = {
                change { Lists.forget(it, editedItem.name) }
            },
            onDismiss = { editing = null },
        )
    }
    if (showSharing) {
        ShareSheet(store = store, sharing = sharing, members = members, onDismiss = { showSharing = false })
    }
}

private fun deleteWithUndo(
    scope: CoroutineScope,
    snackbar: SnackbarHostState,
    context: Context,
    store: ShoppingStore,
    week: LocalDate,
    items: List<Item>,
    item: Item,
) {
    val index = items.indexOfFirst { it.id == item.id }
    scope.launch { store.update { Lists.delete(it, week, item.id) } }
    scope.showUndo(snackbar, context.getString(R.string.deleted, item.name), context.getString(R.string.undo)) {
        scope.launch { store.update { Lists.restore(it, week, item, index) } }
    }
}

private fun CoroutineScope.showUndo(snackbar: SnackbarHostState, message: String, action: String, onUndo: () -> Unit) {
    launch {
        snackbar.currentSnackbarData?.dismiss()
        val result = snackbar.showSnackbar(message, actionLabel = action, duration = SnackbarDuration.Short)
        if (result == SnackbarResult.ActionPerformed) onUndo()
    }
}

private val dayMonth = DateTimeFormatter.ofPattern("d MMM")

private fun weekRange(week: LocalDate): String = "${week.format(dayMonth)} – ${week.plusDays(6).format(dayMonth)}"

private fun weekTitle(context: Context, week: LocalDate, currentWeek: LocalDate): String = when (week) {
    currentWeek -> context.getString(R.string.this_week)
    currentWeek.plusWeeks(1) -> context.getString(R.string.next_week)
    currentWeek.minusWeeks(1) -> context.getString(R.string.last_week)
    else -> context.getString(R.string.week_of, week.format(dayMonth))
}

private fun share(context: Context, week: LocalDate, currentWeek: LocalDate, items: List<Item>) {
    val title = context.getString(R.string.share_title, weekRange(week))
    val text = Lists.asText(items, title) { context.getString(it.labelRes) }
    val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
    context.startActivity(Intent.createChooser(send, weekTitle(context, week, currentWeek)))
}

@Composable
private fun Header(
    week: LocalDate,
    currentWeek: LocalDate,
    hasItems: Boolean,
    hasBought: Boolean,
    cards: Boolean,
    onToggleView: () -> Unit,
    /** People in the shared list, or null when the list is not shared. */
    sharedWith: Int?,
    onSharing: () -> Unit,
    onWeek: (LocalDate) -> Unit,
    onShare: () -> Unit,
    onClearChecked: () -> Unit,
    onClearAll: () -> Unit,
) {
    val context = LocalContext.current
    Column(Modifier.padding(top = 12.dp, bottom = 4.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    weekTitle(context, week, currentWeek),
                    style = MaterialTheme.typography.displaySmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    weekRange(week),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (sharedWith != null) {
                    Spacer(Modifier.height(6.dp))
                    Row(
                        Modifier
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primaryContainer)
                            .combinedClickable(onClick = onSharing)
                            .padding(horizontal = 10.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            painterResource(R.drawable.ic_people),
                            null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            stringResource(R.string.shared_chip, sharedWith.coerceAtLeast(1)),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                    }
                }
            }
            IconButton(onClick = onSharing) {
                Icon(
                    painterResource(R.drawable.ic_people),
                    stringResource(if (sharedWith == null) R.string.share_with else R.string.shared_list),
                    tint = if (sharedWith == null) LocalContentColor.current else MaterialTheme.colorScheme.primary,
                )
            }
            IconButton(onClick = onToggleView) {
                Icon(
                    painterResource(if (cards) R.drawable.ic_view_list else R.drawable.ic_view_grid),
                    stringResource(if (cards) R.string.show_list else R.string.show_cards),
                )
            }
            var menu by remember { mutableStateOf(false) }
            Box {
                IconButton(onClick = { menu = true }) {
                    Icon(painterResource(R.drawable.ic_more), stringResource(R.string.menu))
                }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(
                        text = { Text(stringResource(if (sharedWith == null) R.string.share_with else R.string.shared_list)) },
                        leadingIcon = { Icon(painterResource(R.drawable.ic_people), null) },
                        onClick = { menu = false; onSharing() },
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.share)) },
                        leadingIcon = { Icon(painterResource(R.drawable.ic_share), null) },
                        enabled = hasItems,
                        onClick = { menu = false; onShare() },
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.clear_checked)) },
                        leadingIcon = { Icon(painterResource(R.drawable.ic_check), null) },
                        enabled = hasBought,
                        onClick = { menu = false; onClearChecked() },
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.clear_all)) },
                        leadingIcon = { Icon(painterResource(R.drawable.ic_delete), null) },
                        enabled = hasItems,
                        onClick = { menu = false; onClearAll() },
                    )
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            WeekButton(R.drawable.ic_chevron_left, R.string.previous_week) { onWeek(week.minusWeeks(1)) }
            Spacer(Modifier.width(8.dp))
            WeekButton(R.drawable.ic_chevron_right, R.string.following_week) { onWeek(week.plusWeeks(1)) }
            Spacer(Modifier.weight(1f))
            if (week != currentWeek) {
                TextButton(onClick = { onWeek(currentWeek) }) { Text(stringResource(R.string.back_to_this_week)) }
            }
        }
    }
}

@Composable
private fun WeekButton(icon: Int, label: Int, onClick: () -> Unit) {
    FilledIconButton(
        onClick = onClick,
        colors = IconButtonDefaults.filledIconButtonColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            contentColor = MaterialTheme.colorScheme.onSurface,
        ),
        modifier = Modifier.size(40.dp),
    ) {
        Icon(painterResource(icon), stringResource(label))
    }
}

@Composable
private fun Progress(done: Int, total: Int) {
    val fraction by animateFloatAsState(if (total == 0) 0f else done.toFloat() / total, label = "progress")
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.primaryContainer,
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
    ) {
        Column(Modifier.padding(16.dp)) {
            Text(
                if (done == total) stringResource(R.string.all_done) else stringResource(R.string.progress, done, total),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onPrimaryContainer,
            )
            Spacer(Modifier.height(10.dp))
            LinearProgressIndicator(
                progress = { fraction },
                modifier = Modifier.fillMaxWidth().height(8.dp),
                color = MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.surfaceContainerLowest.copy(alpha = 0.6f),
                strokeCap = androidx.compose.ui.graphics.StrokeCap.Round,
                drawStopIndicator = {},
            )
        }
    }
}

@Composable
private fun LeftoversCard(count: Int, onAdd: () -> Unit, onDismiss: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.secondaryContainer,
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
    ) {
        Row(Modifier.padding(start = 16.dp, end = 4.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(R.string.leftovers, count),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = onAdd) { Text(stringResource(R.string.add_them)) }
            IconButton(onClick = onDismiss) {
                Icon(
                    painterResource(R.drawable.ic_add),
                    stringResource(android.R.string.cancel),
                    modifier = Modifier.rotate(45f),
                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                )
            }
        }
    }
}

@Composable
private fun EmptyState() {
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 48.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("🧺", style = MaterialTheme.typography.displaySmall)
        Spacer(Modifier.height(12.dp))
        Text(stringResource(R.string.empty_title), style = MaterialTheme.typography.titleLarge, textAlign = TextAlign.Center)
        Spacer(Modifier.height(8.dp))
        Text(
            stringResource(R.string.empty_body),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(8.dp))
        Text(
            stringResource(R.string.gestures),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
private fun SectionHeader(category: Category, count: Int) {
    Row(Modifier.padding(top = 14.dp, bottom = 2.dp, start = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(category.emoji, style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.width(8.dp))
        Text(stringResource(category.labelRes), style = MaterialTheme.typography.titleSmall)
        Spacer(Modifier.width(6.dp))
        Text("$count", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun CartHeader(count: Int, open: Boolean, onToggle: () -> Unit, onClear: () -> Unit) {
    val rotation by animateFloatAsState(if (open) 0f else -90f, label = "chevron")
    Row(
        Modifier
            .fillMaxWidth()
            .padding(top = 18.dp)
            .clip(RoundedCornerShape(12.dp))
            .combinedClickable(onClick = onToggle)
            .padding(start = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(painterResource(R.drawable.ic_expand), null, Modifier.rotate(rotation).size(20.dp))
        Spacer(Modifier.width(6.dp))
        Text(stringResource(R.string.in_cart, count), style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
        TextButton(onClick = onClear) { Text(stringResource(R.string.clear)) }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ItemRow(
    item: Item,
    onToggle: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val state = rememberSwipeToDismissBoxState()
    SwipeToDismissBox(
        state = state,
        enableDismissFromStartToEnd = false,
        onDismiss = { if (it == SwipeToDismissBoxValue.EndToStart) onDelete() },
        modifier = modifier,
        backgroundContent = {
            val color by animateColorAsState(
                if (state.targetValue == SwipeToDismissBoxValue.EndToStart) MaterialTheme.colorScheme.error else Color.Transparent,
                label = "swipe",
            )
            Box(
                Modifier.fillMaxSize().clip(RoundedCornerShape(14.dp)).background(color).padding(end = 20.dp),
                contentAlignment = Alignment.CenterEnd,
            ) {
                Icon(painterResource(R.drawable.ic_delete), stringResource(R.string.delete), tint = Color.White)
            }
        },
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerLow)
                .combinedClickable(onClick = onToggle, onLongClick = onEdit)
                .padding(horizontal = 14.dp, vertical = 12.dp)
                .alpha(if (item.checked) 0.55f else 1f),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                painterResource(if (item.checked) R.drawable.ic_check_circle else R.drawable.ic_circle_outline),
                null,
                tint = if (item.checked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                modifier = Modifier.size(26.dp),
            )
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    item.name,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Medium,
                    textDecoration = if (item.checked) TextDecoration.LineThrough else null,
                )
                if (item.note.isNotBlank()) {
                    Text(item.note, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            if (item.quantity.isNotBlank()) {
                Spacer(Modifier.width(8.dp))
                Text(
                    item.quantity,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primaryContainer)
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                )
            }
        }
    }
}

/** The card look of an item: section emoji on top, name, quantity; same gestures as the row. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ItemCard(
    item: Item,
    onToggle: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val state = rememberSwipeToDismissBoxState()
    val shape = RoundedCornerShape(20.dp)
    val container by animateColorAsState(
        if (item.checked) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceContainerLow,
        label = "card",
    )
    SwipeToDismissBox(
        state = state,
        enableDismissFromStartToEnd = false,
        onDismiss = { if (it == SwipeToDismissBoxValue.EndToStart) onDelete() },
        modifier = modifier,
        backgroundContent = {
            val color by animateColorAsState(
                if (state.targetValue == SwipeToDismissBoxValue.EndToStart) MaterialTheme.colorScheme.error else Color.Transparent,
                label = "swipe",
            )
            Box(
                Modifier.fillMaxSize().clip(shape).background(color).padding(end = 16.dp),
                contentAlignment = Alignment.CenterEnd,
            ) {
                Icon(painterResource(R.drawable.ic_delete), stringResource(R.string.delete), tint = Color.White)
            }
        },
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .height(132.dp)
                .clip(shape)
                .background(container)
                .combinedClickable(onClick = onToggle, onLongClick = onEdit)
                .padding(14.dp),
        ) {
            Row(verticalAlignment = Alignment.Top) {
                Text(
                    item.category.emoji,
                    style = MaterialTheme.typography.headlineMedium,
                    modifier = Modifier.alpha(if (item.checked) 0.5f else 1f),
                )
                Spacer(Modifier.weight(1f))
                Icon(
                    painterResource(if (item.checked) R.drawable.ic_check_circle else R.drawable.ic_circle_outline),
                    null,
                    tint = if (item.checked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                    modifier = Modifier.size(24.dp),
                )
            }
            Spacer(Modifier.weight(1f))
            Text(
                item.name,
                style = MaterialTheme.typography.titleMedium,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                textDecoration = if (item.checked) TextDecoration.LineThrough else null,
                color = if (item.checked) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
            )
            val details = listOf(item.quantity, item.note).filter { it.isNotBlank() }.joinToString(" · ")
            if (details.isNotEmpty()) {
                Text(
                    details,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

private const val PREFS = "settings"
private const val PREF_CARDS = "cards"

@Composable
private fun AddBar(suggestions: (String) -> List<String>, onAdd: (String) -> Unit) {
    var text by rememberSaveable { mutableStateOf("") }
    fun submit() {
        if (text.isNotBlank()) onAdd(text)
        text = ""
    }
    Surface(color = MaterialTheme.colorScheme.surfaceContainer, shadowElevation = 6.dp) {
        Column(Modifier.navigationBarsPadding().imePadding().padding(vertical = 10.dp)) {
            val chips = suggestions(text)
            if (chips.isNotEmpty()) {
                if (text.isBlank()) {
                    Text(
                        stringResource(R.string.frequent),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(start = 16.dp, bottom = 2.dp),
                    )
                }
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    items(chips, key = { it }) { name ->
                        AssistChip(
                            onClick = {
                                // Keep a quantity that was typed before picking the name: "2 lap" + "Lapte" -> "2 Lapte".
                                val quantity = parseInput(text).quantity
                                onAdd(if (quantity.isBlank()) name else "$quantity $name")
                                text = ""
                            },
                            label = { Text(name) },
                            leadingIcon = { Icon(painterResource(R.drawable.ic_add), null, Modifier.size(16.dp)) },
                        )
                    }
                }
            }
            Row(Modifier.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    placeholder = { Text(stringResource(R.string.add_hint)) },
                    singleLine = true,
                    shape = RoundedCornerShape(16.dp),
                    keyboardOptions = KeyboardOptions(
                        capitalization = KeyboardCapitalization.Sentences,
                        imeAction = ImeAction.Done,
                    ),
                    keyboardActions = KeyboardActions(onDone = { submit() }),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
                        unfocusedBorderColor = Color.Transparent,
                    ),
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(10.dp))
                FilledIconButton(onClick = ::submit, enabled = text.isNotBlank(), modifier = Modifier.size(52.dp)) {
                    Icon(painterResource(R.drawable.ic_add), stringResource(R.string.add))
                }
            }
        }
    }
}
