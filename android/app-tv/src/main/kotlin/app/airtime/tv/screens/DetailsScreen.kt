package app.airtime.tv.screens

import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.airtime.database.ItemRow
import app.airtime.database.ProgressRow
import app.airtime.design.Badge
import app.airtime.design.Button
import app.airtime.design.Icon
import app.airtime.design.Item
import app.airtime.design.LocalFocusMemory
import app.airtime.design.Placeholder
import app.airtime.design.Progress
import app.airtime.design.R.drawable as Pic
import app.airtime.design.Radius
import app.airtime.design.Text
import app.airtime.design.Type
import app.airtime.design.glass
import app.airtime.model.Details
import app.airtime.model.Episode
import app.airtime.model.ItemType
import app.airtime.model.Problem
import app.airtime.model.SourceException
import app.airtime.tv.AppModel
import app.airtime.tv.LocalTop
import app.airtime.tv.R
import app.airtime.tv.SourceModel
import app.airtime.tv.Watch
import kotlinx.coroutines.launch

/** A movie, or a series with its seasons and episodes. */
@Composable
fun DetailsScreen(app: AppModel, source: SourceModel, item: ItemRow) {
    val series = item.type == ItemType.Series
    var details by remember { mutableStateOf<Details?>(null) }
    var episodes by remember { mutableStateOf<List<Episode>?>(null) }
    var problem by remember { mutableStateOf<Problem?>(null) }
    var round by remember { mutableIntStateOf(0) }
    val favourites by source.favourites.collectAsStateWithLifecycle()
    val favourite = source.isFavourite(item, favourites)
    val mine by remember { app.db.user().progress(source.id, item.type, item.providerId) }.collectAsStateWithLifecycle(emptyList())
    LaunchedEffect(round) {
        problem = null
        if (series) try { app.repo.series(source.id, item).let { details = it.details; episodes = it.episodes } } catch (e: SourceException) { problem = e.problem } else details = source.detailsOf(item)
    }
    val top = LocalTop.current
    LaunchedEffect(top, details) { if (top) { app.backdrop.deep = false; app.picture = (details?.backdrop ?: item.logo) to item.name } }

    val last = mine.maxByOrNull { it.updated }
    val open = last?.takeIf { !it.watched && it.seconds > 10 }
    val list = episodes.orEmpty()
    // The episode to play next: the one that was left, or the one after the last watched.
    val upNext = if (!series) null else last?.let { p -> list.indexOfFirst { it.id == p.episodeId }.takeIf { it >= 0 }?.let { list.getOrNull(if (p.watched) it + 1 else it) } } ?: list.firstOrNull()
    fun play(episode: Episode?, from: Int) = app.play(Watch(source, item, episodes = list, firstEpisode = episode, startSeconds = from))
    fun secondsOf(e: Episode) = mine.firstOrNull { it.episodeId == e.id }?.takeIf { !it.watched && it.seconds > 10 }?.seconds ?: 0

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.padding(start = 48.dp, top = 48.dp, bottom = 54.dp).width(if (series) 420.dp else 760.dp).fillMaxHeight(), Arrangement.Bottom) {
            Text(item.name, style = if (item.name.length > 24) Type.hero.copy(fontSize = Type.player.fontSize * 1.1f, lineHeight = Type.player.lineHeight * 1.1f) else Type.hero, maxLines = 3)
            Row(Modifier.padding(vertical = 9.dp), Arrangement.spacedBy(9.dp), Alignment.CenterVertically) {
                Text(listOfNotNull(
                    details?.genre?.ifBlank { null } ?: stringResource(if (series) R.string.series else R.string.movie), details?.released?.take(4)?.takeIf { it.length == 4 && it.all(Char::isDigit) },
                    details?.seconds?.takeIf { it >= 60 }?.let { length(it) }, episodes?.maxOfOrNull { it.season }?.let { androidx.compose.ui.res.pluralStringResource(R.plurals.seasons, it, it) },
                ).joinToString(", "), style = Type.caption, maxLines = 1)
                (details?.rating ?: item.rating)?.takeIf { it > 0 }?.let { Badge("%.1f".format(it)) }
            }
            Box(Modifier.heightIn(min = if (details == null) 38.dp else 0.dp, max = 95.dp).width(400.dp)) { details?.plot?.ifBlank { null }?.let { Text(it, maxLines = if (series) 5 else 4) } }
            details?.cast?.ifBlank { null }?.let { Text(stringResource(R.string.with_cast, it), Modifier.padding(top = 8.dp).width(400.dp), Type.caption, dim = true, maxLines = 1) }
            if (open != null) {
                val left = (open.length - open.seconds).coerceAtLeast(60)
                Row(Modifier.padding(top = 12.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                    Progress(open.seconds / open.length.coerceAtLeast(1).toFloat(), Modifier.width(180.dp))
                    Text(stringResource(R.string.time_left, length(left)), style = Type.caption, dim = true)
                }
            }
            Row(Modifier.padding(top = 17.dp), Arrangement.spacedBy(14.dp)) {
                val label = when {
                    series && upNext != null -> stringResource(R.string.play_episode, upNext.season, upNext.number)
                    open != null -> stringResource(R.string.resume)
                    else -> stringResource(R.string.play)
                }
                Button(label, { if (series) upNext?.let { play(it, secondsOf(it)) } else play(null, open?.seconds ?: 0) }, icon = Pic.ic_play, requester = LocalFocusMemory.current.first)
                if (!series && open != null) Button(stringResource(R.string.from_start), { play(null, 0) }, icon = Pic.ic_rotate_ccw)
                Button(stringResource(if (favourite) R.string.in_favourites else R.string.favourite), { source.toggleFavourite(item) }, icon = if (favourite) Pic.ic_check else Pic.ic_plus)
                if (!series) {
                    val watched = last?.watched == true
                    Button(stringResource(if (watched) R.string.not_watched else R.string.watched), { source.scope.launch { app.repo.setWatched(source.id, item, "", !watched) } }, icon = if (watched) Pic.ic_eye_off else Pic.ic_eye)
                }
            }
        }
        if (series) Box(Modifier.align(Alignment.CenterEnd).padding(end = 24.dp, top = 24.dp, bottom = 24.dp).width(400.dp).fillMaxHeight().glass(Radius.panel, dark = true)) {
            val now = problem
            when {
                now != null -> Column(Modifier.padding(24.dp), Arrangement.spacedBy(6.dp)) {
                    Text(stringResource(R.string.cannot_load), style = Type.row)
                    Text(stringResource(problemText(now)), dim = true)
                    Button(stringResource(R.string.try_again), { round++ }, Modifier.padding(top = 10.dp), Pic.ic_refresh_cw)
                }
                episodes == null -> Column(Modifier.padding(20.dp), Arrangement.spacedBy(16.dp)) { repeat(6) { Placeholder(Modifier.fillMaxWidth().height(44.dp), 10.dp) } }
                list.isEmpty() -> Text(stringResource(R.string.no_episodes), Modifier.padding(24.dp), dim = true)
                else -> Episodes(list, upNext, mine, { play(it, secondsOf(it)) }) { e, watched -> source.scope.launch { app.repo.setWatched(source.id, item, e.id, watched) } }
            }
        }
    }
}

@Composable
private fun Episodes(all: List<Episode>, upNext: Episode?, progress: List<ProgressRow>, onPlay: (Episode) -> Unit, onWatched: (Episode, Boolean) -> Unit) {
    val seasons = remember(all) { all.map { it.season }.distinct() }
    var season by remember(all) { mutableIntStateOf(upNext?.season ?: seasons.first()) }
    val tabs = remember(all) { Lines() }
    Column(Modifier.fillMaxSize()) {
        if (seasons.size > 1) LazyRow(Modifier.fillMaxWidth().padding(top = 12.dp).focusProperties { onEnter = { tabs.focus(seasons.indexOf(season)) } }.focusGroup(), rememberLazyListState(maxOf(0, seasons.indexOf(season) - 1)), contentPadding = PaddingValues(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            itemsIndexed(seasons) { i, s -> Item({ season = s }, Modifier.width(96.dp), requester = tabs.line(i), selected = s == season, onFocus = { season = s }) { Text(stringResource(R.string.season, s), Modifier.weight(1f), Type.button.copy(textAlign = androidx.compose.ui.text.style.TextAlign.Center), maxLines = 1) } }
        } else Text(stringResource(R.string.episodes), Modifier.padding(start = 24.dp, top = 20.dp), Type.row)
        val shown = all.filter { it.season == season }
        val lines = remember(season) { Lines() }
        var at by remember(season) { mutableIntStateOf(shown.indexOfFirst { it.id == upNext?.id }.coerceAtLeast(0)) }
        key(season) {
            CompositionLocalProvider(LocalBringIntoViewSpec provides with(LocalDensity.current) { remember { LookAhead(66.dp.toPx()) } }) {
                LazyColumn(Modifier.fillMaxSize().padding(top = 8.dp).focusProperties { onEnter = { lines.focus(at) } }.focusGroup(), rememberLazyListState(maxOf(0, at - 2)), PaddingValues(start = 12.dp, end = 12.dp, bottom = 12.dp, top = 4.dp)) {
                    itemsIndexed(shown, { _, e -> e.id }) { i, e ->
                        val mine = progress.firstOrNull { it.episodeId == e.id }
                        Item({ onPlay(e) }, height = 62.dp, requester = lines.line(i), onFocus = { at = i }, onHold = { onWatched(e, mine?.watched != true) }, status = if (mine?.watched == true) stringResource(R.string.watched) else null) {
                            Text("${e.number}", Modifier.width(24.dp), Type.row, dim = true)
                            Column(Modifier.weight(1f), Arrangement.spacedBy(2.dp)) {
                                Text(e.name.ifBlank { stringResource(R.string.episode, e.number) }, style = Type.button, maxLines = 1)
                                (e.plot?.ifBlank { null } ?: e.seconds?.takeIf { it >= 60 }?.let { length(it) })?.let { Text(it, style = Type.caption, dim = true, maxLines = 1) }
                            }
                            if (mine?.watched == true) Icon(Pic.ic_check) else if (mine != null && mine.seconds > 10) Progress(mine.seconds / mine.length.coerceAtLeast(1).toFloat(), Modifier.width(34.dp), height = 3.dp)
                        }
                    }
                }
            }
        }
    }
}
