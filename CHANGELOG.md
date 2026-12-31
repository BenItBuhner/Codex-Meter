# Changelog

## 2.9.0-alpha.58 — 2026-12-30

### Fixed

- **Smoother navigation.** Switching tabs and refreshing usage no longer rebuild the hidden Settings account card. Android, Liquid Glass.
- **Faster Settings.** Account images, About artwork and lock screen widget checks now run in the background. Android, Liquid Glass.

### Added

- **Connect on One UI.** Sign in from Settings, manage connected agents and choose whether to sync usage. Android, One UI.
- **Connect preview.** Sign-in still uses a development service. Agents can read shared usage but cannot run remote commands. Android.

## 2.9.0-alpha.57 — 2026-12-29

### Added

- **Connect your agents.** Sign in from Settings to copy the MCP address, review permissions and disconnect agents. This preview uses development sign-in and cannot run remote commands. Android, Liquid Glass, Material 3 Expressive.
- **Usage sync is optional.** Share meter readings from enabled accounts with authorized agents and use the same sync passphrase on another phone to see your latest readings. Android, Liquid Glass, Material 3 Expressive.

## 2.9.0-alpha.56 — 2026-12-19

### Added

- **All accounts, pooled.** With two or more accounts on a provider, the account menu has an All choice that averages each limit across them and lists every account underneath. Tap one to go back to it. Every account now stays up to date in the background. All platforms.
- **Pick the account a widget shows.** Home and lock screen widgets can follow the app, show All, or stick to one account. On Windows and Linux, the tray's live reading has the same choice in Settings › Live usage. All platforms.

### Changed

- **Grok Build and Grok are one provider: Grok.** Accounts from both sign-ins share one page and one account menu, and Settings › Providers › Grok lets you pick the Grok Build or Grok logo. Your sign-ins, history and widgets carry over. All platforms.
- **OpenCode Go and OpenCode Free are one provider: OpenCode.** The daily free limit's reset sits at the bottom of the page, and you can hide or move it in Edit. All platforms.

## 2.9.0-alpha.55 — 2026-12-19

### Added

- **Burn all on Priority.** A new section lists weekly and monthly limits that reset soon with a lot left over, such as a week with more than half unused and a day to go, so you know what is worth using before it resets. The limit's own card says "Surplus to burn · ~N% unused" in place of its pace. All platforms.

### Changed

- **Meters is now Pinned, shown as a carousel.** Pinned meters sit under one Pinned header as a row of small tiles you swipe through. Each design uses its own style: Liquid Glass and Apple get Apple Music's shelf, One UI its wave tiles, Material 3 Expressive Material's carousel, and Windows and Linux a scrolling row. "Show as carousel" on the Pinned page turns it back into full cards. All platforms.

### Fixed

- **Edit and the check in the top bar follow edit mode again.** The button could stay stuck as the check after leaving edit mode, or never turn into it, until the next touch. Android Liquid Glass.

## 2.9.0-alpha.54 — 2026-12-17

### Fixed

- **No more bar at the top in iOS 27.** The iOS 27 look drew its top scroll edge (blur, tint and line) even with the page scrolled all the way up. It now shows only once content scrolls under the bar. Android Liquid Glass.

### Changed

- **iOS 26.4 and iOS 27 are designs of their own.** They sit in the Design picker next to One UI and Material 3 Expressive, and the separate Liquid Glass Version option is gone. Your current look is kept. Android.

## 2.9.0-alpha.53 — 2026-12-16

### Fixed

- **Top bar buttons stay put between Home and Settings again.** The morph from alpha.51 is back: Edit and ··· melt into Back where they are instead of a second bar sliding in, and the ··· menu opens, closes and picks rows normally. Back swipes keep their preview on every Settings page. Android Liquid Glass.
- **Add meter on Priority opens the meter picker again.** It opened the main Settings page instead, so you couldn't pick or reorder meters. Android Liquid Glass.

## 2.9.0-alpha.52 — 2026-12-16

### Fixed

- **The ··· menu no longer freezes, and Settings opens again.** In alpha.51, opening the top bar's ··· menu (accounts and Settings) left it stuck on screen for good, so Settings couldn't be reached. The top bar is back to how it worked in alpha.50: Home and Settings each draw their own bar, so the Home to Settings button morph from alpha.51 is off for now. Android Liquid Glass.
- **No more freeze after signing in.** Coming back from a sign-in page could stall the app for seconds and leave the page underneath frozen. Android Liquid Glass.
- **New checks so this can't ship again.** Every build now opens the ··· menu, closes it and opens Settings from it, in the app's real setup and on a phone emulator in every design.

## 2.9.0-alpha.51 — 2026-12-15

### Added

- **Pin meters to Priority.** Add meter puts any limit from a signed-in provider, such as Claude's Weekly, on Priority as the same usage card its provider page shows. All platforms.

### Changed

- **Top bar buttons stay put between Home and Settings.** Opening Settings no longer slides a second bar in: Edit and Settings melt away where they are while Back forms at the left, and closing Settings runs it in reverse. Android Liquid Glass.
- **Scroll edges blur and fade together.** Content going under the top bar or the tab bar is now blurred and dimmed into the page as one soft edge, the way iOS does it. Before, it was only blurred. Android Liquid Glass.
- **Claude Code is now Claude, and Codex is now ChatGPT.** These limits cover more than the coding tools, so the providers carry the account's name everywhere. Your sign-ins, history and settings are untouched. All platforms.
- **Cleaner widget settings.** The long explanations on the widget and lock screen widget pages are gone or cut to one short line. Android.

### Fixed

- **Grok Build's meter is titled "Weekly" again.** It read "Included usage · Weekly", which was cut off on the card. All platforms.
- **Tab bar merges the same from every tab.** Going from a provider like Claude Code to More, the selection dropped back early, so its lift and merge looked far weaker than from Priority. The lens now stays lifted for the same time on every hop. Android Liquid Glass.

## 2.9.0-alpha.50 — 2026-12-13

### Added

- **Liquid Glass version.** Appearance › Liquid Glass has a new Version choice: iOS 26.4 (the default, unchanged) or iOS 27, with iOS 27's hard scroll edges, extra frost and drop-out menus. Switching is instant. Android.

### Changed

- **Two-tone widget bars are back to the original look.** The 5-hour and weekly limits share one full-size bar in two shades of the provider's colour, the larger one behind and the smaller one in front, labelled like "63 · 39%". Android.

### Fixed

- **Scroll-edge blur fades in right away, everywhere.** The blur stayed invisible while it faded in and then popped in at full strength, late, and even later on busy pages like a provider's usage or Settings when you scrolled fast. It now fades in smoothly from the first scrolled frame, with the same 0.22 s fade on every page. Android Liquid Glass.

## 2.9.0-alpha.49 — 2026-12-12

### Fixed

- **Bar titles sit in the true center.** On pages with Back on the left and Edit and ··· on the right, the small title slid toward the left. It now stays centered on the screen and shrinks or ends in "…" if it runs out of room. Android Liquid Glass.

## 2.9.0-alpha.48 — 2026-12-12

### Added

- **Two-tone bars on widgets.** A new widget setting puts a provider's 5-hour and weekly limits in one bar: weekly fills it and the 5-hour limit is a lighter line along its bottom. Android.

### Changed

- **Widgets stack four providers again.** Up to four providers fit a home widget, one row each. Android.
- **Drag providers into order.** Widget settings list the widget's providers first, in its order; touch and hold one and drag it to move it. Android.

### Fixed

- **Widget switches respond instantly.** Turning a provider on or off no longer lags while the preview redraws, and once four are on the rest are greyed out instead of flipping back. Android.

- **Progressive blur shows as soon as you scroll.** The Liquid Glass scroll-edge blur waited until the large title had scrolled away, so cards slid sharp under the bar first. It now starts the moment content moves under the bar, on every tab, More, Edit and Settings page. Android.

## 2.9.0-alpha.47 — 2026-12-11

### Changed

- **Edit is back.** Liquid Glass provider pages show Edit as its own button again; only Accounts and Settings share the ··· menu, with one divider between them. Android.
- **Account menus list accounts only.** Add account and Manage accounts left the account menu; both stay in Settings. Android, iPhone, Mac and Windows.

### Fixed

- **No more false "out of usage" alerts.** A low or used-up alert now needs two readings in a row that agree, fires once per dip, and doesn't repeat when a provider's reset time drifts. Antigravity ignores models that report no quota and no reset. Android, Windows and Linux.
- **Progressive blur shows on time.** The Liquid Glass scroll-edge blur is prepared while hidden, so it no longer appears about a second late. Android.

## 2.9.0-alpha.46 — 2026-12-11

### Changed

- **Logs are easy to hand off.** Privacy and data now has Share logs and Copy logs, which give the newest events as readable text, next to Save logs file. Refill alert decisions are always kept, even with diagnostic logs off. All platforms.

### Fixed

- **No more false Antigravity refills.** A 5-hour limit is never called refilled or back while the weekly limit is used up, and readings from Antigravity's different quota routes are never compared as a refill. All platforms.

## 2.9.0-alpha.45 — 2026-12-10

### Changed

- **Every Liquid Glass provider page has one ··· menu.** Accounts and Settings fold into it on every provider, not only those under More, so the title stays centered. Android.
- **More always opens on its list**, even if you last had a provider open there. Android.
- **Glassé is up to date.** Menus open their submenus and More rows on the first try. Android.

### Fixed

- **A provider you turned off stays quiet.** It is no longer checked in the background and never sends low-usage, reset or refill alerts. All platforms.
- **The buttons fold into ··· with the usual blur**, at the same size and pace as other bar buttons, instead of a larger, quicker pop. Android.
- **More has no account button.** Android.
- **Long names fit the Duo column.** While you touch or drag it, a name too long for the column ends in "…" at the same size. Android.

## 2.9.0-alpha.44 — 2026-12-09

### Changed

- **Cursor is now Grok Build**, as SpaceX renamed it. Sign-ins, history and settings carry over. All platforms.
- **Liquid Glass moves like iOS 26.4.** Menus open and close at an iPhone's pace, and content blurs progressively under the top and bottom bars as you scroll. Also brings Glassé's latest Duo column touch and hover work. Android.
- **Liquid Glass page titles are centered and never cut off.** On a page with Back, Edit, Accounts and Settings fold into one menu. Android.
- **Usage history says what each line is** in every design. Android, iOS.
- **What's new is one tappable line.** It shows the number of changes and opens to a short list of only the changes for your device. All platforms.
- **Priority's "Your name" and "Written summary" settings are gone.** They never showed anything. Android.
- **Filip Bukovina is in the credits everywhere.** He built the iPhone and iPad app; About now lists him on Android, Windows and Linux too (it already did on iPhone and Mac), and the README has a Contributors section. Windows and Linux About now list every contributor. Android, Windows, Linux.

### Fixed

- **A used-up limit says "Limit reached"**, not "Running out early". All platforms.
- **No more false "reset early" on a barely used limit.** A limit under 3% used that reads 0% again is ignored, and an early refill is double-checked after two minutes. Seen with Antigravity. All platforms.
- **Scrolling over the usage history chart scrolls the page.** The chart reads out a moment when you drag sideways or hold. Android, iPhone, Mac.

## 2.9.0-alpha.43 — 2026-12-04

### Fixed

- **The small title no longer sticks.** After visiting More, a provider's small title could show at the top next to Edit while its large title was still on the page, and then stay on every tab. It now only appears once you scroll. Liquid Glass, Android.
- **More's top buttons behave.** Opening a provider from More and going back no longer makes the top buttons jump or leaves Edit over More's list. Back blurs out as you return to the list and blurs in when you open a page. Liquid Glass, Android.
- **Swipe back from More's pages.** A provider opened from More now goes back with a swipe from anywhere on the page, as well as with Back and Android's back gesture. Liquid Glass, Android.

## 2.9.0-alpha.42 — 2026-12-03

### Added

- **Several accounts on iPhone, Mac, Windows and Linux.** The multi-account support from alpha.41 now works everywhere. An account button on each provider's dashboard switches accounts (a menu on iPhone and Mac, an Account button on Windows, an account menu on Linux), and Settings lists each provider's accounts with Add account (a Manage accounts sheet on Mac). Each account keeps its own usage, history and saved resets, widgets and alerts follow the account you're viewing, and Sign out removes only the chosen account. iOS, macOS, Windows, Linux.

### Changed

- **Material 3 Expressive moves.** Cards spring in one after another, buttons, tabs and cards squeeze while you press them, meters fill from their last value on refresh, the selected tab's label springs open, and Edit's drag lifts and settles on springs. Reduced motion keeps everything instant. Material 3 Expressive, Android.
- **Edit's Done is one look.** Done is a white check on a blue glass button on the dashboard, the Duo column and Providers. Liquid Glass, Android.

### Fixed

- **No gap at the top of the Duo column.** Its buttons now start just under the status bar instead of a quarter of the way down, and the column no longer keeps showing an earlier screen's buttons. Liquid Glass, Android.
- **Top bar buttons stay put.** With Duo off, the top bar's buttons no longer jump while Settings slides in; the glass morphs into Back the way the Duo column does. Liquid Glass, Android.

## 2.9.0-alpha.41 — 2026-12-02

### Added

- **Several accounts for one provider.** Add a second (or third) Claude Code, Codex, Cursor or any other provider's account without signing the first one out. Each provider keeps a single tab. A new account button at the top right of its dashboard switches which account you see: a pull-down menu in Liquid Glass, One UI's own dialog in One UI and Classic, and a popup menu in Material 3 Expressive. Each account keeps its own usage, history and saved resets, so switching back shows its numbers right away. In Settings, opening a provider lists its accounts with Add account, and Sign out removes only the checked account. Widgets and alerts follow the account you're viewing, and only that account refreshes in the background. Android. iPhone, Mac, Windows and Linux get it in a later alpha.

## 2.9.0-alpha.40 — 2026-12-01

### Changed

- **Add account puts tested providers first.** Providers we've checked against a real account (Codex, Claude Code, Cursor, Grok, Antigravity and OpenCode Free) come first, and every other provider is in a second group under **Untested**, with a note that their numbers may be off. Search looks through both. All platforms.
- **Antigravity's Claude and GPT limits are two cards.** The 5-hour and weekly limits for Claude and GPT models now show as separate cards, and Edit can show or hide each one. A card you hid before stays hidden. All platforms.

### Fixed

- **Antigravity shows Gemini again.** Google stopped sending the Gemini models group to the Antigravity version Codex Meter identified as, so only Claude and GPT showed (or nothing). Codex Meter now identifies as a current Antigravity version and, if Gemini is still missing, reads it from Antigravity's model list. The numbers fill in on the next refresh. All platforms.

## 2.9.0-alpha.39 — 2026-11-30

### Added

- **Choose how long "Use when running low" waits for a refill.** The rule used to skip a limit only when it refilled on its own within 15 minutes. Now Settings → Reset credits has "Wait for a 5-hour refill" (Don't wait up to 4 hours) and "Wait for a weekly refill" (Don't wait up to 3 days), set separately for Codex and Claude Code. 15 minutes stays the default. While a reset is held back, a "Waiting for a refill" line says which limit refills on its own and when. A monthly limit uses the weekly wait. Android, iOS, macOS, Windows, Linux ([#214](https://github.com/BenItBuhner/Codex-Meter/issues/214)).

### Changed

- **More is a list you go into, like on iPhone.** With more providers than the tab bar holds, More no longer opens a sheet. It shows a page listing the other providers; tap one and its page slides in with Back to More. Back, Android's back gesture, an edge swipe or tapping More again returns to the list, and More remembers which provider it showed when you switch tabs and come back. The Duo layout's column gets a Back button for it too. Liquid Glass, Android.
- **No double bar under More on iPhone.** With six or more tabs, a provider opened from More showed two navigation bars stacked, its buttons and title pushed down under the Back bar. More now has one bar, keeps the provider it showed when you switch tabs, and tapping More again goes back to its list. iOS.
- **Usage history highlights are a pull-down menu.** The highlights button opens a pull-down menu of switches instead of a sheet, the way Apple's apps do it. Liquid Glass, Android and iPhone.

### Fixed

- **The Liquid Glass search field stays put.** Tapping Settings' search field made it swing sideways past the screen edge and back as the X split out of it and it rose over the keyboard, and it grew and leaned toward your finger. It now slides up steadily, with only the press light. Liquid Glass, Android.
- **A mouse, trackpad or stylus lights Liquid Glass.** Hovering over a glass button lights it where the pointer is, as on iPad, and a list row shows a soft highlight; the wheel scrolls. Before, nothing reacted until you clicked. Liquid Glass, Android.
- **The live monitor's Refresh refreshes.** Tapping Refresh on the live monitor or Now Bar fetched only Codex, and skipped Claude, Cursor and the other providers if their numbers were under five minutes old. It now fetches the provider the monitor shows and says "Refreshing…" until it's done. Android.
- **Idle Claude plans show their 5-hour limit.** With no Claude session running, Pro and Max showed "No 5-hour limit on this plan" on iPhone, Mac, Windows and Linux. They now show the limit at 0% used, as Android did. iOS, macOS, Windows, Linux.
- **Codex Go-style plans show on Android.** A plan whose only window is outside the usual 5-hour, weekly or monthly lengths (like a 2-day or 60-day window) showed nothing on Android. It now shows as the weekly or monthly meter, as on the other platforms. Android.
- **Signing in with a different account starts clean.** Signing in again with another account on Android kept the old account's plan, email and history, and could hold back the new account's first reading. Android.
- **Over-limit Kimi and Factory usage reads as reached.** A usage ratio above 1 (over the limit) showed as about 1%. All platforms.
- **Reset times without a time zone keep their time.** A reset like 15:30 with no zone was read as midnight UTC, so the countdown could vanish (Chutes). It is now read as 15:30 UTC. All platforms.
- **Small Synthetic, OpenCode Go and Grok usage stays small.** A real 1% (or 0.5%) was taken for a fraction and shown as 100% (or 50%), with a false "limit reached". Each field's unit now comes from the provider's API, not from the size of the number, and an older Synthetic fraction above 1 reads as over the limit. All platforms.
- **Claude reset times keep their time.** A Claude reset sent without a time zone was dropped, and one sent as a number in milliseconds was read as a date thousands of years away. Both now show the right countdown (Cursor reads its times the same way). All platforms.
- **Kiro with several credit entries agrees everywhere.** Android used the last credit entry for the monthly meter, the other platforms the first. Android.
- **A widget's Refresh button refreshes too.** It had the same five-minute skip, so a tap soon after a refresh did nothing. It now fetches every provider the widget shows, however fresh their numbers are. Android.
- **Added providers show their usage on the Mac.** Copilot, Grok, Kimi and the other added providers always read as signed out with no usage in the Mac sidebar, the menu bar panel and the menu bar item, and Refresh skipped them. They now show their numbers, as on iPhone. macOS.
- **The watch keeps the newest reading.** After the watch reconnected, an older usage update from the phone could arrive late and put older numbers back over the current ones. The watch now keeps whichever reading is newest. Wear OS.

## 2.9.0-alpha.38 — 2026-11-27

### Changed

- **The update card lives on Priority.** The "update is ready" card shows only at the top of the Priority page now, not on every provider tab. Android keeps it on the provider tabs only when the Priority tab is turned off, so it never disappears. Windows, Linux and the Mac get the card on Priority for the first time; Review update opens Settings at Updates. All platforms.
- **No update notification while you're looking at the update.** A check that finds an update while the app is open on Priority, Settings → Updates or the update page no longer also posts a notification about it, and that version isn't announced later either. Android, Windows, Linux, macOS.
- **Faster desktop updates.** The Windows installer no longer waits on Windows' Restart Manager to check every file in the app's folder or to close Codex Meter, which was already quitting on its own. On Windows and Linux the checksum file downloads alongside the update, progress redraws only once per percent, and a verified download from an earlier try is used again instead of downloading it twice. A Linux AppImage update moves the download into place instead of copying it. The Mac downloads with the system's download task instead of reading the file a byte at a time. Windows, Linux, macOS.

### Fixed

- **OpenCode Free's card fits in Liquid Glass.** The Daily free limit card had a fixed height, so its three-line explanation was cut off and the title touched the top edge. The card now grows with its text. Liquid Glass, Android.

## 2.9.0-alpha.37 — 2026-11-26

### Added

- **OpenCode Free.** Add account lists it right under OpenCode Go. It needs no sign-in: turn it on and its tab shows when OpenCode's daily free limit resets (midnight UTC, shown in your time). OpenCode counts free-model requests per network and doesn't report how many are left to any app but its own, so there's no percentage, and widgets leave it out. All platforms.

### Changed

- **One UI 9.5 is internal for now.** It is off the Settings → Appearance → Design list in alphas and releases while it gets closer to the real thing. If you had it on, the app opens in One UI 9, the design it is built on, and Samsung phones on One UI 9.5 start in One UI 9. Debug builds still have it. Android.

## 2.9.0-alpha.36 — 2026-11-25

### Fixed

- **One UI 9.5's tab bar on Samsung phones.** The bar showed up as a large blurred rectangle instead of the glass pill. Samsung's own blur was still on under the new glass and had lost its rounded shape. The glass now draws the bar by itself, and nothing can spread past the pill. Android.
- **Usage history charts lost their filler text.** The card on each provider page and the charts on the history page no longer say "63% used so far", "110 samples", "Building history" or "Drag to inspect". Touch the chart and the moment under your finger still shows. All Android designs, iOS.
- **Sheet close buttons sit evenly in the corner.** In every Liquid Glass sheet (usage history's Customize, choice lists, Add reminder time, More) the X sat 6 pt under the top edge but 16 pt in from the side. It now sits as far down as in, concentric with the sheet's rounded corner, with the title centred on it, and a sheet with nothing to drag shows no grabber. The fix is in Glassé's own sheet, so its demo matches. Liquid Glass, Android.
- **Liquid Glass widgets' shadow follows the glass's corners.** The shadow under a home-screen widget was stronger at the corners than along the edges, so a dark edge showed past the glass's smooth corner. It now follows the glass's real outline. Liquid Glass, Android.

## 2.9.0-alpha.35 — 2026-11-25

### Added

- **Priority on iPhone, iPad and Mac matches Android.** It has the same seven sections in the same order: Outages and slowdowns, Recent activity, Limits to watch, Used up, Saved resets you can use, Coming up and New models. Edit turns sections on or off and drags them into order. Recent activity and new models can be dismissed with a swipe, the context menu or Dismiss all. Official status pages for OpenAI, Anthropic and xAI show outages here. iOS, macOS.
- **Refill and "usage is back" alerts for every provider.** Claude Code, Cursor and the added providers now notify on a surprise refill, on newly saved resets, and when a used-up limit is back. Before, only Codex did. iOS, macOS.
- **One UI 9.5 design.** Settings → Appearance → Design has a One UI 9.5 choice, built on One UI 9: the same pages, settings and behavior, with the glass touches from the leaked One UI 9.5 builds. The floating tab bar is clearer glass that bends the content behind it at its edges, with a bright rim and a soft shadow, and the header buttons get the same shiny rim. The bend needs Android 13 or later; Android 12 gets frosted glass, and older phones keep One UI 9's bar with the rim. Samsung phones that report One UI 9.5 start in it. Android.
- **Material 3 Expressive overhaul.** Edit opens an in-place Edit mode on every tab, Priority included, with switches and drag handles; Done (or back) returns, and Edit, Settings and Done stay at the top while the page scrolls. Providers, a tab's cards and Priority's sections reorder by dragging instead of up and down arrows, with Move up and Move down for TalkBack. Pages open and close along a shared axis, and pull to refresh, tab taps and drags give haptic ticks. The Refresh button is gone (pull down to refresh). Widgets in this design use Material You's surface and colors. Android.
- **One UI Priority has Edit.** The pencil turns Priority's sections on or off and orders them, like Liquid Glass. Android.

### Fixed

- **A limit that resets a minute or two early is no longer a "surprise refill".** A 5-hour, weekly, monthly or model limit that refills within 5 minutes of its reset time is its normal reset, so it sends no surprise notification and adds nothing to Priority. Android, iOS, macOS (Windows and Linux already allowed 30 minutes).
- **One-off false refills are checked before they count.** When a provider suddenly reports a limit full again (or a used-up limit back) well before its reset time, the app keeps the last reading and asks again 45 seconds later. Only a second answer that still shows the refill is saved, notified and recorded; one that goes back to the real numbers is taken as a server mistake and nothing is announced. Antigravity did this now and then. This covers every provider, and a reset you spend yourself still shows at once. All platforms.
- **Settings → Providers no longer freezes after Add account or sign-in.** Glassé has one animation loop for the app, and closing a second Liquid Glass screen (sign-in, What's new, widget settings) left it pointing at the screen that was gone, so the page underneath stopped drawing until the app was reopened. The page in front now always keeps the loop. Liquid Glass, Android.
- **No more black page behind a back swipe in Liquid Glass.** Swiping back from sign-in or What's new showed black where Settings › Providers should be while your finger moved: the glass page's surface goes blank once another screen covers it. Its last frame now stays in place until it draws again. Liquid Glass, Android.
- **Back swipes from the screen edge stay in the app in Liquid Glass.** On Settings › Providers and the other glass pages, a back swipe started at the very edge briefly showed the page underneath, then Android took over the gesture and shrank the app to black or closed it. The swipe now stays the app's for its whole length. Liquid Glass, Android.
- **Add account slides in and swipes back like every other page.** In Liquid Glass it is a page of Settings now, not a separate screen with its own abrupt transition, so the back swipe and its predictive back preview work on it. Liquid Glass, Android.
- **What's new in 3.0 closes with a back swipe.** It no longer needs Continue; Android's predictive back shows the page underneath as you swipe. All Android designs.
- **Widget settings list only the providers you are signed in to**, and only meters those providers can fill. The long-window row reads Weekly unless every chosen provider is monthly. Stacked widgets now show next reset and reset credits when switched on, Codex plans without a five-hour window show the long window, and the Liquid Glass widget's shadow sits evenly around the glass. Leaving widget settings unsaved no longer makes the next widget tap reopen them. Android.
- **Settings lists show only what you use.** AI app lists and provider pickers show signed-in providers and the apps you added; Android hides official apps that aren't installed unless you added them. Windows, Linux, macOS, Android.
- **List headers sit above their cards.** Every Priority section, usage history's Insights and Estimated value, and the other grouped lists put their title above the card instead of inside it. One UI, Material 3 Expressive, Android.
- **Providers and Priority stay inside the window at any width.** On a wide window the column started mid-window and cut off Add account and Sign out. Windows.

### Changed

- **About credits match Android:** BenIt Buhner, That Josh Guy, Robertg761 and Filip Bukovina. The description now covers every provider. iOS, macOS.
- **What's new closes with a swipe down**, the same as Continue. iOS.
- **Widgets start on a connected provider** and list only connected ones. The Allowance option now reads "Weekly only". iOS.
- **About credits Robertg761**, who built the live usage notification and Now Bar support, and **Dependencies lists the libraries the app is built on** (Glassé, the One UI Design Library and Material Components) instead of the OpenAI API. Android.

## 2.9.0-alpha.34 — 2026-11-23

### Fixed

- **Section headers are no longer in all capitals.** Settings → Appearance reads "Theme" and "Design", the way iOS writes them, instead of "THEME" and "DESIGN". This covers every Liquid Glass list and card header, the onboarding step label ("Step 1 of 3"), and the iPhone, iPad, Mac and Apple Watch apps, whose section headers SwiftUI used to upper-case. A CI check keeps new headers from going back to capitals. All platforms.

### Removed

- **The ⋯ menu on provider tabs is gone.** Usage history, Refresh now and the account each already have their own place, so provider tabs show Edit and Settings again, like Priority. Liquid Glass, Android.

## 2.9.0-alpha.33 — 2026-11-23

### Added

- **Provider tabs get a ⋯ menu** next to Edit, so they no longer look the same as Priority. It opens with the menu animation and has Usage history, Refresh now and the provider's account. Liquid Glass, Android.

### Fixed

- **Closing a touch-and-hold menu no longer flashes the page grey.** The tap outside the menu lit the whole blurred page like a pressed glass button; the page now un-blurs and brightens straight back to its own colours. Android.
- **A swipe that stops at Dismiss shows the label at full strength.** It rested half faded until the row was dragged further. Android.
- **More opens again after you pick a provider from it.** Tapping More while it already shows a provider used to do nothing. Android.
- **More's close button is no longer cut off** by the first row while it's pressed, and it closes More on a real phone (checked on an emulator: a tap, a drifting tap, a slow press and a slide). Android.

### Changed

- **Providers rows are terse.** Connected accounts show just the name (email and plan are on the provider's page), the Providers footer and Add account description are gone, and Settings shows no state values except a waiting update. Reset credits gets its chevron in Liquid Glass. Android, iOS, macOS, Windows, Linux.

## 2.9.0-alpha.32 — 2026-11-22

### Added

- **One Providers page with your accounts.** Settings, Accounts is folded into Providers: one list shows each provider with its account, switch and tab, Edit reorders it, Add account signs in another, and each provider's page has Sign out. Android, iOS, macOS, Windows, Linux.
- **Edit on every Liquid Glass tab replaces the Filter menu.** Edit turns the page itself into an edit view, like Photos: tap a section to show or hide it, and drag its handle to reorder. Hidden sections stay in the list so they can always be switched back on, and changes save as you make them. Android.
- **Priority's sections can be reordered.** One UI, Classic and Material 3 Expressive draw Priority in the same order and hide the same sections. Android.
- **Pull down on App update to check again.** Android.

### Changed

- **Edit and Done in Liquid Glass lists animate.** In Providers and other reorderable lists, the drag handles slide in and fade up while the toggles glide aside to make room, and they slide back out on Done. Before, they appeared and disappeared in a single frame. Android.
- **A dragged row's shadow fades out as the row drops into place** instead of vanishing at the end. Android.
- **Newest Glassé (Liquid Glass kit)**: menus and pickers share the menu glass, pickers support press-and-drag, the glass strength setting reaches every menu, and the tab bar no longer turns too bright. Android.
- **The widget editor's preview fills its card** edge to edge, and the bar's Edit button there is gone (touch and hold still reorders meters). Android.
- **Removed Reduce transparency and Increase contrast** from Liquid Glass appearance settings. Android.

### Fixed

- **One title at a time in Liquid Glass.** Settings pages and the dashboard no longer show the small bar title next to the large one; it appears only once the large title has scrolled away. Android.
- **Light and Dark unlock right after turning off System default** in Liquid Glass. Android.
- **Slider thumbs stay inside their card** at both ends, even while pressed. Android.
- **The Filter menu's switches** no longer get stuck off, since the menu is gone. Android.
- **Lists that open already in edit mode show their drag handles** in Liquid Glass. Android.
- **Antigravity usage reads again.** It now asks Google's Cloud Code service the way the current Antigravity app does (load the account and project first, then the daily quota summary), so the Gemini and the Claude and GPT model limits show for 5 hours and the week. A sign-in from the wrong Google client now asks you to sign in again instead of failing quietly, and Antigravity sign-in is switched on in release builds. Android, iOS, macOS, Windows, Linux.
- **MiniMax, Copilot, Grok, Kilo and Codebuff read their newer replies.** MiniMax token plans (wrapped replies, weekly percent and plan names), Copilot plans with token billing or unlimited seats, Grok pay-as-you-go spend, Kilo credit blocks and the Kilo Pass month, and Codebuff's weekly limit and tier. An ended Copilot subscription now says so. Android, iOS, macOS, Windows, Linux.

## 2.9.0-alpha.31 — 2026-11-19

### Added

- **A What's new page for big updates, starting with 3.0.** It opens once, full screen, for anyone who used the app before the update; new installs finish setup instead. Settings, About opens it again. Each design and platform draws it its own way. Android, iOS, macOS, Windows, Linux.
- **Explore demo on Android.** Setup's first page, and every sign-in screen, can fill the Codex, Claude Code and Cursor tabs with sample usage, history and reset credits, marked Demo data with a Leave demo button. A demo never touches a signed-in account and never goes online. Android.
- **First-run setup in Material 3 Expressive** uses Material pages with a wavy step bar, like sign-in and the other pages in that design. Android.
- **A filter button on every Liquid Glass tab.** It picks what Priority or a provider's dashboard shows, and Rearrange cards replaces the Edit pencil. Priority's section choices apply in every design. Android.

### Changed

- **Phones from makers other than Samsung start in Material 3 Expressive**, not One UI 8.5. Existing installs keep their design. Android.
- **A much smaller download:** the phone APK went from 48.6 to 18.2 MB and the watch app from 15.7 to 2.0 MB. Android, Wear OS.
- **Faster desktop start-up:** Linux shows its first window in about 220 ms instead of 540, and Windows in about 610 ms instead of 810. Windows, Linux.
- **iPhone, iPad and Mac show the full alpha version** (2.9.0-alpha.31) in About and diagnostics, instead of only 2.9.0. iOS, macOS.
- **Edit → Done in Liquid Glass** blends one label into the other instead of the button vanishing for a moment. Android.

### Fixed

- **Widgets work again after the app is force-stopped or updated.** Their taps used to do nothing until the next scheduled refresh. Android.
- **Dismissing a row on Priority** no longer jumps or dismisses the wrong row in Liquid Glass. Android.

### Known gaps

- Start-up and memory are now checked on every change for Android, iPhone, Mac, Windows and Linux, but the ceilings are set from CI runners, not real phones and computers.

## 2.9.0-alpha.30 — 2026-11-18

### Added

- **Priority on iPhone, iPad and Mac.** A Priority tab comes first: limits to watch, used up, coming up, model slowdowns and new models across every connected service. iOS, macOS.
- **Claude Code saved resets on iPhone, Mac, Windows and Linux.** A Reset credits card with Use and Check with Anthropic, plus the two automatic rules (before they expire, when running low). iOS, macOS, Windows, Linux.
- **Live Activity and Dynamic Island** for your tightest limit, started by hand or automatically. iOS.
- **Service status and model slowdowns on Windows and Linux.** Priority lists outages and slow models with status page links, and dashboards show an official outage or maintenance notice. Windows, Linux.
- **Settings export and import, and opt-in diagnostic logs**, under Privacy & data. Sign-ins are never exported. Windows, Linux, iOS, macOS.
- **A customizable "While using AI apps" list** on the desktop, as on Android. Windows, Linux, macOS.
- **Browser sign-in for OpenRouter and Antigravity on the Mac.** macOS.

### Changed

- **Touch and hold in the Liquid Glass design now uses an iOS-style context menu.** The row lifts out over a blurred background and its menu grows from it. You can slide onto an item and let go to pick it. It used to open and close like a toolbar menu. Android.
- **Swipe to dismiss in the Liquid Glass design follows your finger.** The row slides off and closes up, and the rows below move into its place, instead of popping out. On Priority, "Dismiss all" asks before clearing a section. Android.
- **Settings use the same four groups everywhere:** Usage, Alerts & live usage, App and About, with one Low allowance level, Reset credits per provider, Haptics, and Privacy & data on one page. Android, iOS, macOS, Windows, Linux.
- **Usage estimates restart after a mid-window saved reset**, so a Claude Code reset no longer spreads your new usage over the whole week. Android, iOS, macOS, Windows, Linux.
- **Claude and Cursor value estimates on iPhone and Mac** show the same rows as Android and Windows. iOS, macOS.
- **Every provider's usage route is confirmed.** Synthetic, Chutes, v0 and Warp have real parsers, Devin uses its own pasted session, and Amp, Kiro, Cline, OpenCode and MiniMax read their usage more accurately. Android, iOS, macOS, Windows, Linux.
- **A smaller phone download:** the release APK is built for arm64 only. Android.
- **Wear OS keeps every signed-in provider's main limits** within a smaller payload, so no provider shows up blank. Wear OS.
- **Updates only trust this repository's release pages and downloads.** Android.

### Fixed

- **The Windows title bar is as tall as its caption buttons**, so Close no longer hangs over the page toolbar. Windows.
- **Crash logging:** Linux and Windows log unhandled background errors, and a Settings note no longer crashes when another dialog is open. Windows, Linux.

### Known gaps

- The Liquid Glass context menu and swipe timings were matched by eye against iOS, not traced frame by frame. The cost of the blurred background hasn't been measured on a phone yet.
- After a dismiss, Priority still rebuilds the page. That now happens once the animation has finished.

## 2.9.0-alpha.29 — 2026-11-15

### Added

- **In-app updates on Windows, Linux and macOS.** Settings → Updates checks GitHub, offers the new version, downloads it, checks it against the release's SHA-256 checksums, then installs it and reopens the app: the setup or portable zip on Windows, the AppImage swapped in place (or the .deb through the system's package installer) on Linux, and the app bundle swapped in place on macOS (a sandboxed copy or one in a folder you can't write opens the disk image instead). A Stable or Alpha channel, automatic checks and a notification once per version, like Android. Checks read at most two small, size-capped responses, so a long release list can't break them. Windows, Linux, macOS.
- **Priority page** on Windows and Linux: limits to watch, used-up limits, what renews or expires soon, and new models from the makers you use. Windows, Linux.
- **Estimated value** on Windows and Linux, priced for the provider: Claude Pro, Max and Ultra as Claude plans, Cursor from its included usage, and no card for other services. Windows, Linux.
- **"Usage is back" and surprise-refill notifications** on Windows and Linux. Windows, Linux.

### Changed

- **Value estimates use sourced, dated figures.** Each plan's Estimated value now comes from BenchLeader or Adam Holter, with the source and data date shown, and per-model rows. Codex Pro is now Pro 100, Pro 200 and Pro 500; plans with no published figure (Pro 100, Pro 500) say Unknown instead of guessing. Android, iOS, Windows, Linux.
- **v3 polish.** Dashboard charts draw real usage, Priority has one dismiss model in every design (swipe left or touch and hold a row; Dismiss all only when there's more than one), page titles have no subheader, more pages use the Material 3 Expressive design, and the Liquid Glass design moves to a newer Glassé build. Android.

### Fixed

- **Reset credits settings only show Codex when Codex is linked.** Windows, Linux.

## 2.9.0-alpha.28 — 2026-11-14

### Changed

- **Estimated value matches the plan you're on.** The **Estimated value** card on a provider's history page now uses that provider's own plan, so a Claude Pro account reads "Claude Pro · $20/month" instead of a Codex plan like "Pro 20x". Android.
- **Real value estimates for Claude Code and Cursor.** Claude plans use SemiAnalysis's June 2026 estimates of what each plan buys at API prices (Pro about $400 a month, about $100 a week and about $17 per 5-hour window; Max and Ultra too). Cursor uses the included usage Cursor itself reports. The card also shows value used and value remaining this week or month. Android.
- **New models say why they're shown**, for example "Anthropic model, for your Claude Code", and the card names the accounts it's shown for. Tools that offer many makers' models, like Cursor or Copilot, add none. Android.

### Fixed

- **No spike at "reset" on the 5-hour chart.** When a 5-hour session went idle, Claude stopped sending its reset time and the chart piled the finished window onto the reset edge. It now says "No window running. It starts with your next request." and lists earlier windows as before. Android.
- **Update checks fall back to a small request** for the 10 newest releases when the full listing can't be read, so a busy releases page no longer breaks them. Android.
- **Reset credits only shows providers you're signed in to.** The Codex section is hidden when Codex isn't linked. Android.
- **Long settings pages no longer slide under the status bar and the round Back button.** In One UI 9, a fade now sits behind them when you scroll (Now Bar and other long pages). Android.
- The live monitor's choice of provider for Claude Code-only accounts is now covered by a test. Android.

## 2.9.0-alpha.27 — 2026-11-13

### Changed

- **The Duo column works like the iPhone Duo's side bar.** It stays still while pages slide beside it, and its buttons morph in place with the same merge as the top bar: opening Settings, Edit merges into the gear and the gear becomes Back. Buttons are the standard glass circles, the tab bar is a narrow capsule of icons, and the icons and order match the dashboard's bar. Android.
- **A firmer tick** for each tab you drag across, in the Duo column and the bottom tab bar. Android.

### Fixed

- **Swiping back inside Settings** slides the page all the way off the screen, following your finger, instead of stopping under the Duo column and vanishing. Android.
- **Update checks work again** when releases list many builds; they no longer fail with "GitHub returned too much release metadata". Android.
- **New models only lists makers you use.** Cursor, Copilot and other multi-maker tools no longer bring in Google, OpenAI or xAI launches. Android.

## 2.9.0-alpha.26 — 2026-11-13

### Changed

- **Duo layout works on phones too.** **Settings > Appearance > Liquid Glass > Duo layout** is now a choice: **Off**, **Wide screens** (the default: an unfolded Galaxy Z Fold 8, a tablet) or **Always**, which also puts Back, the toolbar buttons and the tabs in the right-hand column on a phone or a folded Fold's cover screen. Android.
- **The Duo column's tabs move like the tab bar.** Tap another provider and the glass lens slides over to it; touch and drag along the column and it follows your finger, ticks past each tab and springs onto the one you let go of, stretching past the ends. Android.
- **Back and the Duo buttons sit lower,** about a quarter of the way down the screen instead of under the status bar, so they're in reach of your thumb. Android.

### Fixed

- **The Now Bar pill shows the same "W 54%" as the live notification chip.** With **Show as: Now Bar**, Samsung's status bar pill scrolled "Claude Code · Weekly 54%" and was often cut off at "Weekly…". It now shows the short percentage in every **Show as** choice. Android.

## 2.9.0-alpha.25 — 2026-11-13

### Added

- **Duo layout for wide screens** in Liquid Glass, built on Glassé's new Duo interface. On an unfolded Galaxy Z Fold 8, a tablet or another wide screen, Back, the toolbar buttons (Edit dashboard, Settings, a page's Edit or Save) and the provider tabs move into a column on the right edge, and the page keeps its readable column beside it, so everything you tap sits under your right thumb. It's on by default; turn it off under **Settings > Appearance > Liquid Glass > Duo layout** to get the top bar and bottom tab bar back. Phones, including a folded Fold's cover screen, keep the usual layout. Android.
- **Choose how the live monitor shows: Settings > Now Bar > Show as.** **Automatic** (the default) shows it once, as a Samsung Now Bar or an Android live notification, whichever your phone supports. You can also pick **Now Bar**, **Live notification** or **Both**, for phones that show it twice or not at all. Android.

### Changed

- **The Now Bar and the live notification look the same.** Both show the headline ("Weekly · 96% left"), when it resets, and the provider's name. The status bar chip shows a short percentage ("W 96%") instead of a cut-off "Weekly…", even on phones that turn the Now Bar into a second live notification. Android.
- **Widgets open the app where you left it.** Tapping a home or lock-screen widget brings Codex Meter back on the same tab and page, or starts it fresh, instead of closing what you had open. Tapping the live notification opens the dashboard tab of the provider it shows. Android.

## 2.9.0-alpha.24 — 2026-11-12

### Fixed

- **The live monitor starts for Claude Code and every other provider, not only Codex.** Turning on **Live monitor** with no Codex account always said "Refresh your signed-in usage before starting the monitor", because it only ever looked at Codex usage. It now follows Codex when Codex has limits to show, otherwise the dashboard tab you have open, otherwise your first signed-in provider that does, and the notification shows that provider's name and icon. **When allowance is low** and **When usage is fast** work the same way, so they start the monitor for Claude Code-only accounts too. If no account has limits yet, the message says so. Android.

## 2.9.0-alpha.23 — 2026-11-11

### Added

- **Dismiss Priority activity.** Swipe a row of **Recent activity** left, or touch and hold it for **Dismiss** and **Dismiss all**, and it's gone for good. Works in every design. Android.
- **Pick which Claude Code reset to use.** The reset screen lists your saved resets by kind (**Full reset**, **Weekly reset**, **Session reset**, **Fable reset**...), each with what it refills, how many are left and when they expire. Tap one to pick it; the button says which one you're using ("Use a Fable reset"), and the confirmation spells out what it refills and what it leaves alone. A kind that can't be used yet says why ("Works once you hit your Fable limit"). Android.
- **Codex Meter knows when you used a saved reset**, in the app, in Claude Code or on claude.ai. Priority shows "Fable reset used", and the limit it refills is put down to it ("Fable reset used · Fable only refilled") instead of a "refilled early" surprise and notification. A Fable reset only explains the Fable limit; a full reset explains the 5-hour, weekly and model limits; a session reset only the 5-hour one. Android.

### Changed

- **Priority**: **Good news** is now **Recent activity**. In Liquid Glass each row reads what happened on the first line and the provider and when on the second. Android.
- **Liquid Glass scrolls more smoothly.** Scrolling no longer rebuilds the dashboard (it used to read every provider's saved usage again each time the title moved into the bar or the tab bar shrank), and Settings pages are no longer rebuilt while you scroll them. Glassé is already at its newest version. Android.
- The Claude Code **Reset credits** card's button reads **Choose a reset** and opens the reset screen. Android.

### Fixed

- **Liquid Glass home-screen widgets** no longer show a cut-off dark band under the glass: the launcher clipped Glassé's large drop shadow at the widget's edge. The glass now has a thin contact shadow that fits inside the widget. Android.
- **Liquid Glass Priority**: a grey bar could show between two rows of a list when a row wrapped. The line between rows is now drawn as a hairline in the row itself. Android.

## 2.9.0-alpha.22 — 2026-11-10

### Added

- **Usage is back** notification: when any signed-in provider's 5-hour, weekly or monthly limit hits 0%, Codex Meter tells you once it resets, at the reset time the provider gave, or sooner if a refresh shows it refilled. It is always on and has no setting; it only needs Android's notification permission, which the app asks for the first time a limit is used up. If the optional Codex reset alarm is on too, you get one notification, not two. Android.
- **Priority** lists used-up limits again, under **Used up**, with when each one resets (soonest first) instead of a meter. They still stay out of **Limits to watch**. Android.
- **Surprise refills and new saved resets** now notify for every provider, not only Codex. A limit that jumps back to 100% before its scheduled reset (Claude Code, Cursor and the rest, including a model limit such as Claude's Fable-only one) and newly saved Claude Code resets each send a notification that opens that provider's tab. They follow **Settings > Notifications > Surprise limit refills** and **New reset credits**. A reset you spend yourself is not announced as a surprise. Android.
- **Priority** has three new lists, each shown only when it has something: **Good news** (the last day's surprise refills and new saved resets or reset credits), **Saved resets you can use** (when a limit is used up and that provider has a reset banked), and **Coming up** (a monthly limit that renews within three days with what is left on it, and saved resets that expire within three days). Android.
- **Claude Code resets are named by what they reset.** A reset that only covers one model shows as **Fable reset** (as on claude.ai) instead of **Full reset**, the reset screens count them by kind ("3 Fable resets available"), and say "Works once you hit your Fable limit". A model-only reset is no longer treated as a weekly reset by **Use a reset when usage is low**. Android.

### Changed

- **Liquid Glass** is one design again, called just **Liquid Glass**, with the iOS 27-inspired look: more diffused glass, darker edges, brighter highlights, an even band behind the top bar once content scrolls under it, and the **Glass tint** slider. If you used either Liquid Glass look, you're moved to it automatically. Android.
- Liquid Glass runs on Glassé's latest version. Its glass now has one physical rim everywhere (bars, buttons, switches and sliders), with no warped lens edges. On a page with a sideways-scrolling row, swiping right from the row's start goes back instead of being caught by the row. Android.
- Liquid Glass moves to Glassé's newest version again: pop-up menus are frosted like iOS 26.0, glass controls give haptic feedback (following the phone's touch feedback setting), and a press lights the glass under your finger. Android.
- On **foldables and tablets**, Liquid Glass keeps the dashboard and Settings in a readable centred column, and the tab bar keeps its phone size in the middle instead of stretching across the screen. Android.
- **Home-screen widgets** in the Liquid Glass design sit on Liquid Glass, with Glassé's rim, highlights and shadow over a frosted fill that follows the widget's background setting. The widget settings preview shows the glass refracting the backdrop behind it. Android cannot show a widget the wallpaper behind it without full file access, which Codex Meter doesn't ask for, so the widget itself doesn't refract the wallpaper. Android.

### Fixed

- **One UI 8.5 design**: tapping a bottom tab could crash the app when there were four tabs or fewer. The tab could try to open an empty "More" list; it now just switches tabs. Android.
- **Liquid Glass on foldables**: the Edit and Settings buttons at the top could sit under the status bar after the window changed size. They now move with the status bar. Android.
- **Liquid Glass widget settings**: the small "Customize widget" title at the top no longer runs under the Edit and Save buttons on a phone; it shows only where there is room. Android.

## 2.9.0-alpha.21 — 2026-11-08

### Changed

- **Priority** shows only what needs you: official incidents, significant slowdowns, the limits that are running out early and still have some left, and new models. Limits that are already used up and the "Other limits" list are gone; when nothing needs attention it says so in one line.

### Fixed

- **Show in AI apps**: when Android turns off Codex Meter's app detection (some phones do around an update), the live notification silently stopped appearing in AI apps. Codex Meter now checks after an update, a restart and whenever it opens, and if detection is off while the feature is on, a notification says so and opens the setting.

## 2.9.0-alpha.20 — 2026-11-08

### Changed

- **Priority** is plainer: no overview or tip, and no list of services that are fine. It shows official incidents and significant slowdowns when there are any, the limits to watch, your other limits and new models. Android.
- The **model speed card** is gone from the provider pages. Instead, the app follows public OpenRouter speed for the newest few models of each signed-in maker (Codex, Claude Code and Grok) and warns on the Priority tab only when one runs at least twice as slow as usual, or fails often, against its own recent history. It never shows "Insufficient data". Turn it off in Settings › Refresh & dashboard › Model slowdown warnings. Android.
- **New models** now covers every signed-in provider that offers models from the big makers: Cursor, Copilot, Windsurf and Cline (OpenAI, Anthropic, Google and xAI), Factory, Amp, Codebuff and Warp (OpenAI, Anthropic and Google), Antigravity (Google and Anthropic), Devin and Augment (Anthropic and OpenAI) and Kiro (Anthropic). It is still an explicit list per provider, matched by exact maker, never by name. Android.

### Fixed

- **Liquid Glass freezes**: the screens redraw on almost every change, and each redraw did slow work on the main thread. It decrypted every provider's sign-in through the Android Keystore, asked the system for the app's own version, re-read every meter's usage history from scratch, and asked for placed lock-screen widgets. Each answer is now kept until it changes. Scheduling background refreshes, update checks, widget repair and the Wear sync at launch and when leaving the app no longer blocks the screen either; it runs on a background thread. The update screen redrew the whole app for every 8 KB downloaded and now redraws at most once per percent. Android.
- Claude Code no longer says "No 5-hour limit on this plan". While no session is running, Claude lists the 5-hour limit with no number, and the app read that as a plan without one; it now shows the 5-hour limit as unused. Android.

## 2.9.0-alpha.19 — 2026-11-08

### Added

- **Priority** is now a tab of its own, first in the bar next to your providers, in every design (One UI, One UI 9, Material 3 Expressive and Liquid Glass). It shows a summary, the limits to watch with their pace and estimates, every other limit, each provider's official status, warnings, new models and a tip, across all signed-in providers. It is on by default; turn it off in Settings, Refresh & usage, Priority tab. Pull down on it to refresh every provider at once. The Priority card is gone from the provider pages, which show their own status card again.

### Fixed

- **Liquid Glass** is back to how it looked and ran in 2.9.0-alpha.17. The iOS 26 and iOS 27 edge changes in 2.9.0-alpha.18 looked wrong and made scrolling and refreshes slow, with occasional freezes. Android.
- Refreshes no longer wait behind background lookups (service status, model catalogs and model speed), which run on their own thread now. The dashboard no longer re-reads the whole saved model catalog on every redraw, which slowed scrolling and refreshes. Android.
- Pulling to refresh again while a refresh is running now joins it instead of queueing another full refresh. The spinner follows the tab you are on, so a finished refresh for another tab no longer hides it, and a refresh that hangs stops spinning after 90 seconds so you can pull again. Android.
- The in-app update screen tracks one step at a time, in both One UI and Liquid Glass: a second tap can no longer start a second download or check, and backing out of the install-permission prompt no longer starts an install later on its own. Android.
- Cancelling a sign-in and starting another right away no longer revives the cancelled one in the background, which could leave the new sign-in waiting or stop it when the old one gave up. Android.

## 2.9.0-alpha.18 — 2026-11-08

### Added

- A **Material 3 Expressive** design in Settings › Appearance › App design, alongside One UI 8.5, One UI 9 and both Liquid Glass looks. Its dashboard uses Google's Material Components Expressive views: a large header, rounded cards with Expressive progress bars, a loading indicator while refreshing, and a floating toolbar of provider tabs. It shows the same cards as the other designs. Material You and light, dark or system theme work with it as they do elsewhere. Settings opens in the same Material style. Android.
- New installs start on the design that suits the phone: Material 3 Expressive on Pixels and other Google phones, and One UI 9 on Samsung phones that report One UI 9 or later (the app reads Samsung's One UI version, not the Android version). Other phones start on One UI 8.5 as before. Onboarding says which design it picked. This only happens once, on a new install with no saved design; if you already use the app, your design doesn't change. Android.
- **Priority view**: when something needs attention, a card at the top of the dashboard lists it across your signed-in services, in a fixed order: official incidents, then performance warnings, then limits that are used up or will run out before they reset, then your other meters and a tip. Everything in it, every number and every incident, comes from what the app already knows on your phone. You can add your name for the greeting; it stays on your phone. Settings › Refresh & dashboard › Priority. Android.
- An optional **Written summary** for the Priority card, off unless you turn it on. It asks an OpenCode free model, about once or twice a day, to word the summary line and tip from the card types, service names and states only. It never sends your name, prompts, code, usage numbers or sign-ins, and the app checks the reply before showing it. If no free model answers, you see the summary written on your phone; the app never switches to a paid model. OpenCode currently keeps its free models for its own app, so for now you'll usually see the on-phone summary. Android.
- Liquid Glass now comes in two looks in Settings › Appearance › App design: **Liquid Glass (iOS 26-inspired)**, the design as it has been, and **Liquid Glass (iOS 27-inspired)**, with more diffused glass, darker edges, brighter highlights, an even backdrop behind the top bar once content scrolls under it, and a **Glass tint** slider from ultra clear to fully tinted. Both looks share the same screens. If you already use Liquid Glass you stay on the iOS 26-inspired look; nothing switches you. Both are inspired designs drawn on Android, not Apple's own, and not pixel-for-pixel copies. Android.
- Liquid Glass has **Reduce transparency** and **Increase contrast** switches under Settings › Appearance, in both looks. Increase contrast starts on when Android's own contrast setting is high. Android.
- **Model speed reference** on the Codex, Claude Code and Grok tabs: pick a model and see its public throughput, latency and uptime on OpenRouter over the last 30 minutes, refreshed about every 45 minutes while the app is open. Figures OpenRouter hasn't measured read "Insufficient data". These are OpenRouter's numbers for the model, not your subscription's speed: the app sends no test prompts and has no timing of your own requests. Hide the card from its model picker or Settings › Refresh & dashboard › Model speed reference. Android.
- Service status on the dashboard. When the official status page reports a problem with a component the provider depends on, such as Claude Code (not the Claude API) or Grok Bot, a card above the meters names that component and the incident, and tapping it opens the status page. It uses OpenAI's, Anthropic's and Cursor's own status feeds and SpaceXSI's incident feed for Grok, checked about every 5 minutes while the app is open and never in the background. If a feed can't be read, the app treats the status as unknown and doesn't call it an outage. Antigravity has no official status feed, so it shows none. Android.
- The Windows tray now follows SpaceXSI's Grok desktop app (Grok Bot) while it is in front, as it already did for ChatGPT or Codex, Claude and Cursor. It recognizes the app by its process name, written with or without a space, and otherwise by the app's product or publisher name (Anthropic, Anysphere, SpaceXAI or xAI). Unrelated apps with similar names, such as "Claudette" or "Precursor", don't match. Windows.
- **New models** in the Priority view: a grouped card after your meters lists models newly added to public catalogs for the providers you have connected. OpenAI models show for Codex, Anthropic models for Claude Code, xAI models for Grok, MiniMax, Moonshot and Z.ai models for MiniMax, Kimi and Z.ai, and OpenRouter's whole catalog only if OpenRouter is connected. OpenCode Go, Kilo, Chutes and Synthetic show their own public catalogs when connected. Cursor, Antigravity and the other services add nothing. Each entry reads like "New on OpenRouter: GPT-6", with the note that newly listed isn't necessarily newly released and that your subscription's access isn't verified. Dismiss clears the card. The catalogs are fetched without any of your keys. The app checks about every 30 minutes while you're using it, hourly otherwise, every two hours overnight, and less often after days away. It never checks just because usage refreshes run more often. The first catalog the app sees is taken as the starting point and announces nothing. A model must be seen twice before it counts. Renamed aliases, free or batch variants, price changes and long-listed models are not announced, and a failed check never reads as models being removed. Android.
- An optional **New models** notification under Settings › Notifications, off by default. It sends one grouped, deduplicated digest using your silent or ordinary delivery style, and never the alarm sound. Turning it on doesn't replay models you already missed. The Refresh & dashboard screen explains how the check works. Android.

### Changed

- Claude plan badges use Anthropic's new names: Max 5x is now **Max** and Max 20x is now **Ultra**. The name comes from your Claude profile, so future renames show up without an update, and badges saved before the change are renamed too. All apps.
- The two **Liquid Glass** looks now differ the way iOS does. iOS 26 sets Glassé's iOS 26 look: a soft blur that fades out under the top bar and behind the tab bar. iOS 27 sets Glassé's iOS 27 look: a solid blurred band with a hairline under the top bar once you scroll, and the same band behind the tab bar only while there is more content below it. Its glass also has a more defined edge with less drop shadow, and lighter glass in dark mode. The Clear and Tinted transparency choices now change the glass visibly. Before this, both looks used Glassé's default look and looked almost the same. Android.
- **Material 3 Expressive** looks finished. Usage bars now show the moving Expressive wave, with a stop dot at the end of the track. A window that is running out early turns the bar and its pace pill red. Meters sit together as one grouped list, cards carry their label at the top, and the title and numbers use heavier type. Pulling down on the dashboard refreshes, with Expressive's loading indicator. Settings now open in the same design: Material switches, sliders, choice dialogs and grouped rows, running the same settings as the other designs. The other pages, such as Providers or Usage history, still open in their One UI form. Android.

### Fixed

- Liquid Glass usage cards read "Resets Resets in 3h"; they now read "Resets in 3h". Android.
- Claude Code no longer loses its sign-in when two refreshes overlap. Claude sign-in tokens can only be used once, and a saved-reset claim could resend one that a usage refresh had already replaced, which Anthropic answers with "Refresh token not found or invalid". The app now uses the newer token and saves each new token the moment it arrives. Android and iPhone/Mac.
- When Anthropic does reject a Claude sign-in, the Claude Code tab says so in plain words and shows a **Sign in with Claude again** button. Signing in again keeps your usage history and settings. Android, in every design including Liquid Glass.
- A usage card whose reset time has passed since the last refresh shows it as refilled ("Reset passed · refresh to update") instead of the old number next to "Resets now". Android, in every design including Liquid Glass.
- Claude Code usage is sturdier after Anthropic's plan change. On Android the usage request now matches Claude Code 2.1.316, and if Anthropic refuses its saved-reset part, the app retries plain usage instead of failing. On every app a 403 is treated as a temporary refusal instead of "your plan has no usage limits", and your sign-in is always kept. Accounts with no 5-hour limit (verified Ultra) load normally.
- Accounts without a 5-hour limit show the weekly meters with a short "No 5-hour limit on this plan" note instead of a missing card. Home screen widgets set to the 5-hour meter show the weekly one instead of "Unavailable", the live notification follows the weekly limit, and the watch glance shows only the weekly meter instead of "5h --". Android, iPhone/Mac and Windows.

## 2.9.0-alpha.17 — 2026-11-06

### Changed

- Liquid Glass lists you can rearrange (dashboard tabs, meter order, and others) now use Glassé's reorder list like iOS: tap Edit at the top right to show the ≡ handles, or touch and hold a row to drag it without entering Edit.
- Updated Glassé, which brings its latest switch and scrolling fixes.

### Fixed

- Toggles on the widget settings pages no longer lag. Each tap redrew the widget preview image before the switch could move; the preview now refreshes a moment after you stop tapping.

## 2.9.0-alpha.16 — 2026-11-05

### Changed

- Liquid Glass action rows such as "Check for updates" read in the normal text color like iOS Settings; only destructive ones are red.
- Home screen widgets go back to their regular look in Liquid Glass. The glass surface in 2.9.0-alpha.15 replaced the background that Samsung's launcher blurs, so widgets lost their blur and looked rough.

### Fixed

- Pull to refresh works on every dashboard page. A page shorter than the screen, such as a provider with only a couple of cards on a tall phone, ignored the pull.

## 2.9.0-alpha.15 — 2026-11-05

### Changed

- **Liquid Glass** now runs on Glassé's latest version, with its iOS 26 pop-up menus, pull to refresh, progress bars, spinners and text fields.
- Dashboard: Edit and Settings are two glass buttons at the top right, with SF Symbols-style icons. The refresh button and the ⋯ menu are gone. Pull down to refresh, and open Usage history from its card.
- Usage cards have a springing progress bar and a pace row: "At this pace it lasts 1d 6h", or "Running out early" in orange.
- Usage history shows one window at a time, picked with a segmented control, with a legend under the chart in place of the explanation paragraph.
- Settings choices open an iOS 26 pop-up menu from the row instead of a new page.
- Add account and every provider's sign-in page are now Liquid Glass pages, with search, a large device code with a spinner, and text fields with a Paste button.
- In Liquid Glass, home screen widgets get a glass look: a see-through fill, a top sheen and a bright rim. Switching designs redraws them.

### Fixed

- Back on the dashboard no longer closes the app while a sheet, menu or alert is open. The same goes for widget settings with a sub page open.
- Android's predictive back-to-home animation now plays from the Liquid Glass dashboard.
- A back gesture the system cancels no longer leaves a page stuck mid-swipe.
- Full-width buttons in Liquid Glass cards no longer run into the card's edges.

## 2.9.0-alpha.14 — 2026-11-03

### Added

- **Liquid Glass design** (Settings › Appearance): a third design next to One UI 8.5 and One UI 9, built from Glassé's glass components. Every screen has a glass version: the dashboard, Settings, Dashboard tabs, Lock screen widgets, About, Usage history, Reset credits, Edit dashboard, App update, Release history, home and lock-screen widget settings, alerts, sheets and the Add reminder time picker. Every setting keeps its existing behavior. One UI 8.5 and One UI 9 are unchanged. The APK is about 20 MB larger.
- Desktop live usage: the Windows tray icon and the Mac menu bar item now follow the same rules as the Android live notification. They show the AI app in front first (ChatGPT or Codex, Claude, Cursor and others), then your chosen service, and the window with less left, or the time until reset once a limit is used up. Windows draws a ring or number icon at the tray's real size, with a flyout of every service's bars when clicked. The Mac shows a drawn ring that turns orange and red as you run low. Linux gets the ring style and the Service and Percentage shown settings. Each app has a new Live usage section in Settings.

### Changed

- Desktop apps reach parity with the phone apps: Windows and Linux cover all 24 services, with usage history charts and insights, Edit dashboard, Add account search, device-code, pasted-token and API-key sign-in, Codex reset auto-use, and a first-run welcome page. Windows uses a native title bar and navigation view with low and failing badges. Linux uses libadwaita dialogs and boxed lists. The Mac app gains an Add Account button in the sidebar and File › Add Account… (⌘N).

## 2.9.0-alpha.13 — 2026-10-28

### Changed

- Usage history shows the Weekly chart first and the 5-hour chart below it, on the dashboard card and the full history page.
- The live notification is simpler: the title says what is left in the focused window ("Weekly · 48% left"), and the line under it says when that window resets, then the other window. The estimate only appears when usage is running fast.
- Cursor cards say "Weekly" or "Monthly" instead of "Included usage · Weekly".

### Fixed

- The dashed projection on usage charts now climbs at your current pace up to the reset when you will not run out first, instead of drawing a flat line.
- Usage cards no longer show "Est. depleted" next to a limit that is already at 0%.

## 2.9.0-alpha.12 — 2026-10-24

### Fixed

- One UI 9 design: the floating provider tab bar's blur now follows the content as it scrolls underneath, instead of sometimes keeping the blur from when the page loaded.

## 2.9.0-alpha.11 — 2026-10-23

### Added

- Codex Meter for Mac (`macos/`): a native SwiftUI app with a menu bar meter that shows the allowance closest to running out, a panel with every provider's meters, a sidebar window with the same Codex, Claude Code and Cursor dashboards as the iPhone app, a Settings window (⌘,), Usage menu shortcuts (⌘R, ⌘1–⌘9), Open at login, and desktop widgets. It keeps refreshing, alerting, and auto-using expiring resets from the menu bar after its window closes.
- Codex Meter for Windows (`windows/`): a native WinUI 3 app for Windows 11 on x64 and ARM64, with Mica, a sidebar with Codex, Claude Code and Cursor dashboards, browser sign-in on an Accounts page, a full Settings page, and a notification-area icon that shows your remaining percentage, plus toasts. Run it with `--demo` to see sample data without signing in.
- Linux desktop app: a native GTK 4 + libadwaita app with a dashboard for Codex, Claude Code and Cursor, accounts, settings, a tray icon with your remaining percentage, desktop notifications, start at login, and credentials protected by the login keyring. It shares the Windows app's C# core. Each release includes a `.deb` and an AppImage for x86-64 and ARM64.
- iPad: the provider tabs become a sidebar (or a floating top tab bar the sidebar button toggles), with Settings at the bottom of the sidebar, so every connected provider is one tap away instead of behind a More tab.
- iPad: dashboards lay cards out in one, two or three columns from the width they actually get, so full screen, Split View, Slide Over and Stage Manager windows of any size re-flow live. Cards in a row share one height, the usage history chart keeps a full row, and the signed-out card stays card-sized.
- iPad keyboard and menu bar: ⌘1–⌘9 jump to a provider tab, ⇧⌘] and ⇧⌘[ move between tabs, ⌘R refreshes the visible tab and ⌘, opens Settings. With a trackpad or mouse, hovering scrubs the usage history charts and picker rows highlight.
- Apple Watch app (watchOS 26) with complications. It shows every provider the iPhone app tracks, one page per provider, with a ring, per-limit bars and the next reset. Circular, corner, rectangular and inline complications show the followed provider's main limit, plus a next-reset complication. Data comes from the iPhone over WatchConnectivity; tokens never leave the phone.

### Changed

- iOS catches up with Android's providers: the 21 providers Android added (Copilot, Kimi Code, Factory, Grok, Devin, Windsurf, Augment, Cline, OpenCode Go, MiniMax, Z.ai, Kiro, Amp, OpenRouter, Kilo, Codebuff, Synthetic, Chutes, v0, Warp) can be connected on iPhone too, each with its own tab, Keychain item and cache. Antigravity stays Android-only for now (its Google sign-in needs a local callback), and OpenRouter connects with an API key on iPhone.
- iOS Settings → Accounts matches Android: one Accounts row listing the connected services opens an Accounts page with the connected accounts (email · plan, or "API key" / "Signed in") and an Add account row that opens a searchable provider picker. The Cursor row now shows its email. One sign-in screen handles device codes, pasted tokens and API keys, and marks experimental providers.
- iOS first-run setup uses the same searchable multi-select provider picker as Android, and Settings → Providers lists only tabs that are on and connected accounts.
- iOS home-screen and lock-screen widgets can each show a chosen provider (Codex, Claude Code, Cursor or any connected provider). Existing widgets keep showing Codex.
- Wear OS follows all 24 providers, not only Codex. The phone sends every enabled or signed-in provider's latest usage to the watch. The watch app lists them with their logos, and tapping one makes tiles, complications and the live monitor follow it. By default the watch follows the phone's selected tab.
- Wear tiles and complications are named by role (Usage overview, Main limit, Second limit, Next reset, Live monitor, Both limits) and use each provider's own windows: 5h and weekly for Codex, monthly for Cursor, named extra limits for Claude Code and Copilot.
- "Refresh on phone" from the watch refreshes Claude Code, Cursor and the other providers too.

### Development

- `DashboardGrid` in CodexMeterCore decides columns and rows, with unit tests. `IPadLayoutTests` checks the columns, sidebar and shortcuts on iPad simulators, and iOS CI runs it on iPad Pro 13-inch (light and dark), iPad Air 11-inch and iPad mini, uploading the stills as `ipad-gallery`. The main UI suite also runs on iPad Pro.
- `WatchProvidersSelfTest` covers watch meter ordering, the provider payload round trip and which provider the watch follows. `WatchSyncTests` covers the same on iOS.
- iOS CI builds the watch app on a watch simulator and uploads a `watch-gallery` artifact of screenshots.

## 2.9.0-alpha.10 — 2026-10-23

### Changed

- Settings cleaned up, with nothing removed. The main list is grouped as Accounts, Live usage and Usage, and **Now Bar** is the first row under Live usage with a summary of what starts it.
- **Now Bar → Start automatically → While using AI apps** is one switch row: the switch turns it on or off, and tapping the row opens the app list. The on/off subtitle and the long description are gone. The app list is one card, each app naming the dashboard it shows, with a single **Add an app**.
- **Providers** is now **Dashboard tabs**, with a one-line hint. **Accounts** is one card ending in **Add account**.
- **Refresh & dashboard**: refresh mode and interval are one list (Automatic, or every 5 minutes to 2 hours). The eight Codex card switches are gone because **Edit dashboard** already has them; it now asks which tab to edit.
- **Reset credits** has its own page. Follow-up options (when to use a reset, the threshold, the window) only appear once their switch is on.

### Fixed

- Show in AI apps is now reliable and near-instant. It used to guess the app in front from "new screen" events, which launchers don't always send. Reopening an app from Recents or its icon could do nothing, going home could leave the notification stuck, and a 200 ms event batching delay made timing uneven. It now shows the moment a matched app's screen opens, double-checks which app window is actually in front on a background thread every time anything changes, gets each change with no batching delay, and hides about 0.6 s after you leave (was 1.5 s). Switching between matched apps swaps the provider in place, without hiding and re-showing. Because of this change, Android now describes app detection as able to view the screen. Codex Meter still reads only the package name of the app in front.

## 2.9.0-alpha.9 — 2026-10-23

### Added

- **Show in AI apps** (Settings → Now Bar → Show while an AI app is open, off by default): the live notification appears on its own while ChatGPT, Claude, GitHub, Grok or Kimi is open, showing that app's own provider (ChatGPT shows Codex, Claude shows Claude Code, GitHub shows Copilot), and goes away about a second after you leave. Each connected provider lists its official apps with a switch, and **Add an app** matches any other installed app. It finds the app in front through an Android accessibility service that only reads the app's name: no screen content, no taps or typing, and nothing leaves the phone. A monitor you started yourself or one started by a low allowance is never replaced, and dismissing it hides it until you leave that app.

## 2.9.0-alpha.8 — 2026-10-22

### Fixed

- One UI 9 design: the lighter grey band behind the floating back button is gone. SESL fades list edges on Android 16+ by erasing what the list drew there, and SESL's settings list draws its cards as a grey background under black gaps, so the fade uncovered that grey. Every One UI 9 list now fades into the exact page color instead.
- One UI 9 design: the expanded header is as tall as on classic pages again. It was a status bar's height short, so the large title sat too high.

## 2.9.0-alpha.7 — 2026-10-22

### Fixed

- One UI 9 design rebuilt from scratch on SESL9's own page parts instead of the One UI 8 header. Headers are fully transparent: the large title collapses, then the back and action buttons float in their own pills while content scrolls under them and fades out below the status bar. No filled or rounded header box anywhere. The dashboard's provider tabs are a floating tab bar, and widget settings keep a floating Cancel / Save bar.
- Classic design is unchanged from alpha.6, with the collapsed header pinned at every scroll depth.
- Claude Code saved resets: sign-in and token refresh now ask for Claude Code's full scope list, so Anthropic treats the app as Claude Code. Existing sign-ins pick up the new scope on their next refresh. Settings → Refresh & usage → **Check with Anthropic** makes one fresh usage request and shows exactly what came back, with a Copy button.

### Changed

- Lock screen gauges lead with the weekly limit instead of the five-hour one. When a dial can only show one window (two providers on the Gauges widget, or the single Gauge widget), it now shows weekly on the main ring and five-hour as a thinner, lighter ring inside it, so both stay visible. On iOS, the circular lock screen widget puts weekly on the bold outer ring, and the rectangular and inline widgets list weekly first.

## 2.9.0-alpha.6 — 2026-10-22

### Fixed

- One UI 9 design: settings pages no longer wrap scrolled content in a filled box with One UI 8 corners. Content now fades under the floating buttons.
- Classic design: the collapsed header stays pinned while you scroll instead of scrolling away, and widget settings show the Cancel / Save bar again.
- Claude Code saved resets now show up for accounts that have them: usage and reset requests now identify as Claude Code, since Anthropic decides reset eligibility per client. Settings → Refresh & usage has a new **Your resets** row for Codex and Claude Code that shows the count and next expiry, or why no resets are offered.

### Changed

- Turning the One UI 9 design on or off restarts the app and reopens Settings → Appearance, so every page is rebuilt cleanly.

## 2.9.0-alpha.5 — 2026-10-22

### Added

- Claude Code saved resets (claude.ai Settings → Usage → Limit resets) now show on the Claude tab in the same Reset credits card and reset screen as Codex, with Reset for free, and Settings has the same before-expiry and running-low auto-use rules. Anthropic can hold a reset until you hit a usage limit; the button then stays off and the reset screen says why.

### Changed

- Settings → Appearance → One UI 9 design switches the app between its classic look and Samsung's One UI 9 design, in place, with no second app to install. One UI 9 uses SESL9's own components: the floating toolbar, the floating blurred tab bar, native fading list edges and the floating Cancel / Save bar in widget settings. The "Try One UI 9" row and the separate preview app are gone.

### Development

- The whole app now builds on SESL9 (vendored in `android/vendor/m2`) and needs JDK 25. The classic design restores SESL8's sizes and colors through generated resource overrides (`android/ci/classic-design-resources.py`). `-PoneUi9` is gone.

## 2.9.0-alpha.4 — 2026-10-22

### Added

- Settings → Appearance → Try One UI 9 opens the One UI 9 preview, a separate app that installs next to Codex Meter. It runs on Samsung's One UI 9 (SESL9) libraries and uses their One UI 9 components: the floating toolbar, the floating blurred tab bar, native fading list edges and the floating Cancel / Save bar in widget settings. The standard app keeps its One UI 8 design.

### Changed

- The Codex tab's title now reads "Codex", like the Claude Code and Cursor tabs.
- Edit dashboard is per provider: each tab keeps its own card order and hidden cards, and the editor lists only the cards that provider reports (Codex keeps its existing layout).
- Cursor limits follow Cursor's current plans. Current plans show one "Included usage · Weekly" card plus any "Additional usage" cap. Legacy monthly plans (Pro, Pro+, Ultra) show "Included usage · Monthly", the "Cursor models" and "Other models" pools, and on-demand spend. The outdated "Auto + Composer" and "API models" labels are gone, and Cursor card titles no longer truncate.
- Antigravity, Augment, Chutes, Codebuff, Devin, Factory, Grok, Kilo Code, Kiro, Synthetic and Z.ai now show their own logos in tabs, Accounts, Add account, first-run setup and widgets, instead of a letter in a box.

### Development

- Self-tests cover Cursor weekly vs legacy plans and the per-provider dashboard sections.
- Android: AGP 9.4.1, Gradle 9.8.2, Wear Tiles 1.6.2, ProtoLayout 1.4.2, androidx.core 1.19.1, Guava 33.7.2.
- `-PoneUi9=true` builds the One UI 9 preview (`dev.bennett.codexmeter.oneui9`). It needs JDK 25 and GitHub Packages access, or SESL9 in `android/vendor/m2` (`android/ci/vendor-sesl9.sh`).

## 2.9.0-alpha.3 — 2026-10-21

### Changed

- Lock-screen widgets now show the same providers as the rest of the app. A widget you haven't set up shows the providers you're signed in to, in tab order, each labeled with its name and icon, instead of falling back to a single provider.
- New Settings → Lock screen widgets page lists every Codex Meter widget on the lock screen and opens its settings to pick providers and meters, since One UI often skips the widget's own setup screen.
- Lock-screen gauges only show meters a provider reports: a Cursor gauge shows its included-usage dial instead of an empty 5-hour dial, and a single meter draws one centered dial.
- The Bars lock-screen widget is gone from the picker. Bars already placed now draw dials.

## 2.9.0-alpha.2 — 2026-10-21

### Changed

- First-run setup now asks which providers to track (Codex, Claude Code, Cursor; nothing preselected), then walks through signing in to each one, with Skip for now on every sign-in step. Android and iOS.
- Upgrading installs that never chose providers start with only Codex on (plus any provider already signed in), so a Codex-only install shows no tab bar.
- Accounts moved off the dashboards: Settings opens with a compact Accounts list, one row per provider on the dashboard with its email and plan, to sign in or out. Settings → Providers shows who is signed in.
- Home-screen widgets can show any provider, and larger sizes can stack several providers.
- The lock-screen widget picker is down to three widgets (Gauge, Gauges, Bars) that work with any provider. The seven older lock-screen widgets are hidden from the picker but keep working where they are already placed.
- Widget meter labels no longer start with "Codex ·".

### Development

- Self-tests cover the upgrade default for provider tabs and the provider-count-aware setup steps.

## 2.9.0-alpha.1 — 2026-10-19

### Added

- Provider switcher: stock One UI bottom tabs (oneui-design `BottomTabLayout`, icon over label) on the dashboard switch between Codex (default, unchanged) and Claude Code, and the large title follows the selected provider. Claude Code signs in with a Claude account through the same OAuth + PKCE loopback flow as the Claude Code CLI. Its cards follow the `limits` list from the route behind Claude Code's `/usage`: usually just 5-hour and weekly, plus a model-only allocation such as Fable when the account has one, and extra usage when enabled. Providers are pluggable through `UsageProvider`.
- Claude Code usage history, burn charts, and pace estimates are kept separately from Codex.
- Home-screen widgets can show Claude Code (widget settings → Provider); tapping one opens the Claude Code tab.
- iOS: a bottom provider switcher with a Claude Code tab (Claude sign-in by pasting the code Claude shows, usage cards driven by the same `limits` list, plan badge, demo data).
- Background refresh covers Claude Code at most every 30 minutes with a one-hour back-off after HTTP 429, and keeps running when only one provider is signed in.
- Cursor tab on Android and iOS: sign in with Cursor through the same browser login the Cursor editor uses (no code to paste), then see included usage for the billing cycle, Auto + Composer and API model pools, on-demand spend in dollars, the plan badge, and the reset date. Background refresh checks Cursor at most every 15 minutes.
- Settings → Providers chooses which providers appear on the dashboard and in what order (drag to reorder, like Edit dashboard; all on by default, at least one stays on). With two or more on, only their tabs show; with one on, the bottom tabs are hidden. Tabs and settings rows use each service's own mark (OpenAI, Claude, Cursor) from Simple Icons. On iOS the switcher is now the native tab bar.

### Development

- Self-tests cover provider ids/defaults, Claude usage parsing (fractional-second ISO resets, null windows, the `limits` list with Fable-only and unknown scoped meters, extra usage, plan badges), the Claude authorize/token request shapes, and Claude refresh pacing.
- Self-tests (Android and `CodexMeterCore`) cover Cursor usage parsing (epoch-ms and ISO billing cycles, string-encoded numbers, computed plan percent, personal vs team on-demand caps, plan badges), the PKCE login/poll URLs, JWT expiry, token parsing, and auth-error detection.
- Self-tests cover the enabled-provider list (defaults, unknown ids, saved tab order, keeping the last provider on, and selection fallback); the iOS demo gallery captures the two-tab, single-provider, and Providers settings screens.

## 2.8.0 — 2026-08-14

### Added

- Free-tier monthly Codex window support: when a paid plan expires to Free, OpenAI's ~30-day monthly limit is parsed and shown across the dashboard, usage history, widgets, Wear, Now Bar, alerts, and adaptive refresh instead of failing with "no recognizable Codex usage data" and leaving a stale Pro badge (#92).
- Opt-in diagnostic log tracing and export (unlock via About header taps) with sanitized JSONL logs for process lifecycle, refresh, OAuth, updates, widgets, Now Bar, and Wear sync (#91).
- Usage-history Customize checklist so chart guide, previous-window list, insight rows, and value estimates can be shown or hidden individually; defaults are decluttered (#89).

### Development

- Monthly-window self-tests cover free-tier parsing, 28/31-day drift, long-window fallbacks, and the downgrade→resubscribe flow; diagnostic sanitizer coverage redacts credentials, emails, JWTs, and OAuth query params (#91, #92).
- Removed the one-time alpha bootstrap workflow now that the `alpha` branch exists, and documented release-channel etiquette for agents (#90).
- Previously shipped to the alpha channel as 2.8.0-alpha.1.

**Full Changelog**: https://github.com/BenItBuhner/Codex-Meter/compare/v2.7.0...v2.8.0 <!-- pragma: allowlist secret -->

## 2.7.0 — 2026-08-01

### Added

- Alpha release channel with one-tap in-place switching: Settings → Updates → Update channel opts into signed alpha builds, and returning to stable installs in place with no uninstall or data loss because alpha builds share the stable signing key and version code (#88).
- Scrubbable usage-history analytics with per-window insights and plan value estimates (#87).

### Development

- New `alpha` branch (auto-created by CI after merge) feeds `v*-alpha.N` tags; release CI publishes them as GitHub prereleases, never marks them latest, and enforces the shared-versionCode invariant that keeps channel switching downgrade-free (#88).
- Channel-selection self-tests and source guards cover stable/alpha update picks, alpha-to-alpha upgrades, stable promotions, and the return-to-stable flow (#88).

**Full Changelog**: https://github.com/BenItBuhner/Codex-Meter/compare/v2.6.10...v2.7.0 <!-- pragma: allowlist secret -->

## 2.6.10 — 2026-07-31

### Fixed

- Restored dashboard auto-hide for empty usage-credit, reset-credit, and missing-window cards. The 2.6.9 blank-placeholder behavior was intended for widgets only, not the home-screen dashboard (#85).
- Adaptive widget layouts no longer flip to two oversized dials after Spark/additional-limit meters are stripped from saved configs; multi-usage selections migrate to Codex 5-hour + weekly so tall Adaptive sizing keeps progress bars (#85).

### Development

- Shared `resolveVisibleForWidget` / `resolvedSingleUsageMetric` migration helpers cover layout, slot selection, config load, and lock widgets (#85).

**Full Changelog**: https://github.com/BenItBuhner/Codex-Meter/compare/v2.6.9...v2.6.10 <!-- pragma: allowlist secret -->

## 2.6.9 — 2026-07-31

### Changed

- Home and lock widgets no longer offer GPT-5.3-Codex-Spark or other model-specific additional limits; those stay on the in-app dashboard while widgets stick to Codex 5-hour/weekly, next-reset, and reset-credit meters (#84).
- Customize widget meters can be drag-reordered (handle or long-press) so slot priority matches the user’s order, matching Edit dashboard (#84).
- Edit dashboard / Settings visibility switches keep toggled-on sections on screen with a blank dash placeholder when OpenAI has not reported data yet, instead of auto-hiding empty cards inconsistently (#84).

### Fixed

- Selected widget meters that fail to resolve no longer collapse away; they keep a reserved blank dash slot (#84).

### Development

- Regression coverage and static checks updated for the Spark-free widget catalog, dashboard placeholder visibility, and widget meter drag reorder (#84).

**Full Changelog**: https://github.com/BenItBuhner/Codex-Meter/compare/v2.6.8...v2.6.9 <!-- pragma: allowlist secret -->

## 2.6.8 — 2026-07-30

### Added

- Home and Samsung lock widget layout and meter customization: choose Adaptive by size, Dials, or Progress bars, and pick which Codex 5-hour/weekly, Spark (and other additional limits), next-reset, and reset-credits meters fill the available slots (#81).

### Changed

- Reset-credit cards auto-hide when no resets are available (or inventory is unknown), even if the Edit dashboard / Settings toggle is on (#80).
- Usage history stays off the Android dashboard until OpenAI reports a 5-hour or weekly window that can feed a burn chart (#80).
- Usage-credit balances on iOS now hide when zero, near-zero, or negative, matching Android (#80).

### Fixed

- Low-usage alerts no longer re-fire every adaptive refresh when OpenAI's reset timestamp drifts slightly within the same usage window; dedupe uses the same reset-time tolerance as local usage history (#82).

### Development

- Expanded regression coverage for widget meter catalogs, capacity/layout preferences, stale meter fallbacks, reset-credit auto-hide, and low-usage alert dedupe (#80, #81, #82).

**Full Changelog**: https://github.com/BenItBuhner/Codex-Meter/compare/v2.6.7...v2.6.8 <!-- pragma: allowlist secret -->

## 2.6.7 — 2026-07-26

### Fixed

- Reset credits is now a real dashboard section that reorders and hides with the rest of the cards, so the usage-history chart (or any other card) can be placed below it instead of the reset-credit card being pinned to the bottom of the page.
- Reset-credit and usage-credit cards use bold in-card titles with left-aligned icon rows, matching the 5-hour, weekly, and usage-history cards, instead of external One UI section separators that looked inconsistent.

**Full Changelog**: https://github.com/BenItBuhner/Codex-Meter/compare/v2.6.6...v2.6.7 <!-- pragma: allowlist secret -->

## 2.6.6 — 2026-07-26

### Added

- Visibility switches on every row of the Edit dashboard screen so usage cards can be hidden or shown while rearranging them, including per-limit control over model-specific limits.
- Usage history is now its own dashboard section that can be reordered and hidden like the other usage cards, on the dashboard, in the edit screen, and in Settings → Refresh & usage.

### Changed

- 5-hour and weekly burn charts hide from the usage-history card and the full history screen while OpenAI has not yet reported those windows, replacing blank "Waiting for usage data" graphs with a short hint.
- Dashboard visibility and hidden-section choices are included in settings transfer exports.

### Fixed

- Restored the One UI design for the reset-credit and usage-credit sections (left-aligned Separator + CardItemView rows with icons) that regressed when the dashboard-reordering branch superseded the earlier cleanup.

### Development

- Expanded dashboard-section regression coverage for the usage-history key and hidden-section CSV round-trips.

**Full Changelog**: https://github.com/BenItBuhner/Codex-Meter/compare/v2.6.5...v2.6.6 <!-- pragma: allowlist secret -->

## 2.6.5 — 2026-07-26

### Added

- Local usage history with burn charts and trend-aware pace estimates on Android (#68).
- Responsive single-dial home and lock widgets that adapt to available size, with clarified Both windows / 5-hour only / Weekly only allowance labels (#68).
- Samsung One UI Watch modular tile metadata (2×2 overview and 2×1 focused tiles), redesigned Wear tiles with One UI Sans and battery-style dials, and adaptive complications across short/long text, ranged/goal progress, and image slots (#67).
- Drag-to-reorder dashboard sections for the 5-hour limit, weekly limit, additional model limits, and usage-credit balance, with a One UI edit screen and Settings entry (#75).

### Changed

- Usage-credit balance cards auto-hide when the balance is empty, effectively zero, negative, or absent (#75).
- Widget allowance configuration uses shared One UI choice dialogs on phone and lock widgets (#68).

### Development

- Expanded regression coverage for usage-credit auto-hide, dashboard section order merging, Wear modular tile metadata, and widget configuration wiring (#67, #68, #75).

**Full Changelog**: https://github.com/BenItBuhner/Codex-Meter/compare/v2.6.0...v2.6.5 <!-- pragma: allowlist secret -->

## 2.6.0 — 2026-07-26

### Added

- Adaptive Automatic refresh mode (now the default) on Android and iOS that adjusts cadence from remaining quota, reset proximity, recent engagement, quiet hours, accelerated usage, and failure backoff (#71).
- Adaptive usage dashboard sections that preserve and render named additional rate limits such as GPT-5.3-Codex-Spark, hide missing standard windows instead of empty cards, and show purchased usage-credit balances separately from reset credits (#70).
- Dashboard visibility controls on Android and iOS so users choose which usage sections appear, with safe migration defaults (#70).

### Changed

- Bumped the phone app One UI design library to `0.9.14+oneui8` and refreshed `android/vendor/m2` so offline and release builds resolve the new AAR without GitHub Packages auth (#69).
- Wear freshness now follows the phone's effective adaptive refresh cadence (#71).

### Fixed

- One UI `CardItemView` / `SwitchItemView` RTL summary `ViewStub` inflation via the design-library update (#69).

### Development

- Expanded regression coverage for adaptive refresh policy and settings migration, plus adaptive usage parsing for partial, additional-only, and credit-only responses (#70, #71).

**Full Changelog**: https://github.com/BenItBuhner/Codex-Meter/compare/v2.5.0...v2.6.0 <!-- pragma: allowlist secret -->

## 2.5.0 — 2026-07-20

### Added

- Fully supported Wear OS companion distribution with a signed `CodexMeter-Wear-2.5.0.apk` attached directly to tagged GitHub Releases alongside the phone APK and shared SHA-256 checksums.
- Phone-owned Wear sync status for sign-in, refresh progress and errors, initial state hydration, plan and limit state, reset credits, stale data, and accelerated-usage settings.
- Wear-native overview, five-hour, weekly, reset, and monitor Tiles; five-hour, weekly, dual-usage, and next-reset Complications; and promoted Ongoing Activity / Live Update monitoring.

### Changed

- Rebuilt the Wear application and settings around the Android app's One UI dark design system, including matching typography and colors, 28dp cards, true pill controls, stateful touch feedback, One UI settings rows, rounded popup surfaces, and explicitly styled switches.
- Replaced the generated Wear launcher artwork with the canonical Android adaptive icon layers and official Codex notification mark.
- Updated the Wear dependency stack and compile platform for current Wear OS releases while retaining the Android 16 target behavior.
- Exhausted Now Bar and Wear monitor windows show their reset countdown instead of an unhelpful `0%`.

### Fixed

- Signing out now clears cached usage and active monitor state from the watch instead of leaving sensitive stale data visible.
- Wear refresh requests return useful progress and failure state, and opening the app hydrates existing Data Layer items instead of waiting indefinitely for another phone update.
- Removed release-accessible fake demo usage that could be mistaken for real synchronized account data.
- Tagged GitHub Releases now publish the Wear APK that CI already built and verified, rather than listing it only inside `SHA256SUMS.txt`.

### Development

- Added regression coverage for Wear sync clear/status payloads, pace settings, stale/account formatting, canonical icon parity, and public Wear release-asset publication.
- Validated the signed app, all five Tiles, all four Complications, One UI controls, and promoted ongoing notification on a Wear OS 6.1 large-round emulator.

**Full Changelog**: https://github.com/BenItBuhner/Codex-Meter/compare/v2.4.3...v2.5.0 <!-- pragma: allowlist secret -->

## 2.4.3 — 2026-07-19

### Fixed

- Android Appearance settings once again show the illustrated Light and Dark theme options side by side, while preserving System default behavior in the redesigned settings navigation.

**Full Changelog**: https://github.com/BenItBuhner/Codex-Meter/compare/v2.4.2...v2.4.3 <!-- pragma: allowlist secret -->

## 2.4.2 — 2026-07-19

### Added

- Off option for accelerated-usage warning sensitivity so pace estimates can stay on without orange warnings or matching Now Bar auto-start triggers (#57).
- Reset-credit expiration details on the dashboard and inventory, with soonest-expiring credit selection when redeeming (#56).

### Changed

- Android Settings now uses a compact hub with focused destinations for appearance, refresh and usage, notifications, Now Bar, updates, transfer, and privacy, revealing nested options only when their parent feature is enabled (#54).

### Fixed

- Onboarding card spacing and Settings bottom padding no longer collapse against adjacent cards or the screen edge (#52).

**Full Changelog**: https://github.com/BenItBuhner/Codex-Meter/compare/v2.4.1...v2.4.2 <!-- pragma: allowlist secret -->

## 2.4.1 — 2026-07-18

### Fixed

- Active Android Live Updates now rebuild immediately after promoted-notification access changes, allowing automatic Samsung fallback and explicit Android modes to adopt the newly available notification contract without waiting for another usage refresh.
- Live Update construction now adapts to both early Android 16's required colorization and newer uncolorized promotion rules, while notification and Now Bar Codex icons use SystemUI-compatible vector syntax.

**Full Changelog**: https://github.com/BenItBuhner/Codex-Meter/compare/v2.4.0...v2.4.1 <!-- pragma: allowlist secret -->

## 2.4.0 — 2026-07-18

### Added

- Wear OS companion app with phone↔watch usage and settings sync, plus tiles, complications, and Ongoing Activity monitoring (#37).
- Native iOS / iPadOS SwiftUI + WidgetKit client under `ios/`, with portable meters, reset credits, notifications, widgets, and Keychain-backed auth (#22).
- Android settings transfer: export and import selected sections (app settings, notifications, Now Bar, and ChatGPT authentication) from Settings, with explicit warnings when authentication tokens are included (#42).
- Configurable automatic update-check frequency (hourly through weekly) and optional notifications when a newer signed GitHub release is available (#38).
- Estimated usage-pace projections on dashboard cards, with One UI functional-orange accelerated-usage warnings and matching Now Bar auto-start / regress triggers (#47).
- Widget Background toggle in customize settings so the fill can be turned off entirely, matching official One UI widgets (#45).
- Optional Material You accent switch under Settings → Appearance so app accents can follow the system palette on Android 12+ (#44).

### Changed

- Default theme primary now uses Samsung's official One UI Primary (`#0381FE`) instead of the lighter SESL sample blue (#44).
- Widget opacity control now uses three discrete fill strengths (56% / 88% / 100%) instead of four, aligning with current Samsung One UI widget transparency steps (#45).
- Centralized observation-based reset fallback timing across the dashboard, widgets, Now Bar, and Wear surfaces (#47).

### Fixed

- App update and release-history loading now use a centered One UI spinner instead of clipped status text, and idle update cards no longer reserve empty status-line height (#35).
- Live usage monitor progress uses a plain progress dot, and Now Bar / notification Codex logos adapt to light, dark, and accent surfaces without a baked white square (#36).

### Development

- Restructured the repository into `android/` and `ios/` project roots with thin root wrappers and CI paths pointed at the Android Gradle tree (#40).
- Fixed Cloud Agent setup to invoke `android/gradlew` after the monorepo move (#43).
- Expanded regression coverage for settings transfer, update-check frequency, usage-pace estimates, widget fill controls, Material You preferences, and Wear sync contracts (#37, #38, #42, #44, #45, #47).

**Full Changelog**: https://github.com/BenItBuhner/Codex-Meter/compare/v2.3.3...v2.4.0 <!-- pragma: allowlist secret -->

## 2.3.3 — 2026-07-17

### Added

- Now Bar percentage-mode setting (Auto / 5-hour / Weekly) so users choose which remaining percentage drives the live-monitor progress pill, with Auto locking to the auto-start trigger window (#33).
- A `W` prefix on weekly-focused Live Update critical percentage text so compact Now Bar labels stay unambiguous (#33).

### Changed

- Normalized app, widget, and OAuth action buttons to a full-pill corner radius with consistent 18sp bold labels (#32).
- Changing the percentage mode safely re-posts an active monitor, stops the session if posting fails, and restores Auto to the original auto-start lock instead of recomputing lower-remaining (#33).

### Development

- Expanded regression coverage for Now Bar percent-mode selection, settings-change focus resolution, and failed applyPercentModeChange cleanup (#33).

**Full Changelog**: https://github.com/BenItBuhner/Codex-Meter/compare/v2.3.2...v2.3.3 <!-- pragma: allowlist secret -->

## 2.3.2 — 2026-07-15

### Added

- Automatic, Android Live Update, and Samsung compatibility display modes for the live usage monitor, including manual overrides for firmware that reports promotion support incorrectly (#29).
- In-app diagnostics for blocked app or live-monitor notifications, plus Samsung developer-option and firmware troubleshooting guidance (#29).

### Changed

- Automatic mode now keeps Android 16 Live Update promotion and Samsung's private ongoing-activity payload mutually exclusive, selecting the Samsung-compatible path when Galaxy firmware denies platform promotion (#29).
- Changing display modes safely re-posts an active monitor, while failed updates clear stale active state instead of leaving the monitor stuck (#29).

### Fixed

- Restored Now Bar presentation on compatible Samsung firmware where third-party Android Live Updates remain ordinary notifications, while retaining the standard notification fallback on unsupported firmware (#29).

### Development

- Added regression coverage for display-mode normalization and firmware-dependent mode resolution (#29).

**Full Changelog**: https://github.com/BenItBuhner/Codex-Meter/compare/v2.3.1...v2.3.2 <!-- pragma: allowlist secret -->

## 2.3.1 — 2026-07-14

### Added

- Configurable Now Bar auto-start when remaining allowance reaches a selected threshold for five-hour, weekly, or both windows, with dismiss suppression for the remainder of that monitor window (#26).
- Rendered GitHub release-note Markdown (headings, lists, emphasis, and links) in the App update What's new section and on each Release history card (#25).

### Changed

- Treats every release before 2.3.0 as irreversible for in-app installs and sends users to the GitHub release page instead, because those builds lacked a working updater against the canonical repository (#25).

### Development

- Expanded regression coverage for Now Bar auto-start thresholds and release-note Markdown / irreversible-update policy (#25, #26).

**Full Changelog**: https://github.com/BenItBuhner/Codex-Meter/compare/v2.3.0...v2.3.1 <!-- pragma: allowlist secret -->

## 2.3.0 — 2026-07-14

### Fixed

- Rebuilt the Android 16 live usage notification on a dedicated default-importance channel, removed conflicting legacy Samsung metadata, and exposed actual Live Update promotion state for compatible Samsung Now Bar surfaces (#21).
- Improved reset-duration contrast on dashboard usage cards and hid misleading reset countdowns while a usage window remains completely unused, including home and lock-screen widgets (#23).
- Restored in-app update discovery and project links by pointing them at the canonical repository instead of a stale fork (#24).

### Development

- Centralized production GitHub release URLs and added regression guards that prevent the stale update source from being reintroduced (#24).

**Full Changelog**: https://github.com/BenItBuhner/Codex-Meter/compare/v2.2.0...v2.3.0 <!-- pragma: allowlist secret -->

## 2.2.0 — 2026-07-14

### Added

- Configurable reset-credit expiry reminders with multiple custom lead times, per-credit scheduling, reboot restoration, and automatic cancellation after sign-out or redemption (#15).
- A reminder action that opens the existing in-app confirmation before redeeming an expiring reset credit (#15).
- Secure in-app update discovery with daily checks, a dashboard update card, manual checks, and release history (#16).
- Verified APK installation that checks HTTPS trust, file size, SHA-256 integrity, package identity, version code, and signing certificate before handing an update to Android (#16).
- Upgrade recovery that preserves widget providers and options, then repairs existing widgets asynchronously after package replacement (#16).
- An optional live usage monitor showing real five-hour and weekly allowance values in Android 16 Live Updates and compatible Samsung Now Bar surfaces, with a standard notification fallback on earlier Android versions (#18).

### Changed

- The live usage monitor refreshes from new usage snapshots, restores after reboot or app replacement, marks unavailable windows clearly, and stops at the next valid reset or when dismissed, stopped, or signed out (#18).
- Reset-credit expiry reminders revalidate credit state immediately before notifying and coalesce duplicate scheduling state (#15).

### Fixed

- Dashboard usage-card labels now use theme-aware foreground colors and remain readable in dark mode (#19).
- Release-history toolbar and Android back navigation now return through the update flow correctly (#16).
- Expired five-hour usage windows no longer prevent the live monitor from falling back to a future weekly reset (#18).

### Development

- Added a debug-only local release fixture for end-to-end updater testing without weakening production update trust (#16).
- Expanded regression coverage for expiry-reminder planning, release parsing and integrity checks, widget upgrade repair, live-monitor lifecycle, and dark-mode usage labels (#15, #16, #18, #19).

### New Contributors

- @Robertg761 made their first contribution in https://github.com/BenItBuhner/Codex-Meter/pull/18. <!-- pragma: allowlist secret -->

**Full Changelog**: https://github.com/BenItBuhner/Codex-Meter/compare/v2.1.0...v2.2.0 <!-- pragma: allowlist secret -->

## 2.1.0 — 2026-07-13

### Added

- A resumable four-step One UI onboarding flow for first launch, including sign-in, skip, upgrade, and predictive-back handling (#13).
- A responsive light/dark OAuth completion page that returns users to the app after browser sign-in (#13).
- Optional notifications when five-hour or weekly allowances unexpectedly refill before their scheduled reset (#12).
- An independent notification preference for increases in available reset credits (#12).

### Changed

- Settings now uses an expanded, collapsible One UI toolbar that keeps primary controls within one-hand reach (#9).
- Local-data and privacy details now live in a dedicated Settings section instead of the dashboard (#10).
- Reset-credit observations are coalesced across usage and detail responses to prevent duplicate increase notifications (#12).

### Fixed

- Suppressed false refill celebrations after reset-credit redemption, including delayed backend propagation (#12).
- Retried credit notifications when Android previously blocked application- or channel-level delivery (#12).
- Cleaned up abandoned OAuth services when onboarding is skipped and hardened callback handling across Android versions (#13).

### Development

- Removed obsolete release binaries, recovery documents, generated caches, and superseded direct-build tools (#11).
- Documented the Android toolchain, package-authentication requirements, and release validation path for cloud builds (#8).

## 2.0.0 — 2026-07-12

### Added

- Samsung One UI-native dashboard, settings, widget configuration, and About surfaces.
- Responsive ring, four-dial, and battery-list home-screen widget layouts.
- Dedicated five-hour and weekly Samsung lock-screen widget providers.
- Updated adaptive icons, theme assets, previews, opacity controls, and usage wave presentation.
- Gradle wrapper and reproducible Android build configuration with vendored OneUI-Design metadata.

### Changed

- Reworked navigation, account controls, refresh preferences, and notification settings around SESL components.
- Updated widget rendering and sizing to follow the dimensions supplied by Android and One UI hosts.
- Simplified the release build script to use the Gradle Android plugin.

### Fixed

- Prevented the One UI pull-to-refresh indicator from crashing when its four-dot drawable starts.
- Added deduplicated low-usage alerts for both usage windows and notifications when reset-credit inventory increases.
- Decoupled reset-time reminders from the low-usage threshold and added an immediate notification test action.

## 1.7.0 — 2026-07-11

### Added

- Native lock-screen countdowns for the five-hour and weekly reset timestamps.
- Local countdown updates that do not require additional server requests.
- Reset-alert preferences for silent, notification-sound, and alarm-sound delivery.
- Per-limit alert selection and remaining-percentage thresholds.
- Alarm restoration after reboot and application replacement.

### Changed

- Revised Samsung-style lock-screen gauge geometry with a heavier stroke, smaller diameter, lower visual center, and more deliberate bottom gap.
- Reset alerts now trigger a background usage refresh and update all widget surfaces after the scheduled reset time.

### Security and behavior

- Notification permission is requested only when alerts are enabled on Android 13 or later.
- Exact-alarm capability is checked on supported Android versions; the scheduler falls back to an inexact idle-aware alarm when unavailable.
- Signing out cancels pending reset alerts.

## 1.6.0 — 2026-07-11

### Added

- Detailed Codex reset-credit inventory, expiration display, confirmation, and redemption.
- Automatic usage and reset-credit refresh after a successful redemption.
- Both-window, five-hour-only, and weekly-only widget configurations.
- Optional reset-credit count, expiration, and reset action on widgets.

### Changed

- Supersampled lock-screen ring and gauge geometry.
- Native Android text overlays and native bar progress elements for sharper Samsung lock-screen rendering.
- Single-measurement layouts now reclaim unused space.

## 1.5.0 — 2026-07-11

### Added

- Eight Samsung lock-screen/AOD picker entries: Numbers, Rings, Gauges, and Bars, each in Square (1×1) and Wide (2×1) sizes.
- Dedicated monochrome preview artwork and runtime renderers for every graphic lock-screen style.
- Size-aware lock-screen bitmap rendering using Samsung/Android host-provided `OPTION_APPWIDGET_SIZES` when available.

### Changed

- Preserved the existing square and wide numeric provider component names so installed 1.4.0 tiles remain valid after upgrading.
- Exposed graphic choices as separate provider components rather than relying on a lock-screen host configuration activity that One UI does not consistently surface.
- Extended the optional Samsung ServiceBox compatibility response to all eight style/size combinations.

### Verified

- Compiled and decoded all eight provider and companion metadata resources.
- Restricted lock-screen layouts to RemoteViews-safe `FrameLayout`, `TextView`, and `ImageView` classes.
- Signed with the same certificate as 1.2.0–1.4.0 for direct installation over the previous release.

## 1.4.0

- Replaced the legacy complication-marker provider with current One UI monotone AppWidget metadata and category routing.
- Added distinct 1x1 square and 2x1 wide lock-screen/AOD providers.
- Exported the compact providers so Samsung SystemUI can deliver update broadcasts.
- Reduced lock-screen layouts to RemoteViews-safe FrameLayout/TextView trees.
- Added Samsung companion metadata, the private 0x2000 widget category, and an optional ServiceBox RemoteViews response path.


## 1.3.0 — 2026-07-11

### Added

- Toggleable widget title, disabled by default for new and existing widget configurations.
- Samsung One UI compact lock-screen complication provider with standard keyguard fallback.
- Samsung One UI Home native frame/blur metadata, supported cell-size metadata, and size-specific picker previews.
- Samsung integration status and lock-screen setup guidance in Settings.

### Changed

- Reworked One UI 8+ app mode with a larger viewing-area header, Samsung-blue section labels, flat grouped cards, Galaxy-style spacing, and compact toolbar controls.
- Removed app-drawn corner rounding from Samsung One UI widget surfaces so the launcher can own the frame.
- Switched widget text to Samsung's `sec` family when available, with normal platform fallback elsewhere.
- Version 1.3.0 reuses the 1.2.0 signing certificate and supports in-place installation.

### Fixed

- Removed the default `CODEX` text from picker previews and initial widget layouts.
- Made successful snapshot persistence and refresh-error clearing atomic.
- Suppressed misleading red refresh warnings while a newly fetched snapshot is still current.
- Removed clipped toolbar buttons and inconsistent control minimum heights.

## 1.2.0 — 2026-07-10

### Added

- Automatic, Large, and Maximum ring/gauge sizing policies.
- Fully transparent widget backgrounds.
- Five- and ten-minute best-effort refresh choices using chained one-shot jobs.
- Separate Material expressive and One UI visual-language choices for the app and each widget.
- Large and maximum ring/dial layouts with orientation-aware launcher sizing.
- New progress-terminal adaptive icon and monochrome themed icon.

### Changed

- Reworked app cards, buttons, dropdowns, spacing, and corner radii into consistent shadow-free surface systems.
- Normalized widget bitmap density so graphics fill high-density screens correctly.
- Ring and dial resize updates now render one bitmap tier at a time to avoid Binder transaction overflows.
- Increased the widget provider's supported maximum dimensions.

### Fixed

- Undersized circular graphics on high-density devices.
- Graphic-tier selection that previously underestimated the widget's current portrait or landscape dimensions.
- Inconsistent overlapping shadows and radii in the application UI.

## 1.1.0 — 2026-07-10

### Fixed

- Added the missing `ACCESS_NETWORK_STATE` permission required by connectivity-constrained `JobScheduler` jobs.
- Prevented background scheduling errors from crashing OAuth completion, later launches, boot handling, or widget refreshes.
- Returned a successful browser callback immediately after encrypted credentials are committed.
- Preserved authenticated state when the initial usage request or post-login scheduling fails.
- Added a deep link and explicit browser button for returning to the application.
- Cleared stale OAuth state and hardened repeated-launch behavior.
- Corrected bar progress direction when displaying percentage used.

### Added

- Adaptive, bars, rings, dials, and minimal widget styles.
- Responsive Android 12+ `RemoteViews` layouts for multiple launcher sizes.
- Compact and comfortable density choices.
- Four additional accents and a monochrome option.
- Additional background transparency, reset-label, plan-label, updated-time, and refresh-button controls.
- In-application live widget previews.
- Original progress-knot adaptive and monochrome application icon.

## 1.0.0 — 2026-07-10

- Initial native Android application, OAuth login, Codex usage retrieval, and home-screen widget release.
