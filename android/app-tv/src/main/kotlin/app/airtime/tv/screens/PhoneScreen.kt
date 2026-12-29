package app.airtime.tv.screens

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.airtime.database.SourceRow
import app.airtime.design.Button
import app.airtime.design.LocalFocusMemory
import app.airtime.design.R.drawable as Pic
import app.airtime.design.Text
import app.airtime.design.Type
import app.airtime.model.BackupException
import app.airtime.model.Login
import app.airtime.model.SourceException
import app.airtime.model.text
import app.airtime.model.parseAddress
import app.airtime.tv.AppModel
import app.airtime.tv.Draft
import app.airtime.tv.LocalTop
import app.airtime.tv.R
import app.airtime.tv.Screen
import app.airtime.tv.addSource
import app.airtime.tv.phone.Message
import app.airtime.tv.phone.PhoneLink
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.net.Inet4Address

/** What the phone asked for, waiting for a yes on the TV. */
private class Asked(val title: Int, val lines: List<String>, val run: suspend () -> String)

/** One visit of the setup screen: the server, and what the connected phone asks for. */
private class PhoneSetup(private val app: AppModel, private val scope: CoroutineScope, page: String) {
    val link = PhoneLink(page, answer = ::answer)
    var asked by mutableStateOf<Asked?>(null)
    var state by mutableStateOf("idle")
    var connected by mutableStateOf(false)
    var added by mutableStateOf<SourceRow?>(null)
    var restored by mutableStateOf(false)
    private var text = ""
    private var name = ""
    private var backup: ByteArray? = null

    private fun reply(more: JsonObjectBuilder.() -> Unit = {}) = Message(buildJsonObject { put("state", state); put("text", text); put("name", name); more() })

    private suspend fun answer(m: Message): Message {
        val d = m.data
        fun ask(title: Int, vararg lines: String?, run: suspend () -> String): Message { asked = Asked(title, lines.filterNotNull().filter { it.isNotBlank() }, run); state = "waiting"; return reply() }
        // A request that is being worked on is never replaced by the next one.
        if (state == "working" && d.text("kind") !in listOf("status", "hello")) return reply()
        return when (d.text("kind")) {
            "hello" -> { connected = true; Message(buildJsonObject { put("name", Build.MODEL) }) }
            "status" -> reply()
            "login" -> {
                val login = Login(d.text("username").orEmpty(), d.text("password").orEmpty())
                val server = d.text("server").orEmpty()
                ask(R.string.phone_add, d.text("name"), parseAddress(server)?.server ?: server, login.username) { add(Draft(d.text("name").orEmpty(), server, login)) }
            }
            "link" -> { val link = d.text("link").orEmpty(); ask(R.string.phone_add, d.text("name"), parseAddress(link)?.server) { add(Draft(d.text("name").orEmpty(), link = link)) } }
            "file" -> ask(R.string.phone_add, d.text("name")) { add(Draft(d.text("name").orEmpty(), file = { m.file.inputStream() })) }
            "backup" -> ask(R.string.phone_backup) { backup = app.backups.create(d.text("passphrase").orEmpty()).toByteArray(); "" }
            "restore" -> ask(R.string.phone_restore) { app.backups.restore(String(m.file), d.text("passphrase").orEmpty()); restored = true; "" }
            "take" -> { val file = backup ?: ByteArray(0); backup = null; Message(buildJsonObject { put("name", "airtime-" + java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.ROOT).format(java.util.Date()) + ".airtime") }, file) }
            else -> reply()
        }
    }

    private suspend fun add(draft: Draft): String = app.addSource(draft).also { added = it }.name

    fun decide(yes: Boolean) {
        val a = asked ?: return
        asked = null
        if (!yes) { state = "refused"; return }
        state = "working"
        scope.launch {
            state = try { name = a.run(); "done" }
            catch (e: SourceException) { text = app.context.getString(problemText(e.problem)); "failed" }
            catch (e: BackupException) { text = app.context.getString(if (e.wrongPassphrase) R.string.wrong_passphrase else R.string.not_backup); "failed" }
        }
    }
}

/** Shows a code to scan. The phone's browser opens a page from this TV, and everything it sends is confirmed here. */
@Composable
fun PhoneScreen(app: AppModel) {
    val context = app.context
    val scope = rememberCoroutineScope()
    val top = LocalTop.current
    // Opened straight from Sources, the form was not there yet.
    val typeHere = { app.back(); if (app.stack.lastOrNull()?.screen is Screen.Sources) app.open(Screen.AddSource(way = Way.Login)) }
    LaunchedEffect(top) { if (top) { app.backdrop.deep = true; app.picture = null to "Sources" } }
    var round by remember { mutableIntStateOf(0) }
    val local = Build.VERSION.SDK_INT >= 37
    var allowed by remember { mutableStateOf(!local || context.checkSelfPermission(Manifest.permission.ACCESS_LOCAL_NETWORK) == PackageManager.PERMISSION_GRANTED) }
    var refused by remember { mutableStateOf(false) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { allowed = it; refused = !it }
    LaunchedEffect(Unit) { if (!allowed) permission.launch(Manifest.permission.ACCESS_LOCAL_NETWORK) }

    val setup = remember(round) { PhoneSetup(app, scope, context.assets.open("phone.html").reader().use { it.readText() }) }
    var address by remember(round) { mutableStateOf<String?>(null) }
    var over by remember(round) { mutableStateOf(false) }
    var offline by remember(round) { mutableStateOf(false) }
    LaunchedEffect(setup, allowed) {
        if (!allowed) return@LaunchedEffect
        val home = homeAddress(context)
        if (home == null) { offline = true; return@LaunchedEffect }
        address = "$home:${setup.link.start()}"
        while (!setup.link.over || setup.state == "working") delay(500)
        over = true
        setup.link.stop()
    }
    // The phone hears the result before the server goes.
    LaunchedEffect(setup.added, setup.restored) { if (setup.added != null || setup.restored) { delay(8_000); setup.link.stop() } }
    DisposableEffect(setup) { onDispose { setup.link.stop() } }

    val memory = LocalFocusMemory.current
    // The question arrives while the user looks at the phone, so focus is ready on its answer.
    val part = when { setup.added != null -> 4; setup.restored -> 3; setup.asked != null -> 2; else -> 1 }
    LaunchedEffect(part, over, refused, offline) { memory.forget(); repeat(20) { withFrameNanos { }; if (try { memory.first.requestFocus() } catch (_: IllegalStateException) { false }) return@LaunchedEffect } }

    Box(Modifier.fillMaxSize()) {
        setup.added?.let { return@Box Added(app, it) }
        val asked = setup.asked
        when {
            setup.restored -> Words(R.string.restored, stringResource(R.string.restored_text)) { Button(stringResource(R.string.go_sources), { app.openSources() }, icon = Pic.ic_layers, requester = memory.first) }
            asked != null -> Words(asked.title, stringResource(when (asked.title) { R.string.phone_backup -> R.string.phone_backup_text; R.string.phone_restore -> R.string.phone_restore_text; else -> R.string.phone_add_text }), asked.lines) {
                Button(stringResource(R.string.allow), { setup.decide(true) }, icon = Pic.ic_check, requester = memory.first)
                Button(stringResource(R.string.refuse), { setup.decide(false) }, icon = Pic.ic_x)
            }
            refused || offline -> Words(if (refused) R.string.local_refused else R.string.phone_offline, stringResource(if (refused) R.string.local_refused_text else R.string.phone_offline_text)) {
                if (refused) Button(stringResource(R.string.open_settings), { context.startActivity(android.content.Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, android.net.Uri.parse("package:" + context.packageName)).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)) }, icon = Pic.ic_settings, requester = memory.first)
                else Button(stringResource(R.string.try_again), { round++ }, icon = Pic.ic_refresh_cw, requester = memory.first)
                Button(stringResource(R.string.type_here), typeHere, icon = Pic.ic_pencil)
            }
            over -> Words(R.string.code_over, stringResource(R.string.code_over_text)) { Button(stringResource(R.string.new_code), { round++ }, icon = Pic.ic_refresh_cw, requester = memory.first) }
            else -> Row(Modifier.fillMaxSize().padding(start = 48.dp, end = 72.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                Column(Modifier.width(500.dp), Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(if (setup.connected) R.string.phone_connected else R.string.phone_title), style = Type.hero)
                    Text(stringResource(if (setup.state == "working") R.string.checking else if (setup.connected) R.string.phone_connected_text else R.string.phone_text), dim = true)
                    if (!setup.connected) address?.let {
                        Text(stringResource(R.string.phone_address), Modifier.padding(top = 14.dp), Type.caption, dim = true)
                        Text(it, style = Type.title)
                        Text(stringResource(R.string.phone_code), Modifier.padding(top = 6.dp), Type.caption, dim = true)
                        Text(setup.link.code, style = Type.title.copy(fontFeatureSettings = "tnum, zero", letterSpacing = androidx.compose.ui.unit.TextUnit(.04f, androidx.compose.ui.unit.TextUnitType.Em)))
                    }
                    Row(Modifier.padding(top = 16.dp), Arrangement.spacedBy(14.dp)) {
                        Button(stringResource(R.string.type_here), typeHere, icon = Pic.ic_pencil, requester = memory.first)
                        Button(stringResource(R.string.new_code), { round++ }, icon = Pic.ic_refresh_cw)
                    }
                }
                val shown = address
                if (!setup.connected && shown != null) QrCode("http://$shown/#${setup.link.code}", Modifier.size(270.dp))
            }
        }
    }
}

@Composable
private fun Words(title: Int, text: String, lines: List<String> = emptyList(), buttons: @Composable () -> Unit) = Column(Modifier.fillMaxSize().padding(start = 48.dp), Arrangement.spacedBy(8.dp, Alignment.CenterVertically)) {
    Text(stringResource(title), Modifier.width(620.dp), Type.hero)
    lines.forEach { Text(it, Modifier.width(620.dp), Type.row, maxLines = 1) }
    Text(text, Modifier.width(520.dp), dim = true)
    Row(Modifier.padding(top = 14.dp), Arrangement.spacedBy(14.dp)) { buttons() }
}

@Composable
private fun QrCode(text: String, modifier: Modifier) {
    val dots = remember(text) { QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, 0, 0, mapOf(EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M, EncodeHintType.MARGIN to 0)) }
    val label = stringResource(R.string.qr_label)
    Canvas(modifier.semantics { contentDescription = label }.background(Color.White, RoundedCornerShape(24.dp)).padding(26.dp)) {
        // Whole pixels, so the edges stay sharp for the camera.
        val dot = kotlin.math.floor(size.width / dots.width)
        val from = kotlin.math.floor((size.width - dot * dots.width) / 2)
        for (y in 0 until dots.height) for (x in 0 until dots.width) if (dots[x, y]) drawRect(Color.Black, Offset(from + x * dot, from + y * dot), Size(dot, dot))
    }
}

/** The address of this TV in the home network. */
private fun homeAddress(context: Context): String? {
    val connections = context.getSystemService(ConnectivityManager::class.java)
    val addresses = connections.getLinkProperties(connections.activeNetwork)?.linkAddresses.orEmpty().map { it.address }
    return addresses.firstOrNull { it is Inet4Address && !it.isLoopbackAddress }?.hostAddress
}
