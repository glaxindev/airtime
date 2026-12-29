package app.airtime.tv

import android.view.KeyEvent
import org.junit.Assert.assertTrue
import org.junit.Test

/** Providers that misbehave, and the player's less used options. */
class TroubleTest : Remote() {
    private fun fill(label: String, text: String) { expectFocus(label); press(OK); pause(500); type(text); press(KeyEvent.KEYCODE_ENTER) }
    /** Opens the first channel. */
    private fun playFirst() { expectFocus("Play"); press(UP, RIGHT); expectFocus("Live", 12); press(DOWN); expectFocus("Harbor One", 12); press(OK) }
    private fun choose(label: String) { repeat(9) { if (focus()?.contains(label) != true) press(DOWN) }; expectFocus(label); press(OK) }

    @Test fun refusedAccountsSayWhy() {
        launch()
        expectFocus("Free channels"); press(RIGHT, OK)
        fill("Server address", BuildConfig.TEST_SERVER); fill("Username", "expired"); fill("Password", "demo"); fill("Name", "Old")
        expectFocus("Add source"); press(OK); expect("This account has expired."); shot("add_expired")
        for ((user, words) in listOf("banned" to "blocked", "broken" to "does not answer like a provider")) {
            press(UP, UP, UP); expectFocus("Username"); press(OK); pause(500); repeat(10) { test.sendKeyDownUpSync(KeyEvent.KEYCODE_DEL) }; type(user); press(KeyEvent.KEYCODE_ENTER); expectFocus("Password"); press(DOWN); expectFocus("Name"); press(DOWN)
            expectFocus("Add source"); press(OK); expect(words)
        }
    }

    @Test fun accountExpiresWhileWatching() {
        launch("lapsing")
        playFirst()
        expect("Your account has expired", 40); expectFocus("Go to Sources"); shot("help_expired")
        press(OK); expectFocus("lapsing")
    }

    @Test fun oddAndSlowProviders() {
        launch("messy"); expect("Harbor News", 20); shot("messy")
        assertTrue("focus must not vanish", focus() != null)
        close()
        launch("slow"); expectFocus("Play", 40)
        close()
        launch("redirect"); expectFocus("Play", 40)
    }

    @Test fun soundAndSubtitles() {
        launch("demo")
        expectFocus("Play")
        press(UP, RIGHT, RIGHT); expect("Salt Harbor"); press(DOWN); expectFocus("Play"); press(DOWN); expectFocus("Salt Harbor")
        press(RIGHT, RIGHT, RIGHT, RIGHT); expectFocus("The Quiet Summit"); press(OK); expectFocus("Play"); press(OK); pause(4000)
        hold(OK); expect("Picture size"); choose("Subtitles"); expect("Off"); shot("subtitles"); press(DOWN, OK); pause(2500); shot("subtitles_on")
        hold(OK); choose("Sound"); shot("sound"); press(DOWN, OK); pause(1500)
        hold(OK); choose("Subtitles"); assertTrue("the chosen subtitles must be marked", focus()?.contains("Off") != true); press(UP); expectFocus("Off"); press(OK)
        press(BACK); expectFocus("Resume")
    }

    @Test fun anotherPlayerAsksFirst() {
        launch("demo")
        playFirst(); pause(2500)
        hold(OK); choose("Open in another player"); expect("may contain your username"); expectFocus("Cancel"); shot("other_player")
        press(OK); assertTrue("the channel keeps playing", !shows("Open in another player"))
        press(BACK); expectFocus("Harbor One")
    }

    @Test fun newChannelsWait() {
        launch("growing")
        expectFocus("Play")
        press(UP); repeat(6) { press(RIGHT) }; expectFocus("Settings"); press(OK); expectFocus("General"); press(DOWN); expectFocus("This source")
        press(RIGHT); repeat(6) { if (focus()?.contains("new channels", true) != true) press(DOWN) }; shot("hold_new"); press(OK); pause(600)
        repeat(6) { if (focus()?.contains("Refresh now") != true) press(UP) }; expectFocus("Refresh now"); press(OK); pause(4000)
        press(BACK); expectFocus("Settings"); repeat(5) { press(LEFT) }; expectFocus("Live"); press(DOWN); expectFocus("Harbor One"); press(LEFT); expectFocus("All channels"); expect("New, 2"); shot("new_channels")
        press(DOWN); expectFocus("New, 2"); expect("Ember Drama"); hold(OK); expectFocus("Add all to my channels"); press(OK); expectGone("New, 2")
    }
}
