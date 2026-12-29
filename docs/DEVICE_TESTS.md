# Device tests

Everything here needs a real device. It has only been run on emulators with Android 7, 14 and 16 so far.

| File | For |
| --- | --- |
| `android/app-tv/build/outputs/apk/release/app-tv-release.apk` | Parts 1, 2, 7 and 8. The app as people get it |
| `android/app-tv/build/outputs/apk/debug/app-tv-debug.apk` | Parts 3 to 6. It also holds the test screens and ten format clips. It is slower, so do not judge speed with it |

Uninstall one before installing the other. This deletes your sources, so save a backup first.

## 1. Install

**Either by USB stick:** copy the app file to a stick, open it on the TV with a file manager, and allow installing from that app when asked.

**Or over Wi-Fi:** on the TV open Settings, System, About, and press OK on the build number seven times. Then in Developer options turn on USB debugging or Wireless debugging. In PowerShell, using the TV's address:

    & "$env:LOCALAPPDATA\Android\Sdk\platform-tools\adb.exe" connect TV-ADDRESS:5555
    & "$env:LOCALAPPDATA\Android\Sdk\platform-tools\adb.exe" install -r "D:\Airtime IPTV\android\app-tv\build\outputs\apk\release\app-tv-release.apk"

Newer versions ask you to pair first: `adb pair ADDRESS:PORT`, with the code shown on the TV. Turn debugging off when finished.

## 2. The app itself (most useful now)

Install the release file, then go through this with the TV's own remote. Note anything that feels slow, small or lost.

1. Open Airtime. Is it on screen within two seconds?
2. Open **Free channels**. Move through Home in all directions. Is it always clear what is chosen? Is the movement smooth?
3. Go to **Live**. Change categories quickly and press Right at once. The first channel should be chosen.
4. Rest on a channel. The preview should start without sound. Press OK: the same picture should fill the screen, with sound.
5. In the player: Up and Down change the channel, Left opens the list, Right shows the programme, OK shows the controls, holding OK shows the options. Is a new channel there within two seconds?
6. Press Back several times. Each press should go one step back, to the item you came from.
7. **Add source**, then **Use your phone**. Scan the code with a phone on the same Wi-Fi. Add your own source there. Android 17 asks about devices on your network: allow it.
8. In **Movies**, start something, leave after a minute, close Airtime and open it again. It should be under Continue watching.
9. **Settings, Backup**: save a backup to your phone and restore it.
10. If you can: sit three metres away. Is every text readable? Does a soundbar still get Dolby sound?

## 3. Diagnostics (debug file)

The test screens are under **Settings, About, Device check**.

1. Open Airtime from the TV's app row. Check that the icon or banner looks right.
2. In Device check, move to "Airtime 0.1.0" at the bottom right and **hold OK**.
3. Take a photo of the whole screen.
4. Press OK on "Press OK to test your remote". Press Up, Down, Left, Right, OK, Channel up and down, Play/Pause, Menu, Info, Guide, the colour buttons and the numbers. The list shows the last six, so take a photo every six. Hold OK once and check it says "held".
5. Press Back twice to finish.

## 4. Formats (no network needed)

Open "MPEG-2 with MP2", then press Down for each next one. For each, note:

- a moving picture, with the bar at the bottom gliding smoothly
- sound (a tone), in time with the picture
- the lines "Picture", "Sound" and "Health". "Output" says "passed through" when a soundbar or receiver does the decoding.

In "Two languages, two subtitles", Left changes the sound and Right changes the subtitles.

## 5. Live streams

The three "Internet" streams work on any connection. The "Test server" ones need the computer and the TV on the same network:

1. On the computer: `node shared/test-streams/server.mjs`
2. In the app, "Change address" should show the `http://192.168...` address the server printed.
3. Windows may block the TV. To allow only port 8090, only from your own network, run in an **administrator** PowerShell:

       New-NetFirewallRule -DisplayName "Airtime test server" -Direction Inbound -Protocol TCP -LocalPort 8090 -RemoteAddress LocalSubnet -Action Allow

   and to remove it afterwards:

       Remove-NetFirewallRule -DisplayName "Airtime test server"

4. Open Harbor One. Press Up and Down several times. Each change should show a picture within about two seconds.
5. Leave Harbor One playing for 10 minutes. Stalls should stay at 0 or close to it.
6. Turn the TV's Wi-Fi off for five seconds while it plays. Note what happens.
7. Press Home, then open Airtime again. It should start playing by itself.

## 6. Library

The first two buttons need the test server from step 5. "Free channels" needs only the internet.

1. In Device check, open Library.
2. Choose "50,000 items". Write down the line that appears when it finishes, for example "50000 items in 14.1 s, first rows after 0.3 s". While it runs, move around the list and check it stays smooth.
3. Open Search, type `harbor`, press Back to close the keyboard, then press Down. Write down the "results in" time.
4. Open a result. It should play.
5. Choose "Free channels" and open a few. Some public channels are offline or limited to one country.

## 7. Things no emulator can show

1. **Your own provider.** Add it as Xtream login, and once as M3U link. Do the numbers of channels, movies and series look right? Do a channel, a movie and an episode play?
2. **Long playback.** Leave a channel on for two hours. Note stalls, and whether sound and picture stay together.
3. **TalkBack.** Turn it on under Settings, Accessibility. Go from Sources to a playing channel with your eyes closed.
4. **Another player.** With VLC installed, hold OK while a film plays and choose Open in another player.
5. **Android 17 only.** Open Use your phone. The TV asks about devices on your network. Choose "Don't allow" once: Airtime should explain it and offer to ask again.
6. **Update.** Install a newer version over the old one. Sources and favourites must stay.

## 8. Comparison with other players

The brief asks for this. Install three players you know on the same device, with the same source, from Google Play. Measure each one three times with a phone's stopwatch and write down the middle value. Restart the TV before each player.

| | Airtime | Player A | Player B | Player C |
| --- | --- | --- | --- | --- |
| Opening, until a list can be used | | | | |
| Loading the source, until channels show | | | | |
| Changing the channel, until a picture | | | | |
| Memory while playing (`adb shell dumpsys meminfo PACKAGE`, TOTAL PSS) | | | | |
| Presses from opening to your favourite channel playing | | | | |

Where Airtime is slower or needs more presses, that is the next thing to fix.

## Please send back

The Android version of each device, the diagnostics photos, and any format or button that failed.
