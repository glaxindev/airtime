# Device tests: Phases 1 and 2

Everything here needs a real device. It has only been run on Google TV emulators with Android 14 and 16 so far.

App file: `android/app-tv/build/outputs/apk/release/app-tv-release.apk`. It contains the ten format clips, so most tests need no network.

## 1. Install

**Either by USB stick:** copy the app file to a stick, open it on the TV with a file manager, and allow installing from that app when asked.

**Or over Wi-Fi:** on the TV open Settings, System, About, and press OK on the build number seven times. Then in Developer options turn on USB debugging or Wireless debugging. In PowerShell, using the TV's address:

    & "$env:LOCALAPPDATA\Android\Sdk\platform-tools\adb.exe" connect TV-ADDRESS:5555
    & "$env:LOCALAPPDATA\Android\Sdk\platform-tools\adb.exe" install -r "D:\Airtime IPTV\android\app-tv\build\outputs\apk\release\app-tv-release.apk"

Newer versions ask you to pair first: `adb pair ADDRESS:PORT`, with the code shown on the TV. Turn debugging off when finished.

## 2. Diagnostics (the most useful result)

1. Open Airtime from the TV's app row. Check that the icon or banner looks right.
2. Move to "Airtime 0.1.0" at the bottom right and **hold OK**.
3. Take a photo of the whole screen.
4. Press OK on "Press OK to test your remote". Press Up, Down, Left, Right, OK, Channel up and down, Play/Pause, Menu, Info, Guide, the colour buttons and the numbers. The list shows the last six, so take a photo every six. Hold OK once and check it says "held".
5. Press Back twice to finish.

## 3. Formats (no network needed)

Open "MPEG-2 with MP2", then press Down for each next one. For each, note:

- a moving picture, with the bar at the bottom gliding smoothly
- sound (a tone), in time with the picture
- the lines "Picture", "Sound" and "Health". "Output" says "passed through" when a soundbar or receiver does the decoding.

In "Two languages, two subtitles", Left changes the sound and Right changes the subtitles.

## 4. Live streams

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

## 5. Library (Phase 2)

The first two buttons need the test server from step 4. "Free channels" needs only the internet.

1. On the first screen, open Library.
2. Choose "50,000 items". Write down the line that appears when it finishes, for example "50000 items in 14.1 s, first rows after 0.3 s". While it runs, move around the list and check it stays smooth.
3. Open Search, type `harbor`, press Back to close the keyboard, then press Down. Write down the "results in" time.
4. Open a result. It should play.
5. Choose "Free channels" and open a few. Some public channels are offline or limited to one country.

## Please send back

The Android version of each device, the diagnostics photos, and any format or button that failed.
