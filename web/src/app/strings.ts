import type { Problem } from "../core/models";

/** Every text the user sees, so other languages can be added later. The words match the TV app. */
export const t = {
  home: "Home", live: "Live", movies: "Movies", search: "Search", sources: "Sources", settings: "Settings", airtime: "Airtime", pages: "Pages", play: "Play", resume: "Resume", favourite: "Favourite", inFavourites: "In favourites",
  addFavourite: "Add to favourites", removeFavourite: "Remove from favourites", tryAgain: "Try again", movie: "Movie", series: "Series",
  fromTo: (a: string, b: string) => `${a} to ${b}`, upNext: "Up next:",
  length: (s: number) => { const m = Math.floor(s / 60); return m >= 60 ? `${Math.floor(m / 60)} h ${m % 60} min` : `${m} min`; },
  cannotLoad: "This list could not be loaded", nothingHere: "Nothing here yet", nothingHereText: "The source sent an empty list. It may be filled later.",
  loaded: (n: number) => `${n.toLocaleString()} loaded so far`,
  oldList: (why: string) => `Showing the last saved list. ${why}`,
  sourcesText: "Choose where to watch from. Each source keeps its own favourites.",
  launch: "Launch", addSource: "Add source", addSourceText: "Choose how your provider gives you access.", options: (name: string) => `Options for ${name}`,
  kinds: { xtream: "Xtream login", m3u: "M3U playlist", free: "Built in" }, free: "Free channels",
  freeText: "Public channels from around the world. Some may be offline or not available in your region.",
  freeCredit: "The Free channels list is made by the Free-TV project on GitHub.",
  expires: (day: string) => `Active until ${day}`, neverExpires: "No end date", connections: (n: number) => (n === 1 ? "1 stream at a time" : `${n} streams at a time`),
  updated: (ago: string) => `Updated ${ago}`, neverUpdated: "Not loaded yet", justNow: "just now", notEncrypted: "Not encrypted",
  ways: {
    login: ["Xtream login", "Server address, username and password. Brings channels, movies, series and the guide."],
    link: ["M3U link", "A playlist address that starts with http and ends in .m3u or .m3u8."],
    file: ["M3U file", "A playlist you saved on this device."],
    free: ["Free channels", "Public channels from around the world, from the Free-TV project."],
  },
  plays: "What this browser plays", streams: "Streams", videoFormats: "Picture", soundFormats: "Sound", playsMore: "Airtime for Android TV plays more: MKV, DASH and RTSP, MPEG-2 video, and MP2, AC-3, DTS and TrueHD sound.",
  edit: "Edit", editSource: "Edit source", save: "Save", saved: (name: string) => `${name} is saved`, editText: "Favourites and progress stay. Airtime finds their channels again at the new address.", fileEditText: "This playlist came from a file. Only its name can change.",
  refresh: "Refresh", remove: "Remove", keep: "Keep it", removeQuestion: (name: string) => `Remove ${name}?`,
  removeText: "Its favourites and watch history in this browser are deleted too. Your account with the provider does not change.",
  favouriteChannels: "Favourite channels", favourites: "Favourites", continueWatching: "Continue watching", onNow: "On now", recentlyAdded: "Recently added",
  scrollLeft: "Show earlier", scrollRight: "Show more",
  recent: "Recent", allChannels: "All channels", allMovies: "All movies", allSeries: "All series", newChannels: "New", newText: "These channels arrived with the last update.", acceptAll: "Add all to my channels", accept: "Add to my channels", hideChannel: "Hide this channel", manageCategories: "Manage categories", categories: "Categories", channels: "Channels", channelNumber: (n: number) => `Channel ${n}`, notInList: "Not in this source now",
  noFavourites: "No favourites yet", noFavouritesText: "Choose the heart next to a channel you like.", noFavouriteTitlesText: "Open something you like, then choose Favourite.", noRecent: "Nothing watched yet", noRecentText: "What you watch shows up here.",
  searchChannels: "Search channels", searchNone: (q: string) => `Nothing found for “${q}”`, searchNoneText: "Try fewer letters or another spelling.",
  preview: "Preview channels", previewText: "Plays the chosen channel here, without sound", watch: "Watch", noProgramme: "No programme details", noProgrammeText: "This channel does not say what is on.",
  pause: "Pause", subtitles: "Subtitles", off: "Off", sound: "Sound track", quality: "Quality", automatic: "Automatic", pictureSize: "Picture size", fit: { contain: "Whole picture", cover: "Fill the screen", fill: "Stretch" },
  moreOptions: "More options", mute: "Mute", unmute: "Turn sound on", volume: "Volume", pip: "Small window", fullScreen: "Full screen", leaveFullScreen: "Leave full screen", back: "Back", close: "Close",
  reconnecting: "Connecting again", position: "Position", nextEpisode: "Next episode", seasonEpisode: (s: number, e: number) => `Season ${s}, episode ${e}`, noEpisodes: "This series has no episodes yet.",
  help: {
    NoInternet: ["This device is not connected to the internet", "Check the connection. Playback starts again by itself when it returns."],
    AccountExpired: ["Your account has expired", "Renew it with your provider, then open the source again."],
    FormatNotSupported: ["Your browser cannot play this format", "Airtime for Android TV plays more formats than a browser can."],
    ConnectionLimit: ["Another device is likely using your account", "Your provider limits how many streams run at once. Stop the other one, wait a few seconds, then try again."],
    Region: ["This is likely not available in your region", "The server refused to send it. Other channels may still work."],
    BrowserBlocked: ["Your browser likely blocks this stream", "The server does not allow websites to play it, or it has no secure address. Airtime for Android TV can play it."],
    ChannelOffline: ["This is likely offline", "Airtime tried several times and the server sent no picture."],
  },
  needsHeaders: "This channel wants details that a browser may not send, so it may only play on Android TV.",
  goSources: "Go to Sources", chooseChannel: "Choose another channel",
  link: "Playlist link", server: "Server address", username: "Username", password: "Password", name: "Name, if you like", chooseFile: "Choose a file", fileText: "Choose an .m3u file on this device. Airtime keeps its own copy.",
  checking: "Checking the source", cancel: "Cancel", fillFields: "Fill in every field first. Only the name can stay empty.",
  foundLogin: "This link holds a provider login, so it was filled in as one. That also brings movies and series.",
  notEncryptedText: "Not encrypted. Others on your network could read this login. Use an https address if your provider has one.",
  storageText: "The login is kept in this browser. That is not a secure vault, so do not save it on a shared computer.",
  secureText: "This website is secure, so it can only load secure (https) addresses. Many providers do not have one. Airtime for Android TV can use them.",
  ready: (name: string) => `${name} is ready`, readyText: "Everything was read without problems.", showPassword: "Show password", hidePassword: "Hide password",
  seasons: (n: number) => (n === 1 ? "1 season" : `${n} seasons`), withCast: (names: string) => `With ${names}`, timeLeft: (time: string) => `${time} left`, playEpisode: (s: number, e: number) => `Play season ${s}, episode ${e}`, fromStart: "From the start", watched: "Watched", notWatched: "Not watched", markWatched: (name: string) => `Mark ${name} as watched`, markNotWatched: (name: string) => `Mark ${name} as not watched`,
  season: (n: number) => `Season ${n}`, episodes: "Episodes", episode: (n: number) => `Episode ${n}`, titleGone: "This title is not in the source any more",
  searchHint: "Search channels, movies and series", searchText: "Names of channels, movies and series in this source.", searchLoading: "Movies and series are still loading.",
  offline: "No internet. You see the lists that were saved last.", notFound: "This source is not in this browser",
  general: "General", thisSource: "This source", hiddenChannels: "Hidden channels", backup: "Backup", about: "About",
  autoLaunch: "Open my last source automatically", autoLaunchText: "Starts on Home instead of Sources.", previewSetting: "Plays the channel you rest on in Live, without sound. It uses your one stream.", lessMotion: "Less motion", lessMotionText: "Plain fades instead of movement.",
  refreshNow: "Refresh now", refreshText: "Also happens by itself after half a day.", cannotRefresh: "Could not refresh", holdNew: "Collect new channels first", holdNewText: "Channels your provider adds wait under New until you accept them.", editRow: "Name, address and login", removeRow: "Takes it out of this browser",
  categoriesText: "Turn a category off to hide it. Pinned ones stay at the top.", pin: "Move to the top", unpin: "Put back in its place", moveUp: "Move up", moveDown: "Move down", show: "Show",
  noHidden: "No hidden channels", noHiddenText: "Choose Hide this channel in Live or in the player. It can be brought back here.", showAgain: "Show again",
  saveBackup: "Save a backup", saveBackupText: "One protected file with every source, its login, favourites and progress. The TV app can open it too.", passphrase: "Passphrase", passphraseAgain: "The same passphrase again", passphraseShort: "Use at least 8 characters.", passphraseDiffers: "The two passphrases are not the same.", passphraseText: "Without the passphrase nobody can open the file, not even you. Keep it somewhere safe.", saveFile: "Save the file", backupSaved: "The backup is in your downloads.",
  restoreBackup: "Restore a backup", restoreBackupText: "Adds what is in the file to what is here. Nothing is deleted.", chooseBackup: "Choose the backup file", restoreFile: "Restore", restored: (n: number) => (n === 1 ? "1 source is back." : `${n} sources are back.`), working: "Working",
  version: (v: string) => `Airtime ${v}`, aboutText: "A free player for your own sources. It comes with no channels from paid providers. Free software under the GPL 3.0 licence.",
  privacy: "Privacy", privacyText: "No account, no ads, no tracking. Airtime talks only to the sources you add, and to the Free channels list if you use it. Sources and their logins stay in this browser, and are never sent anywhere else. A browser is not a secure vault, so do not save a login on a shared computer.",
  freeTitle: "Free channels", freeAbout: "The list is made by the Free-TV project on GitHub (Free-TV/IPTV). It links to channels that their broadcasters stream in public. Airtime does not host or check them. You can remove the card on Sources.",
  licences: "Licences", licencesText: ["Inter by Rasmus Andersson, SIL Open Font License 1.1.", "Lucide icons, ISC License.", "React, Base UI, Vite, Tailwind CSS, TanStack Virtual, noble-hashes, MIT License.", "hls.js, Dexie and mpegts.js, Apache License 2.0."],
  installApp: "Install App", installTitle: "Airtime on your TV", installText: "The same sources, favourites and calm screens, made for the remote. Free, with no account and no ads.", download: "Download for TV", downloadFacts: (v: string, size: string) => `Version ${v}, ${size}`, noDownload: "This copy of the website does not hold the TV app.", noDownloadText: "Whoever runs the site can add it, or you can get it where you found Airtime.", screens: "Screens of the TV app", screenOf: (name: string) => `The ${name} screen of Airtime on a TV`,
  howTo: "Put it on the TV", steps: [
    ["Bring the file to the TV", "Open this page in the TV's own browser, or carry the file over on a USB stick."],
    ["Allow the install", "Android asks once. Allow it for the app that opens the file, such as Files or the browser."],
    ["Open Airtime", "Choose Install, then Open. Airtime is then in the TV's row of apps."],
    ["Add your source by phone", "Choose Use your phone, scan the code, and type on your phone instead of the remote."],
  ] as [string, string][],
  needs: "Works on", needsText: "Android TV and Google TV, Android 7 or newer", playsOnTv: "Plays", playsOnTvText: "HLS, MPEG-TS, MP4, MKV, DASH and RTSP", checksum: "SHA-256 of the file", copy: "Copy", copied: "Copied", installHere: "Install in this browser",
  problems: {
    WrongLogin: "The username or password is not right.", Expired: "This account has expired. Renew it with your provider.", Banned: "The provider has blocked this account. Ask them why.", Disabled: "The provider has turned this account off.",
    Refused: "The server refused the request.", TooManyRequests: "The server is busy. Wait a minute, then try again.", NotFound: "Nothing was found at this address.", ServerError: "The server has a problem. Try again later.",
    Unreachable: "The server cannot be reached. Check the address and your connection.", TimedOut: "The server took too long to answer.", NoInternet: "This device is not connected to the internet.",
    NotThisKind: "This address does not answer like a provider or a playlist.", TooLarge: "The list is too large to read.", Empty: "The list has no channels in it.", WrongPassphrase: "The passphrase is not right for this file.", NotBackup: "This is not an Airtime backup.",
    BlockedOrUnreachable: "The server cannot be reached, or it does not allow websites. Check the address. Airtime for Android TV may still work with it.",
    NotEncrypted: "This address is not secure, and a secure website may not load it. Airtime for Android TV can.",
  } satisfies Record<Problem, string>,
  problem: "Something went wrong. Try again.",
};
export const problemText = (p?: string) => (t.problems as Record<string, string>)[p ?? ""] ?? t.problem;

const time = new Intl.DateTimeFormat(undefined, { hour: "numeric", minute: "2-digit" }), date = new Intl.DateTimeFormat(undefined, { dateStyle: "medium" });
export const clock = (s: number) => time.format(s * 1000);
export const day = (s: number) => date.format(s * 1000);
export function ago(ms: number) {
  const minutes = Math.round((Date.now() - ms) / 60_000), f = new Intl.RelativeTimeFormat(undefined, { numeric: "auto" });
  return minutes < 2 ? t.justNow : minutes < 60 ? f.format(-minutes, "minute") : minutes < 1440 ? f.format(-Math.round(minutes / 60), "hour") : f.format(-Math.round(minutes / 1440), "day");
}
export const time2 = (s: number) => { const m = Math.floor(s / 60) % 60, h = Math.floor(s / 3600), x = String(Math.floor(s % 60)).padStart(2, "0"); return h ? `${h}:${String(m).padStart(2, "0")}:${x}` : `${m}:${x}`; };
