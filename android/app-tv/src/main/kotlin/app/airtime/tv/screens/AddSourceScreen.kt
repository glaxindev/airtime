package app.airtime.tv.screens

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import app.airtime.database.SourceRow
import app.airtime.design.Button
import app.airtime.design.Field
import app.airtime.design.Icon
import app.airtime.design.Item
import app.airtime.design.LocalFocusMemory
import app.airtime.design.R.drawable as Pic
import app.airtime.design.Radius
import app.airtime.design.Text
import app.airtime.design.Tone
import app.airtime.design.Type
import app.airtime.design.glass
import app.airtime.model.Login
import app.airtime.model.Problem
import app.airtime.model.SourceException
import app.airtime.model.SourceKind
import app.airtime.model.parseAddress
import app.airtime.tv.AppModel
import app.airtime.tv.Draft
import app.airtime.tv.LocalTop
import app.airtime.tv.R
import app.airtime.tv.Screen
import app.airtime.tv.addSource
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

enum class Way(val title: Int, val text: Int, val icon: Int) {
    Login(R.string.kind_xtream, R.string.way_login_text, Pic.ic_log_in), Link(R.string.way_link, R.string.way_link_text, Pic.ic_link),
    File(R.string.way_file, R.string.way_file_short, Pic.ic_file_text), Phone(R.string.way_phone, R.string.way_phone_short, Pic.ic_qr_code),
}

/** Some TVs have no app to choose a file with, so that way is left out there. */
fun AppModel.ways() = Way.entries.filter { it != Way.File || Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*").resolveActivity(context.packageManager) != null }

/** Ways to add a source on the left, and what they need on the right. Also used to change a source. */
@Composable
fun AddSourceScreen(app: AppModel, edit: SourceRow?, asked: Way? = null) {
    val old = remember { edit?.let { app.repo.login(it) } }
    val oldLink = remember { edit?.let { app.repo.link(it) } }
    var way by remember { mutableStateOf(if (edit?.kind == SourceKind.M3u) Way.Link else asked ?: Way.Login) }
    var name by remember { mutableStateOf(edit?.name ?: "") }
    var server by remember { mutableStateOf(if (old != null) edit!!.address else "") }
    var user by remember { mutableStateOf(old?.username ?: "") }
    var pass by remember { mutableStateOf(old?.password ?: "") }
    var link by remember { mutableStateOf(oldLink?.takeUnless { it.startsWith("file:") } ?: "") }
    /** Set when a playlist link turned out to hold a login. */
    var found by remember { mutableStateOf(false) }
    var problem by remember { mutableStateOf<Int?>(null) }
    var count by remember { mutableIntStateOf(0) }
    var job by remember { mutableStateOf<Job?>(null) }
    var added by remember { mutableStateOf<SourceRow?>(null) }
    val scope = rememberCoroutineScope()
    val top = LocalTop.current
    LaunchedEffect(top) { if (top) { app.backdrop.deep = false; app.picture = null to "Sources" } }

    fun save(draft: Draft) {
        problem = null
        count = 0
        job = scope.launch { try { added = app.addSource(draft, edit) { count = it } } catch (e: SourceException) { problem = problemText(e.problem) } finally { job = null } }
    }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) save(Draft(name.ifBlank { uri.lastPathSegment?.substringAfterLast('/')?.substringBeforeLast('.') ?: "" }, file = { app.context.contentResolver.openInputStream(uri) ?: throw java.io.FileNotFoundException() }))
    }
    val ways = remember { app.ways() }
    /** The way was chosen before, so the first field is ready at once. */
    val direct = edit != null || asked == Way.Login || asked == Way.Link
    // A provider's playlist link holds the whole login, so it is taken apart wherever it is pasted.
    fun paste(text: String, keep: (String) -> Unit) {
        val login = parseAddress(text)?.takeIf { it.login != null }
        if (login == null || edit != null && edit.kind != SourceKind.Xtream) return keep(text)
        server = login.server; user = login.login!!.username; pass = login.login!!.password; link = ""; way = Way.Login; found = true
    }

    Box(Modifier.fillMaxSize()) {
        added?.let { return@Box Added(app, it, edit != null) }
        Text(stringResource(if (edit != null) R.string.edit_source else R.string.add_source), Modifier.offset(48.dp, 40.dp), Type.hero)
        val form = remember { FocusRequester() }
        val chosen = if (direct) remember { FocusRequester() } else LocalFocusMemory.current.first
        if (edit == null) Column(Modifier.offset(48.dp, 118.dp).width(232.dp).glass(Radius.panel).padding(8.dp).focusProperties { onEnter = { try { chosen.requestFocus() } catch (_: IllegalStateException) { } }; onExit = { if (requestedFocusDirection == androidx.compose.ui.focus.FocusDirection.Right && way != Way.Phone) form.requestFocus() } }.focusGroup(), Arrangement.spacedBy(2.dp)) {
            ways.forEach { w ->
                Item(
                    { when (w) { Way.Phone -> app.open(Screen.Phone); Way.File -> pick.launch(arrayOf("*/*")); else -> form.requestFocus() } }, selected = w == way && w != Way.Phone, height = 46.dp,
                    onFocus = { if (job == null) { way = w; problem = null } }, requester = if (w == way) chosen else remember { FocusRequester() },
                ) { Icon(w.icon); Text(stringResource(w.title), style = Type.button, maxLines = 1) }
            }
        }
        if (edit == null) Column(Modifier.align(Alignment.BottomStart).padding(start = 48.dp, bottom = 40.dp).width(232.dp), Arrangement.spacedBy(3.dp)) {
            Text(stringResource(R.string.plays), style = Type.caption)
            Text(stringResource(R.string.plays_text), style = Type.caption, dim = true)
        }
        val busy = job != null
        Column(Modifier.offset(if (edit == null) 312.dp else 48.dp, 118.dp).width(480.dp).focusRequester(form).focusGroup(), Arrangement.spacedBy(12.dp)) {
            if (way == Way.Phone) {
                Text(stringResource(R.string.way_phone), style = Type.row)
                Text(stringResource(R.string.way_phone_text), dim = true)
                return@Column
            }
            val first = if (direct) LocalFocusMemory.current.first else remember { FocusRequester() }
            when (way) {
                Way.Login -> {
                    Field(server, { paste(it) { t -> server = t } }, stringResource(R.string.server_address), keyboard = KeyboardType.Uri, requester = first)
                    Field(user, { paste(it) { t -> user = t } }, stringResource(R.string.username))
                    Field(pass, { paste(it) { t -> pass = t } }, stringResource(R.string.password), secret = true)
                }
                Way.Link -> if (oldLink?.startsWith("file:") != true) Field(link, { paste(it) { t -> link = t } }, stringResource(R.string.playlist_link), keyboard = KeyboardType.Uri, requester = first)
                else -> Text(stringResource(R.string.way_file_text), dim = true)
            }
            if (way != Way.File) Field(name, { paste(it) { t -> name = t } }, stringResource(R.string.source_name), requester = if (edit != null && oldLink?.startsWith("file:") == true) first else remember { FocusRequester() })
            Row(Modifier.fillMaxWidth().padding(top = 6.dp), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) {
                val ready = when (way) { Way.Login -> server.isNotBlank() && user.isNotBlank() && pass.isNotEmpty(); Way.Link -> link.isNotBlank() || oldLink?.startsWith("file:") == true; else -> true }
                val fill = R.string.fill_fields
                Button(stringResource(if (busy) R.string.cancel else if (way == Way.File) R.string.choose_file else if (edit != null) R.string.save else R.string.add_source), {
                    val running = job
                    when {
                        running != null -> running.cancel()
                        way == Way.File -> pick.launch(arrayOf("*/*"))
                        !ready -> problem = fill
                        way == Way.Login -> save(Draft(name, server, Login(user.trim(), pass)))
                        else -> save(Draft(name, link = link.trim().ifEmpty { null }))
                    }
                }, icon = if (busy) Pic.ic_x else if (way == Way.File) Pic.ic_folder_open else if (edit != null) Pic.ic_check else Pic.ic_plus)
                if (busy) Text(if (count > 0) stringResource(R.string.loaded, count) else stringResource(R.string.checking), dim = true)
            }
            val http = way == Way.Login && server.isNotBlank() && parseAddress(server)?.server?.startsWith("http:") == true
            problem?.let { Notice(stringResource(it), Pic.ic_triangle_alert, true) } ?: when {
                found && way == Way.Login -> Notice(stringResource(R.string.found_login), Pic.ic_info, false)
                edit != null && !busy -> Notice(stringResource(R.string.edit_text), Pic.ic_info, false)
                http && !busy -> Notice(stringResource(R.string.not_encrypted_text), Pic.ic_lock_open, false)
                else -> Unit
            }
        }
    }
}

@Composable
fun Notice(text: String, icon: Int, alert: Boolean) = Row(Modifier.width(440.dp), Arrangement.spacedBy(10.dp)) {
    Icon(icon, Modifier.padding(top = 2.dp), 15.dp, if (alert) Tone.warn else null)
    Text(text, color = if (alert) Tone.warn else null, dim = !alert)
}

/** The source is checked and saved. */
@Composable
fun Added(app: AppModel, source: SourceRow, changed: Boolean = false) = Box(Modifier.fillMaxSize(), Alignment.CenterStart) {
    val memory = LocalFocusMemory.current
    LaunchedEffect(Unit) { memory.forget(); repeat(20) { androidx.compose.runtime.withFrameNanos { }; if (try { memory.first.requestFocus() } catch (_: IllegalStateException) { false }) return@LaunchedEffect } }
    Column(Modifier.padding(start = 48.dp).width(560.dp), Arrangement.spacedBy(8.dp)) {
        Text(stringResource(if (changed) R.string.source_saved else R.string.source_ready, source.name), style = Type.hero, maxLines = 3)
        Text(listOfNotNull(source.expires?.let { stringResource(R.string.expires, day(it)) }, source.maxConnections?.takeIf { it > 0 }?.let { androidx.compose.ui.res.pluralStringResource(R.plurals.connections, it, it) }).joinToString(", ").ifEmpty { stringResource(R.string.source_ready_text) }, dim = true)
        Row(Modifier.padding(top = 14.dp), Arrangement.spacedBy(14.dp)) {
            Button(stringResource(R.string.launch), { app.launchSource(source.id) }, icon = Pic.ic_play, requester = memory.first)
            Button(stringResource(R.string.go_sources), { app.openSources() }, icon = Pic.ic_layers)
        }
    }
}
