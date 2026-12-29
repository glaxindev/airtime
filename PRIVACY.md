# Privacy

Last changed: 29 December 2026. This covers the Airtime TV app and the Airtime website.

**The TV app sends nothing to the people who make Airtime.** The website counts visits, as described below. Neither has an account, advertising or crash reports, and neither ever tells us your sources or what you watch.

## What stays on your device

- Your sources, with their addresses and logins.
- The lists your sources send, your favourites, recent channels, and how far you watched.
- Your settings.

On the TV, logins and your lists are encrypted with a key kept by Android. The app takes no part in Android's cloud backup.

In a browser, everything is kept in the browser's own storage. That is not a secure vault: someone who uses the same browser profile can open it. Do not save a login on a shared computer.

## Who Airtime talks to

- **Your sources.** Airtime sends your login to the server you entered, as that server expects, and loads lists, pictures and video from the addresses it gives. Those servers see your internet address and what you watch. Their own privacy rules apply. When a source is marked "Not encrypted", others on the same network can read what is sent.
- **The Free channels list.** Only while that card is there: the list comes from GitHub, and each channel comes from its broadcaster.
- **The website's host,** Vercel, which sees your internet address when it sends you the page, like any website. Airtime sets no cookies.

## Visits to the website

The website at airtime.umair.sh uses Vercel Web Analytics and Speed Insights, to see how many people visit and whether pages are fast. They use no cookies. For each page they send:

- the name of the page, such as "live" or "settings", never which source, channel or title is open;
- the website you came from;
- how fast the page loaded and answered, which part of the page that was measured on, and the kind of connection.

Vercel works out the country, browser and kind of device from the request. [Vercel's own privacy notice](https://vercel.com/docs/analytics/privacy-policy) explains the rest. A content blocker can stop both, and Airtime works the same without them.

The TV app, and copies of the website that others run elsewhere, have none of this.

## Setup by phone

The TV opens a small page on your home network while the setup screen is shown. What you type is encrypted between phone and TV, with a key that is only in the code on the TV. The TV asks before it accepts anything. Nothing goes over the internet.

## Backups

You choose when to make one. The file holds your logins and is encrypted with your passphrase. Nobody can recover it without that passphrase.

## Deleting

Remove a source to delete its login, lists, favourites and history. Uninstalling the TV app, or clearing the website's data in the browser, deletes everything.

## Permissions on the TV

Internet and network state, to play streams. Local network (Android 17 and newer), for setup by phone and for servers in your home.

## Contact

Open an issue in this repository. Never put a login or a playlist address in it.
