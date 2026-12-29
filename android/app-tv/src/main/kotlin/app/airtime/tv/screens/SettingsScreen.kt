package app.airtime.tv.screens

import android.content.Intent
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import app.airtime.database.ItemRow
import app.airtime.design.Icon
import app.airtime.design.Item
import app.airtime.design.LocalFocusMemory
import app.airtime.design.R.drawable as Pic
import app.airtime.design.Radius
import app.airtime.design.Switch
import app.airtime.design.Text
import app.airtime.design.Type
import app.airtime.design.glass
import app.airtime.model.ItemType
import app.airtime.model.SourceKind
import app.airtime.tv.AppModel
import app.airtime.tv.BuildConfig
import app.airtime.tv.LocalTop
import app.airtime.tv.R
import app.airtime.tv.Screen
import app.airtime.tv.SourceModel
import kotlinx.coroutines.launch

private enum class Part(val title: Int, val icon: Int) {
    General(R.string.general, Pic.ic_settings), Source(R.string.this_source, Pic.ic_tv), Categories(R.string.categories, Pic.ic_list),
    Hidden(R.string.hidden_channels, Pic.ic_eye_off), Backup(R.string.backup, Pic.ic_save), About(R.string.about, Pic.ic_info),
}

@Composable
fun SettingsScreen(app: AppModel) {
    val source = app.source
    var part by remember { mutableStateOf(Part.General) }
    val content = remember { FocusRequester() }
    val chosen = LocalFocusMemory.current.first
    val top = LocalTop.current
    LaunchedEffect(top) { if (top) app.backdrop.deep = true }
    Box(Modifier.fillMaxSize()) {
        Text(stringResource(R.string.settings), Modifier.offset(48.dp, 24.dp), Type.title)
        Column(
            Modifier.offset(48.dp, 84.dp).size(232.dp, 429.dp).glass(Radius.panel).padding(8.dp)
                .focusProperties { onEnter = { try { chosen.requestFocus() } catch (_: IllegalStateException) { } }; onExit = { if (requestedFocusDirection == FocusDirection.Right) try { content.requestFocus() } catch (_: IllegalStateException) { cancelFocusChange() } } }.focusGroup(),
            Arrangement.spacedBy(2.dp),
        ) {
            Part.entries.filter { source != null || it !in listOf(Part.Source, Part.Categories, Part.Hidden) }.forEach { p ->
                Item({ try { content.requestFocus() } catch (_: IllegalStateException) { } }, selected = p == part, height = 46.dp, onFocus = { part = p }, requester = if (p == part) chosen else remember { FocusRequester() }) {
                    Icon(p.icon); Text(stringResource(p.title), Modifier.weight(1f), Type.button, maxLines = 1)
                }
            }
        }
        Box(Modifier.offset(300.dp, 84.dp).size(612.dp, 429.dp).glass(Radius.panel)) {
            key(part) {
                when (part) {
                    Part.General -> General(app, content)
                    Part.Source -> if (source != null) ThisSource(app, source, content)
                    Part.Categories -> if (source != null) ManageCategories(app, source, content)
                    Part.Hidden -> if (source != null) Hidden(app, source, content)
                    Part.Backup -> Lines(content) {
                        Row2(R.string.save_backup, R.string.save_backup_text, Pic.ic_save) { app.open(Screen.Phone) }
                        Row2(R.string.restore_backup, R.string.restore_backup_text, Pic.ic_folder_open) { app.open(Screen.Phone) }
                    }
                    Part.About -> About(app, content)
                }
            }
        }
    }
}

@Composable
private fun Lines(content: FocusRequester, lines: @Composable () -> Unit) =
    Column(Modifier.fillMaxSize().padding(10.dp).focusRequester(content).focusGroup().verticalScroll(rememberScrollState()), Arrangement.spacedBy(2.dp)) { lines() }

/** A setting with a line that explains it. */
@Composable
private fun Row2(title: Int, text: Int?, icon: Int? = null, on: Boolean? = null, value: String? = null, onClick: () -> Unit) =
    Item(onClick, height = 62.dp, role = if (on != null) Role.Switch else Role.Button, status = on?.let { stringResource(if (it) R.string.on else R.string.off) }) {
        icon?.let { Icon(it) }
        Column(Modifier.weight(1f), Arrangement.spacedBy(2.dp)) {
            Text(stringResource(title), style = Type.button, maxLines = 1)
            text?.let { Text(stringResource(it), style = Type.caption, dim = true, maxLines = 2) }
        }
        value?.let { Text(it, style = Type.caption, dim = true, maxLines = 1) }
        on?.let { Switch(it) }
    }

@Composable
private fun General(app: AppModel, content: FocusRequester) = Lines(content) {
    val choices by app.choices.collectAsStateWithLifecycle()
    val c = choices ?: return@Lines
    fun set(change: suspend () -> Unit) { app.viewModelScope.launch { change() } }
    Row2(R.string.auto_launch, R.string.auto_launch_text, on = c.autoLaunch) { set { app.settings.setAutoLaunch(!c.autoLaunch) } }
    Row2(R.string.preview, R.string.preview_text, on = c.preview) { set { app.settings.setPreview(!c.preview) } }
    Row2(R.string.less_motion, R.string.less_motion_text, on = c.reducedMotion) { set { app.settings.setReducedMotion(!c.reducedMotion) } }
}

@Composable
private fun ThisSource(app: AppModel, source: SourceModel, content: FocusRequester) = Lines(content) {
    val row by source.row.collectAsStateWithLifecycle()
    val r = row ?: return@Lines
    val loading = ItemType.entries.map(source::shelf).filter { it.loading }
    Row2(
        R.string.refresh, R.string.refresh_text, Pic.ic_refresh_cw,
        value = if (loading.isNotEmpty()) stringResource(R.string.loaded, loading.sumOf { it.count }) else ItemType.entries.firstNotNullOfOrNull { source.shelf(it).problem }?.let { stringResource(R.string.cannot_load_short) } ?: r.lastRefresh?.let { stringResource(R.string.updated, ago(it)) },
    ) { ItemType.entries.forEach { if (it == ItemType.Live || source.shelf(it).ready == true) source.refresh(it) } }
    Row2(R.string.hold_new, R.string.hold_new_text, Pic.ic_inbox, on = r.holdNew) { source.scope.launch { app.db.sources().holdNew(r.id, !r.holdNew); if (r.holdNew) app.db.user().acceptAll(r.id) } }
    if (r.kind != SourceKind.Free) Row2(R.string.edit, R.string.edit_row_text, Pic.ic_pencil) { app.open(Screen.AddSource(r)) }
    val text = { id: Int -> app.context.getString(id) }
    Row2(R.string.remove, R.string.remove_row_text, Pic.ic_trash_2) {
        app.confirm(app.context.getString(R.string.remove_question, r.name), text(R.string.remove_text), text(R.string.remove), text(R.string.keep), Pic.ic_trash_2) { app.openSources(); app.removeSource(r) }
    }
}

/** Every category, also the hidden ones. OK shows or hides, and hold OK moves. */
@Composable
private fun ManageCategories(app: AppModel, source: SourceModel, content: FocusRequester) {
    val types = ItemType.entries.filter { it == ItemType.Live || source.shelf(it).items > 0 }
    var type by remember { mutableStateOf(ItemType.Live) }
    Column(Modifier.fillMaxSize().focusRequester(content).focusGroup()) {
        if (types.size > 1) Row(Modifier.padding(start = 10.dp, top = 10.dp), Arrangement.spacedBy(4.dp)) {
            types.forEach { t -> Item({ type = t }, Modifier.width(110.dp), selected = t == type, onFocus = { type = t }) { Text(stringResource(when (t) { ItemType.Live -> R.string.live; ItemType.Movie -> R.string.movies; ItemType.Series -> R.string.series }), Modifier.weight(1f), Type.button.copy(textAlign = androidx.compose.ui.text.style.TextAlign.Center)) } }
        }
        Text(stringResource(R.string.categories_text), Modifier.padding(start = 22.dp, top = 10.dp, bottom = 4.dp), Type.caption, dim = true)
        key(type) {
            val all by remember { app.db.library().managedCategories(source.id, type) }.collectAsStateWithLifecycle(emptyList())
            val lines = remember { Lines() }
            var at by remember { mutableIntStateOf(0) }
            val text = { id: Int -> app.context.getString(id) }
            CompositionLocalProvider(LocalBringIntoViewSpec provides with(LocalDensity.current) { remember { LookAhead(50.dp.toPx()) } }) {
                LazyColumn(Modifier.fillMaxSize().focusProperties { onEnter = { lines.focus(at) } }.focusGroup(), contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)) {
                    itemsIndexed(all, { _, c -> c.id }) { i, c ->
                        Item(
                            { source.choose(type, c.id) { it.copy(hidden = !c.hidden) } }, role = Role.Switch, status = stringResource(if (c.hidden) R.string.off else R.string.on), requester = lines.line(i), onFocus = { at = i }, height = 46.dp,
                            onHold = {
                                app.sheet(c.name) {
                                    SheetItem(text(if (c.pinned) R.string.unpin else R.string.pin), Pic.ic_pin, first = true) { app.closeSheet(); source.choose(type, c.id) { it.copy(pinned = !c.pinned) } }
                                    if (i > 0 && all[i - 1].pinned == c.pinned) SheetItem(text(R.string.move_up), Pic.ic_arrow_up) { app.closeSheet(); at = i - 1; source.order(type, all.map { it.id }.toMutableList().apply { add(i - 1, removeAt(i)) }) }
                                    if (i < all.lastIndex && all[i + 1].pinned == c.pinned) SheetItem(text(R.string.move_down), Pic.ic_arrow_down) { app.closeSheet(); at = i + 1; source.order(type, all.map { it.id }.toMutableList().apply { add(i + 1, removeAt(i)) }) }
                                }
                            },
                        ) {
                            if (c.pinned) Icon(Pic.ic_pin, size = 14.dp)
                            Text(c.name, Modifier.weight(1f), Type.button, maxLines = 1, dim = c.hidden)
                            Text("${c.items}", style = Type.digits, dim = true)
                            Switch(!c.hidden)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Hidden(app: AppModel, source: SourceModel, content: FocusRequester) {
    var round by remember { mutableIntStateOf(0) }
    val rows by produceState<List<ItemRow>?>(null, round) { value = app.db.library().hiddenItems(source.id, ItemType.Live) }
    val list = rows ?: return
    if (list.isEmpty()) return Column(Modifier.padding(22.dp), Arrangement.spacedBy(4.dp)) { Text(stringResource(R.string.no_hidden), style = Type.row); Text(stringResource(R.string.no_hidden_text), dim = true) }
    LazyColumn(Modifier.fillMaxSize().focusRequester(content).focusGroup(), contentPadding = PaddingValues(10.dp)) {
        itemsIndexed(list, { _, x -> x.providerId }) { _, item ->
            Item({ source.scope.launch { app.db.user().unhide(source.id, item.type, item.providerId); round++ } }, height = 46.dp) {
                Text(item.name, Modifier.weight(1f), Type.button, maxLines = 1)
                Text(stringResource(R.string.show_again), style = Type.caption, dim = true)
            }
        }
    }
}

@Composable
private fun About(app: AppModel, content: FocusRequester) = Lines(content) {
    Column(Modifier.padding(12.dp), Arrangement.spacedBy(4.dp)) {
        Text(stringResource(R.string.version, BuildConfig.VERSION_NAME), style = Type.row)
        Text(stringResource(R.string.about_text), dim = true)
    }
    val text = { id: Int -> app.context.getString(id) }
    fun read(title: Int, body: Int) = app.sheet(text(title), text(body)) { SheetItem(text(R.string.close), Pic.ic_x, first = true) { app.closeSheet() } }
    Row2(R.string.privacy, R.string.privacy_row, Pic.ic_eye_off) { read(R.string.privacy, R.string.privacy_text) }
    if (BuildConfig.INCLUDE_FREE_CHANNELS) Row2(R.string.free_channels, R.string.free_row, Pic.ic_inbox) { read(R.string.free_channels, R.string.free_credit) }
    Row2(R.string.licences, R.string.licences_row, Pic.ic_file_text) { read(R.string.licences, R.string.licences_text) }
    // Only in test builds: plays every test stream and shows what this TV can decode.
    val check = remember { Intent().setClassName(app.context, "app.airtime.check.CheckActivity").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK).takeIf { it.resolveActivity(app.context.packageManager) != null } }
    if (check != null) Row2(R.string.device_check, R.string.device_check_text, Pic.ic_tv) { app.stopPlaying(); app.context.startActivity(check) }
}
