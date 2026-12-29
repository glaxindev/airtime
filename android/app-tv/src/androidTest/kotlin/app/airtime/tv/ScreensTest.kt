package app.airtime.tv

import androidx.lifecycle.Lifecycle
import org.junit.Assert.assertTrue
import org.junit.Test

class ScreensTest : Remote() {
    @Test fun homeKeepsItsPlace() {
        launch("demo")
        expectFocus("Play"); shot("home")
        press(DOWN); expectFocus("Harbor One")
        press(RIGHT, RIGHT, RIGHT, RIGHT, RIGHT); expectFocus("Tidal"); shot("home_row")
        press(UP); expectFocus("Play")
        press(DOWN); expectFocus("Tidal")
        press(DOWN); expectFocus("Tidal")
        press(UP, UP); expectFocus("Home")
        press(BACK); expectFocus("demo"); shot("sources")
        press(OK); expectFocus("Play")
    }

    @Test fun livePlayerAndBack() {
        launch("demo")
        expectFocus("Play")
        press(UP, RIGHT); expectFocus("Live"); expect("Lantern")
        press(DOWN); expectFocus("Harbor One")
        press(DOWN, DOWN); expectFocus("Northlight"); shot("live_starting"); pause(2500); shot("live")
        hold(OK); expect("Hide"); pause(1200); shot("live_menu"); press(BACK); expectFocus("Northlight")
        press(LEFT); expectFocus("All channels")
        press(DOWN); expectFocus("News"); expect("Meridian News")
        press(RIGHT); expectFocus("Lantern")
        press(DOWN, OK); expect("Channel 3"); shot("player")
        press(UP); expect("Channel 8")
        press(LEFT); expect("News"); expectFocus("Meridian News"); shot("channel_panel")
        press(BACK); press(RIGHT); expect("Up next"); shot("programme")
        press(BACK); press(OK); expectFocus("Add to favourites"); shot("controls")
        press(OK); expectFocus("Remove from favourites")
        press(BACK); hold(OK); expect("Picture size"); shot("stream_options")
        press(BACK); press(BACK); expectFocus("Meridian News")
        press(LEFT); expectFocus("News")
        press(UP, UP, UP); expectFocus("Favourites"); expect("Meridian News"); expectGone("Lantern")
        hold(OK)
        press(UP); expectFocus("Live")
        press(BACK); expectFocus("demo")
    }

    @Test fun moviesBrowseAndDetails() {
        launch("demo")
        expectFocus("Play")
        press(UP, RIGHT, RIGHT); expect("Salt Harbor"); shot("movies")
        press(DOWN); expectFocus("Play")
        press(RIGHT, RIGHT); expectFocus("All movies")
        press(OK); expectFocus("Salt Harbor"); shot("browse")
        press(DOWN); expectFocus("Low Tide")
        press(RIGHT, RIGHT); expectFocus("Neon Rain")
        press(OK); expectFocus("Play"); expect("courier"); shot("details_movie")
        press(OK); expect("Neon Rain"); pause(2500); press(RIGHT); shot("player_movie")
        press(BACK); expectFocus("Resume")
        press(BACK); expectFocus("Neon Rain")
        press(LEFT, LEFT, LEFT); expectFocus("All movies")
        press(DOWN); expectFocus("Mystery"); expectGone("Neon Rain")
        press(BACK); expectFocus("All movies")
        press(UP); expectFocus("Movies")
    }

    @Test fun seriesAndEpisodes() {
        launch("demo")
        expectFocus("Play")
        press(UP, RIGHT, RIGHT, RIGHT); expect("Copper Street")
        press(DOWN, DOWN, RIGHT); expectFocus("Night Ferry"); shot("series_row")
        press(OK); expectFocus("Play season 1, episode 1"); expect("no captain")
        press(RIGHT, RIGHT); expectFocus("S01E01"); shot("details_series")
        press(DOWN); expectFocus("S01E02")
        press(UP, UP); expectFocus("Season 1")
        press(RIGHT); expectFocus("Season 2"); expect("S02E01")
        press(DOWN, DOWN); expectFocus("S02E02")
        hold(OK); expect("Watched")
        press(OK); expect("Season 2, episode 2")
        press(BACK); expectFocus("S02E02")
        press(BACK); expectFocus("Night Ferry")
    }

    @Test fun searchWhileTyping() {
        launch("demo")
        expectFocus("Play")
        press(UP, RIGHT, RIGHT, RIGHT, RIGHT); expect("Press OK to type")
        press(DOWN); expectFocus("Search channels")
        type("har"); expect("Harbor One"); expect("Salt Harbor", 12)
        press(BACK); shot("search")
        press(DOWN); expectFocus("Harbor One")
        press(DOWN); expectFocus("Salt Harbor")
        press(OK); expectFocus("Play")
        press(BACK); expectFocus("Salt Harbor")
        press(UP, UP); expectFocus("har")
        press(UP); expectFocus("Search")
    }

    @Test fun backLeavesFromSources() {
        launch()
        expectFocus("Free channels"); shot("sources_first")
        press(BACK)
        pause(800)
        activityState { assertTrue(it == Lifecycle.State.DESTROYED || it == Lifecycle.State.CREATED) }
    }
}
