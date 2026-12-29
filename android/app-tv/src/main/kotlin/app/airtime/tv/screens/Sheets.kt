package app.airtime.tv.screens

import android.text.format.DateUtils
import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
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
import app.airtime.library.Group
import app.airtime.model.ItemType
import app.airtime.model.Problem
import app.airtime.tv.AppModel
import app.airtime.tv.R
import app.airtime.tv.Screen
import app.airtime.tv.SourceModel
import app.airtime.tv.missing
import java.util.Date

/** Menus and questions slide in from the right, over the screen they belong to. */
@Composable
fun Sheet(sheet: Screen.Sheet) = Box(Modifier.fillMaxSize().background(DIM)) {
    val onVideo = true // It may open over a video, so it never relies on the picture behind it.
    Column(
        Modifier.align(Alignment.CenterEnd).padding(24.dp).width(312.dp).fillMaxHeight().glass(Radius.panel, dark = true, overVideo = onVideo).padding(horizontal = 14.dp, vertical = 18.dp).verticalScroll(rememberScrollState()),
        Arrangement.spacedBy(4.dp),
    ) {
        Text(sheet.title, Modifier.padding(horizontal = 12.dp), Type.row, maxLines = 3)
        sheet.text?.let { Text(it, Modifier.padding(start = 12.dp, end = 12.dp, top = 2.dp), Type.caption, dim = true) }
        Column(Modifier.padding(top = 10.dp), Arrangement.spacedBy(4.dp)) { sheet.content() }
    }
}

private val DIM = Brush.horizontalGradient(listOf(Color.Black.copy(.1f), Color.Black.copy(.62f)))

@Composable
fun SheetItem(text: String, @DrawableRes icon: Int?, first: Boolean = false, value: String? = null, on: Boolean? = null, checked: Boolean = false, onClick: () -> Unit) =
    Item(
        onClick, requester = if (first) LocalFocusMemory.current.first else remember { FocusRequester() }, height = 44.dp, role = if (on != null) Role.Switch else Role.Button,
        status = on?.let { stringResource(if (it) R.string.on else R.string.off) } ?: if (checked) stringResource(R.string.chosen) else null,
    ) {
        icon?.let { Icon(it) }
        Text(text, Modifier.weight(1f), Type.button, maxLines = 1)
        value?.let { Text(it, style = Type.caption, dim = true, maxLines = 1) }
        on?.let { Switch(it) }
        if (checked) Icon(Pic.ic_check)
    }

/** The menu behind "hold OK" on any channel, movie or series. */
fun AppModel.itemMenu(source: SourceModel, item: ItemRow, text: (Int) -> String, more: @Composable () -> Unit = {}) = sheet(item.name) {
    val favourite = source.isFavourite(item)
    SheetItem(text(if (favourite) R.string.remove_favourite else R.string.add_favourite), if (favourite) Pic.ic_heart_filled else Pic.ic_heart, first = true) { closeSheet(); source.toggleFavourite(item) }
    more()
    if (item.type == ItemType.Live && !item.missing()) SheetItem(text(R.string.hide_channel), Pic.ic_eye_off) { closeSheet(); source.hide(item) }
}

/** The menu behind "hold OK" on a category. */
fun AppModel.groupMenu(source: SourceModel, type: ItemType, item: GroupItem) {
    val text = { id: Int -> context.getString(id) }
    val id = (item.group as? Group.Category)?.id
    if (id == null) {
        if (item.group == Group.New) sheet(item.name, text(R.string.new_text)) { SheetItem(text(R.string.accept_all), Pic.ic_check, first = true) { closeSheet(); source.acceptAll() } }
        return
    }
    sheet(item.name) {
        val pinned by produceState(false) { value = db.user().choice(source.id, type, id)?.pinned == true }
        SheetItem(text(if (pinned) R.string.unpin else R.string.pin), Pic.ic_pin, first = true) { closeSheet(); source.choose(type, id) { it.copy(pinned = !pinned) } }
        SheetItem(text(R.string.hide_category), Pic.ic_eye_off) { closeSheet(); source.choose(type, id) { it.copy(hidden = true) } }
    }
}

fun AppModel.confirm(title: String, text: String, yes: String, no: String, icon: Int, onYes: () -> Unit) = sheet(title, text) {
    SheetItem(no, Pic.ic_x, first = true) { closeSheet() }
    SheetItem(yes, icon) { closeSheet(); onYes() }
}

fun problemText(p: Problem) = when (p) {
    Problem.WrongLogin -> R.string.problem_login
    Problem.Expired -> R.string.problem_expired
    Problem.Banned -> R.string.problem_banned
    Problem.Disabled -> R.string.problem_disabled
    Problem.Refused -> R.string.problem_refused
    Problem.TooManyRequests -> R.string.problem_busy
    Problem.NotFound -> R.string.problem_not_found
    Problem.ServerError -> R.string.problem_server
    Problem.Unreachable -> R.string.problem_unreachable
    Problem.TimedOut -> R.string.problem_timeout
    Problem.NoInternet -> R.string.problem_offline
    Problem.BadCertificate -> R.string.problem_certificate
    Problem.NotThisKind -> R.string.problem_kind
    Problem.TooLarge -> R.string.problem_large
    Problem.Empty -> R.string.problem_empty
}

@Composable
fun ago(time: Long): String =
    if (System.currentTimeMillis() - time < 60_000) stringResource(R.string.just_now) else DateUtils.getRelativeTimeSpanString(time, System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS).toString()

@Composable
fun clock(seconds: Long): String = android.text.format.DateFormat.getTimeFormat(LocalContext.current).format(Date(seconds * 1000))

@Composable
fun day(seconds: Long): String = android.text.format.DateFormat.getMediumDateFormat(LocalContext.current).format(Date(seconds * 1000))
