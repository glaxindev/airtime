# Putting the website online

The website is a folder of plain files. It needs no server program and no database.

## Build

```sh
cd web
npm ci
npm run apk      # Optional: puts the TV app beside the site, for "Download for TV"
npm run build    # Makes web/dist
```

`npm run apk` takes the release APK from `android`, so [make that first](RELEASE.md). Never offer an APK signed with the debug key. Without this step the Install App page says that this copy of the site holds no TV app.

| Setting (environment variable) | Meaning |
| --- | --- |
| `VITE_INCLUDE_FREE_CHANNELS=false` | Leaves out the Free channels card |
| `APK_URL=https://…` | With `npm run apk`: the button leads to this address, such as a GitHub release, and no copy of the APK is made |

## Hosts

Any host for static files works: upload `web/dist`. Addresses use `#`, so no rewrite rules are needed. The site must be at the root of its address, not in a subfolder.

- **Vercel:** import the GitHub repository, set **Root Directory** to `web`, and leave "Include files outside the root directory" on, because the site uses `shared`. `web/vercel.json` sets the rest. The APK is not in git, so the button leads to the GitHub release that `web/public/airtime-tv.json` names. Publish that release first. Builds on Vercel also count visits with Web Analytics and Speed Insights, once both are turned on in the project. If you run your own copy there, say so in its privacy text.
- **Cloudflare Pages, Netlify:** `dist/_headers` is read by itself. Cloudflare refuses files over 25 MiB. The APK is about 9 MB.
- **Your own nginx or Caddy:** set the headers from `web/public/_headers`, and serve `.apk` as `application/vnd.android.package-archive`.

Use HTTPS. Installing the site as an app and opening it without internet need it.

## HTTPS and providers without it

A page on `https://` may only load `https://` sources and streams. That is a rule of every browser, and Airtime never asks anyone to turn it off. Airtime tries the secure address by itself, and explains when there is none. The provider must also allow other websites to read its answers (CORS). The TV app has neither limit.

## On your own computer

A page from your own computer over `http://` may load `http://` sources:

```sh
cd web
npm ci && npm run build
npm run preview      # http://localhost:4173
```

## Check after going online

1. The first page opens, and Free channels plays something.
2. **Install App**, then **Download for TV**: the file arrives and its SHA-256 is the one in `airtime-tv.json` on the same site.
3. Turn the internet off and open the page again. Your lists are still there.
