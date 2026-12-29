package app.airtime.tv

import app.airtime.model.text
import kotlinx.serialization.json.put
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SetupTest : Remote() {
    private val server = BuildConfig.TEST_SERVER

    /** Opens the text line, types, and moves on the way the remote does. */
    private fun fill(label: String, text: String) { expectFocus(label); press(OK); pause(500); type(text); press(android.view.KeyEvent.KEYCODE_ENTER) }

    @Test fun addLoginByHand() {
        launch()
        expectFocus("Free channels")
        press(RIGHT); expectFocus("Add source")
        press(OK); expectFocus("Provider login"); shot("add_source")
        press(RIGHT)
        fill("Server address", server); fill("Username", "demo"); fill("Password", "wrong"); fill("Name", "Living room")
        expectFocus("Add source"); shot("add_filled")
        press(OK); expect("The username or password is not right."); shot("add_wrong")
        press(UP, UP); expectFocus("Password")
        press(OK); pause(500); repeat(5) { test.sendKeyDownUpSync(android.view.KeyEvent.KEYCODE_DEL) }; type("demo"); press(android.view.KeyEvent.KEYCODE_ENTER, DOWN); expectFocus("Add source")
        press(OK); expect("Living room is ready"); expectFocus("Launch"); shot("added")
        press(OK); expectFocus("Play"); expect("Harbor One")
        press(BACK); expectFocus("Living room")
        hold(OK); expectFocus("Launch"); press(DOWN); expectFocus("Edit"); press(OK); expectFocus("Server address"); expect("Favourites and progress stay"); shot("edit")
        press(BACK); expectFocus("Living room")
        hold(OK); press(DOWN, DOWN); expectFocus("Remove"); press(OK); expectFocus("Keep it"); expect("Remove Living room?"); shot("remove")
        press(DOWN, OK); expectGone("Living room")
        assertTrue("focus must not vanish", focus() != null)
    }

    @Test fun pastedLinkBecomesLogin() {
        launch()
        expectFocus("Free channels")
        press(RIGHT, OK); expectFocus("Provider login")
        press(DOWN); expectFocus("Playlist link"); press(RIGHT); expectFocus("Playlist link")
        press(OK); pause(500); type("$server/get.php?username=demo&password=demo"); expect("This link holds a provider login"); shot("add_found")
        assertTrue(shows("demo"))
    }

    @Test fun phoneSetup() {
        launch()
        expectFocus("Free channels")
        press(RIGHT, OK); expectFocus("Provider login")
        press(DOWN, DOWN, DOWN); if (focus()?.contains("phone") != true) press(UP)
        expectFocus("Use your phone"); press(OK); expect("Scan with your phone"); expectFocus("Type on the TV"); expect(":8123"); shot("phone")
        val phone = Phone(find(Regex("[0-9A-Z]{4}-[0-9A-Z]{4}-[0-9A-Z]{4}")))
        assertTrue(phone.send("hello").data.text("name")!!.isNotEmpty())
        expect("Continue on your phone")

        phone.send("login") { put("name", "From phone"); put("server", server); put("username", "demo"); put("password", "nope") }
        expect("Add this source?"); expect("From phone"); expectFocus("Allow"); shot("phone_ask")
        press(OK); assertEquals("failed", phone.wait()); assertEquals("The username or password is not right.", phone.last)

        phone.send("login") { put("name", "From phone"); put("server", server); put("username", "demo"); put("password", "demo") }
        expectFocus("Allow"); press(RIGHT, OK); assertEquals("refused", phone.wait())

        phone.send("backup") { put("passphrase", "a long secret") }
        expect("Send a backup to your phone?"); expectFocus("Allow"); press(OK); assertEquals("done", phone.wait())
        val backup = phone.send("take").file
        assertTrue(String(backup).contains("airtime-backup"))
        phone.send("restore", backup) { put("passphrase", "wrong secret") }
        expectFocus("Allow"); press(OK); assertEquals("failed", phone.wait()); assertEquals("The passphrase is not right for this file.", phone.last)

        phone.send("login") { put("name", "From phone"); put("server", server); put("username", "demo"); put("password", "demo") }
        expectFocus("Allow"); press(OK); assertEquals("done", phone.wait())
        expect("From phone is ready"); expectFocus("Launch"); shot("phone_added")
        press(OK); expectFocus("Play")
    }

    @Test fun settingsAndCategories() {
        launch("demo")
        expectFocus("Play")
        press(UP); repeat(6) { press(RIGHT) }; expectFocus("Settings"); press(OK); expectFocus("General"); shot("settings")
        press(RIGHT); expectFocus("Open my last source"); press(OK); expect("On")
        press(OK); press(DOWN); expectFocus("Preview channels")
        press(LEFT); expectFocus("General"); press(DOWN); expectFocus("This source"); expect("Refresh now"); shot("settings_source")
        press(DOWN); expectFocus("Categories"); press(RIGHT, DOWN); expectFocus("News"); shot("settings_categories")
        press(OK); pause(400)
        press(DOWN); expectFocus("Sport"); hold(OK); expectFocus("Move to the top"); press(OK); pause(500)
        press(BACK); expectFocus("Settings"); press(BACK); expectFocus("demo"); press(OK); expectFocus("Play")
        press(UP, RIGHT); expectFocus("Live"); press(DOWN); expectFocus("Harbor One"); press(LEFT); expectFocus("All channels")
        press(DOWN); expectFocus("Sport"); shot("live_sorted")
        repeat(8) { press(DOWN); assertTrue("News must stay hidden", focus()?.startsWith("News") != true) }
    }

    @Test fun helpWhenTheAccountIsInUse() {
        launch("full")
        expectFocus("Play")
        press(UP, RIGHT); expectFocus("Live", 12); press(DOWN); expectFocus("Harbor One", 12); press(OK)
        expect("Another device is likely using your account", 40); expectFocus("Try again"); shot("help")
        press(BACK)
        assertTrue(focus() != null)
    }
}
