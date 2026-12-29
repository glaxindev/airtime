package app.airtime.tv

import kotlinx.serialization.json.put
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** What Airtime remembers: progress, hidden channels, the last source and backups. */
class KeepTest : Remote() {
    private fun openSettings() { press(UP); expectFocus("Home"); repeat(6) { press(RIGHT) }; expectFocus("Settings"); press(OK); expectFocus("General") }

    @Test fun resumesAfterRestart() {
        launch("demo")
        expectFocus("Play")
        openSettings(); press(RIGHT); expectFocus("Open my last source"); press(OK); expect("On")
        press(BACK); expectFocus("Settings"); press(LEFT, LEFT, LEFT, LEFT); expectFocus("Movies"); expect("Salt Harbor")
        press(DOWN); expectFocus("Play"); press(RIGHT, RIGHT); expectFocus("All movies"); press(OK); expectFocus("Salt Harbor")
        press(DOWN, RIGHT, RIGHT); expectFocus("Neon Rain"); press(OK); expectFocus("Play"); press(OK)
        pause(13000); press(BACK); expectFocus("Resume"); expect("left"); shot("resume")
        close()
        launch()
        expectFocus("Play"); expect("Continue watching", 12); expect("Neon Rain"); shot("continue")
        press(BACK); activityState { assertTrue("Back on Home leaves when the last source opens by itself", it != androidx.lifecycle.Lifecycle.State.RESUMED) }
    }

    @Test fun nextEpisode() {
        launch("demo")
        expectFocus("Play")
        press(UP, RIGHT, RIGHT, RIGHT); expect("Copper Street")
        press(DOWN, DOWN, RIGHT); expectFocus("Night Ferry"); press(OK); expectFocus("Play season 1, episode 1"); press(OK)
        expect("Season 1, episode 1"); expect("Season 1, episode 2", 60); shot("next_episode")
        press(BACK); expectFocus("Play season 1, episode 2")
    }

    @Test fun emptyFavouritesCanBeLeft() {
        launch("demo")
        expectFocus("Play")
        press(UP, RIGHT); expectFocus("Live"); press(DOWN); expectFocus("Harbor One")
        press(LEFT); expectFocus("All channels"); repeat(6) { if (focus()?.contains("Favourites") != true) press(UP) }
        expectFocus("Favourites"); expect("No favourites yet"); press(RIGHT); expectFocus("Favourites")
        press(UP); expectFocus("Live"); press(LEFT); expectFocus("Home"); press(RIGHT); expectFocus("Live"); expect("No favourites yet")
        press(DOWN); expectFocus("Favourites"); press(DOWN); expectFocus("Recent"); expect("Nothing")
        press(DOWN); expectFocus("All channels"); press(RIGHT); expectFocus("Harbor One")
    }

    @Test fun hiddenChannelComesBack() {
        launch("demo")
        expectFocus("Play")
        press(UP, RIGHT); expectFocus("Live"); press(DOWN); expectFocus("Harbor One"); press(DOWN); expectFocus("Lantern")
        hold(OK); expect("Hide this channel"); repeat(6) { if (focus()?.contains("Hide this channel") != true) press(DOWN) }
        expectFocus("Hide this channel"); press(OK); expectGone("Lantern"); assertTrue("focus must not vanish", focus() != null); expectFocus("Northlight"); expect("News, 3"); shot("hidden")
        press(UP, UP); expectFocus("Live"); repeat(5) { press(RIGHT) }; expectFocus("Settings"); press(OK); expectFocus("General"); press(DOWN, DOWN, DOWN); expectFocus("Hidden channels"); expect("Lantern"); shot("settings_hidden")
        press(RIGHT); expectFocus("Lantern"); press(OK); expect("No hidden channels")
        press(BACK); expectFocus("Settings"); press(LEFT, LEFT, LEFT, LEFT, LEFT); expectFocus("Live"); expect("Lantern")
    }

    @Test fun backupBringsFavouritesBack() {
        launch("demo")
        expectFocus("Play")
        press(RIGHT); expectFocus("Favourite"); press(OK); expect("Favourite channels")
        openSettings(); press(DOWN, DOWN, DOWN, DOWN); expectFocus("Backup"); shot("settings_backup")
        press(RIGHT); expectFocus("Save a backup"); press(OK); expect("Scan with your phone"); expect(":8123")
        val phone = Phone(find(Regex("[0-9A-Z]{4}-[0-9A-Z]{4}-[0-9A-Z]{4}")))
        phone.send("hello"); phone.send("backup") { put("passphrase", "a long secret") }
        expectFocus("Allow"); press(OK); assertEquals("done", phone.wait())
        val file = phone.send("take").file
        close(); clean()
        launch()
        expectFocus("Free channels"); repeat(4) { press(RIGHT); pause(150) }
        expectFocus("Use your phone"); press(OK); expect("Scan with your phone"); expect(":8123")
        val next = Phone(find(Regex("[0-9A-Z]{4}-[0-9A-Z]{4}-[0-9A-Z]{4}")))
        next.send("hello"); next.send("restore", file) { put("passphrase", "a long secret") }
        expect("Restore this backup?"); expectFocus("Allow"); press(OK); assertEquals("done", next.wait()); expect("Your backup is restored"); shot("restored")
        pause(500); press(BACK); pause(700); if (!shows("Choose where to watch")) press(BACK)
        expect("Choose where to watch"); expect("demo"); pause(700); assertTrue("focus must not vanish", focus() != null)
        repeat(3) { press(RIGHT); pause(150) }; expectFocus("M3U file"); repeat(3) { press(LEFT); pause(150) }
        expectFocus("demo"); press(OK); expectFocus("Play"); expect("Favourite channels", 12); shot("restored_home")
    }
}
