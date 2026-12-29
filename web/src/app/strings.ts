import type { Problem } from "../core/models";

/** Every text the user sees, so other languages can be added later. The words match the TV app. */
export const t = {
  home: "Home", live: "Live", sources: "Sources", airtime: "Airtime", pages: "Pages", play: "Play", resume: "Resume", favourite: "Favourite", inFavourites: "In favourites",
  addFavourite: "Add to favourites", removeFavourite: "Remove from favourites", tryAgain: "Try again", movie: "Movie", series: "Series",
  lightTheme: "Use the light theme", darkTheme: "Use the dark theme",
  fromTo: (a: string, b: string) => `${a} to ${b}`, upNext: "Up next:",
  length: (s: number) => { const m = Math.floor(s / 60); return m >= 60 ? `${Math.floor(m / 60)} h ${m % 60} min` : `${m} min`; },
  cannotLoad: "This list could not be loaded", nothingHere: "Nothing here yet", nothingHereText: "The source sent an empty list. It may be filled later.",
  loaded: (n: number) => `${n.toLocaleString()} loaded so far`,
  oldList: (why: string) => `Showing the last saved list. ${why}`,
  sourcesText: "Choose where to watch from. Each source keeps its own favourites.",
  launch: "Launch", addSource: "Add source", addSourceText: "A provider login or a playlist", options: (name: string) => `Options for ${name}`,
  kinds: { xtream: "Provider login", m3u: "Playlist", free: "Built in" }, free: "Free channels",
  freeText: "Public channels from around the world. Some may be offline or not available in your region.",
  freeCredit: "The Free channels list is made by the Free-TV project on GitHub.",
  expires: (day: string) => `Active until ${day}`, neverExpires: "No end date", connections: (n: number) => (n === 1 ? "1 stream at a time" : `${n} streams at a time`),
  updated: (ago: string) => `Updated ${ago}`, neverUpdated: "Not loaded yet", justNow: "just now", notEncrypted: "Not encrypted",
  refresh: "Refresh", remove: "Remove", keep: "Keep it", removeQuestion: (name: string) => `Remove ${name}?`,
  removeText: "Its favourites and watch history in this browser are deleted too. Your account with the provider does not change.",
  favouriteChannels: "Favourite channels", favourites: "Favourites", continueWatching: "Continue watching", onNow: "On now", recentlyAdded: "Recently added",
  scrollLeft: "Show earlier", scrollRight: "Show more",
  recent: "Recent", allChannels: "All channels", categories: "Categories", channels: "Channels", channelNumber: (n: number) => `Channel ${n}`, notInList: "Not in this source now",
  noFavourites: "No favourites yet", noFavouritesText: "Choose the heart next to a channel you like.", noRecent: "Nothing watched yet", noRecentText: "What you watch shows up here.",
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
  login: "Provider login", link: "Playlist link", file: "Playlist file", server: "Server address", username: "Username", password: "Password", name: "Name, if you like", chooseFile: "Choose a file", fileText: "Choose an .m3u file on this device. Airtime keeps its own copy.",
  checking: "Checking the source", cancel: "Cancel", fillFields: "Fill in every field first. Only the name can stay empty.",
  foundLogin: "This link holds a provider login, so it was filled in as one. That also brings movies and series.",
  notEncryptedText: "Not encrypted. Others on your network could read this login. Use an https address if your provider has one.",
  storageText: "The login is kept in this browser. That is not a secure vault, so do not save it on a shared computer.",
  secureText: "This website is secure, so it can only load secure (https) addresses. Many providers do not have one. Airtime for Android TV can use them.",
  ready: (name: string) => `${name} is ready`, readyText: "Everything was read without problems.", showPassword: "Show password", hidePassword: "Hide password",
  problems: {
    WrongLogin: "The username or password is not right.", Expired: "This account has expired. Renew it with your provider.", Banned: "The provider has blocked this account. Ask them why.", Disabled: "The provider has turned this account off.",
    Refused: "The server refused the request.", TooManyRequests: "The server is busy. Wait a minute, then try again.", NotFound: "Nothing was found at this address.", ServerError: "The server has a problem. Try again later.",
    Unreachable: "The server cannot be reached. Check the address and your connection.", TimedOut: "The server took too long to answer.", NoInternet: "This device is not connected to the internet.",
    NotThisKind: "This address does not answer like a provider or a playlist.", TooLarge: "The list is too large to read.", Empty: "The list has no channels in it.",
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
