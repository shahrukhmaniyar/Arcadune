# Arcadune

Arcadune is an open-source multi-system retro game emulator for Android built on Libretro. It combines console-authentic controller skins, 35 emulated systems across 52 Libretro cores, native RetroAchievements, portable save management, and a fast glassmorphic interface that works out of the box.

**Website:** [arcadune.github.io](https://arcadune.github.io)

<p align="center">
  <img src="docs/screenshots/library.jpg" alt="Library with Favorites, Recently Played, console tabs and bottom search" width="23%">
  <img src="docs/screenshots/snes.jpg" alt="Super Nintendo with its own console controller skin" width="23%">
  <img src="docs/screenshots/n64.jpg" alt="Nintendo 64 with its own console controller skin" width="23%">
  <img src="docs/screenshots/nintendo-ds.jpg" alt="Nintendo DS with dual screens and custom controller skin" width="23%">
</p>

<p align="center"><sub>The library, followed by Super Nintendo, Nintendo 64, and Nintendo DS console skins.</sub></p>

<p align="center">
  <img src="docs/screenshots/pause-menu.jpg" alt="Glassmorphic in-game menu with Save, Load, Achievements, Cheats, Fast-Forward and Settings" width="23%">
  <img src="docs/screenshots/achievements.jpg" alt="In-game RetroAchievements browser with Rich Presence, rarity and points" width="23%">
  <img src="docs/screenshots/achievement-detail.jpg" alt="Tap-to-inspect achievement details with points, rarity and type" width="23%">
  <img src="docs/screenshots/saves.jpg" alt="Saves and backups manager with folder export, single-game .srm export/import and zip backup" width="23%">
</p>

<p align="center"><sub>In-game menu, live RetroAchievements browser, tap-to-inspect trophy details, and the Saves &amp; backups manager.</sub></p>

## Download

**[Download Arcadune (Lite)](https://github.com/shahrukhmaniyar/Arcadune/releases/latest/download/Arcadune.apk)** (about 17 MB) — Downloads each console's emulator core automatically from Arcadune's GitHub Releases the first time you launch a game for that system, then plays offline.

**[Download Arcadune (Full)](https://github.com/shahrukhmaniyar/Arcadune/releases/latest/download/Arcadune-full.apk)** (about 129 MB) — Bundles all 29 default emulator cores inside the APK so every supported console works 100% offline from the start, while keeping 23 optional alternative cores available as lightweight on-demand downloads under **Settings > Change Cores**.

Both editions share the same package ID (`io.github.shahrukhmaniyar.arcadune`), so you can install either one on top of the other without losing your library, saves, or settings. All releases are available on the [Releases page](https://github.com/shahrukhmaniyar/Arcadune/releases). Arcadune requires Android 6.0 or newer and includes built-in update checks under **Settings > Updates**.

## What's New in 1.2.0

- **Sega Saturn games now show their picture:** they showed a black screen with the default emulator.
- **Sega CD has its own library page,** apart from Genesis.
- **Import `.cht` cheat files** from the Cheats screen.
- **Buttons can go down to 10% opacity** in Edit Controls.
- **Display filter for each console,** so handhelds can stay on LCD and home consoles on CRT.
- **A hint when the phone can't keep up** at a high resolution, naming the setting to lower.
- **Restart asks first,** on the phone and on TV.
- **Covers stay put** when Android clears app caches, for example after copying a lot of games.
- **Saturn BIOS files are recognised** correctly.

## What's New in 1.1.9

- **Open games from other frontends:** ZNeko, ES-DE, Pegasus and Daijisho can start games in Arcadune (the game also has to be in your Arcadune library).
- **Cheats from the library:** long-press a game and tap **Cheats** to set them up before you play.
- **Full-screen DS:** the DS has its own Screen size, and sideways Stretch to fill puts the main screen full screen with the second screen floating in a corner. Pick the corner or hide it with **Small screen**, or drag it anywhere in Edit Controls.
- **Stretch to fill goes edge to edge** sideways, behind the camera notch too, on every console.
- **Sound comes back after pausing** when headphones, Bluetooth or a screen recorder changed the sound output meanwhile.

The full list is in the [1.1.9 release notes](docs/RELEASE_NOTES_1.1.9.md).

## What's New in 1.1.8

- **Light guns:** NES Zapper, SNES Super Scope and Master System Light Phaser. Tap the picture to aim and shoot. Known gun games like Duck Hunt start on the gun by themselves, and the choice is kept per game.
- **Gamepad buttons per console:** each console can have its own mapping in Settings > External devices, with its own button names, plus Turbo A, B, X, Y, L1 and R1.
- **Dark skins:** every console with colours now has Console, Minimal and Dark looks.
- **Pokémon Gold, Silver and Crystal keep their clock** when the game is closed.
- **Super Game Boy** border and colours with SameBoy on Game Boy.
- **PlayStation:** DualShock works again in older games like the first Crash in SwanStation, Ape Escape no longer closes at a high resolution scale, and Resolution scaling goes up to 16x on phones whose graphics chip can hold it.

The full list is in the [1.1.8 release notes](docs/RELEASE_NOTES_1.1.8.md).

## What's New in 1.1.7

- **Sega SG-1000** is now its own console, with its own page, skin and RetroAchievements (its games used to be mixed in with the Master System).
- **SwanStation works:** the optional PlayStation emulator no longer shows a black screen.
- **Leaving from the game menu asks first:** Main Menu in the game menu now asks "Leave the game?" like Back and the exit button.
- **Smoother GBA sound:** the GBA emulator's sound smoothing is now on by default, which takes the harsh, crackly edge off the music in games like Golden Sun. You can turn it off per game with **Smooth sound** in the game settings. Game Boy and Game Boy Color now get an output filter like Pizza Boy's, which removes a thump on every note that sounded like crackle. Game Boy, Game Boy Color and GBA games now run at the console's own 59.73 frames a second, so their music plays at its true pitch.
- **No more crackling on phones that fall behind for a moment:** missed frames are now caught up instead of lost with their sound, the sound buffer grows by itself on phones that need it, and a short gap is smoothed over instead of clicking.
- **Sound in time with the picture:** Arcadune now uses Android's low-latency sound path, which took the sound delay on a Galaxy A50s from about 260 ms to about 80 ms (it was easy to hear in SNES games).
- **Jet Set Radio runs at its own speed** instead of twice as fast, with a smooth picture, and games that change their frame rate while running are followed.
- **Stretch to fill sideways** now fills the whole screen on Game Boy, Game Boy Color, N64, PSP and Dreamcast too.
- **PlayStation:** the left stick also works in older games that only read the D-pad (like the first Crash Bandicoot), and multi-disc PBP games no longer show the wrong disc in their name.

The full list is in the [1.1.7 release notes](docs/RELEASE_NOTES_1.1.7.md).

## What's New in 1.1.6

- **Screen size:** Original, Stretch to fill, 4:3, 16:9, 3:2 or 1:1, in Settings and per game. Stretch to fill with the Minimal skin puts the controls over a full-screen picture.
- **HD mode is back** in Settings > General, with a Low, Medium or High quality slider.
- **Ask before leaving a game:** Back and the exit button ask first (can be turned off).
- **More than one ROM folder,** and a **BIOS page** that shows what is found and lets you pick BIOS files.
- **Update notice** can be hidden until the next version.
- **Dreamcast saves fixed** (games said "No VMU found"), **big games no longer re-copied at every start** (bigger cache), **PlayStation analog sticks** work by default, and the **Minimal skin** has no body upright.

The full list is in the [1.1.6 release notes](docs/RELEASE_NOTES_1.1.6.md).

## What's New in 1.1.5

- **RetroAchievements sign-in fixed:** signing in worked, but the sign-in was not kept ("could not store your sign-in securely") on any phone. It is now stored properly, still encrypted. If you saw that message, sign in again once after updating.
- **Gamepad L/R in the library:** with a controller connected, L1/L2 and R1/R2 switch to the previous or next console.

The full list is in the [1.1.5 release notes](docs/RELEASE_NOTES_1.1.5.md).

## What's New in 1.1.4

- **Pull down to rescan:** scroll to the top of the game list and pull down, like in other apps, to rescan your ROMs folder (the same as Settings > Rescan). The whole list follows your finger, a small circular arrow turns as you pull (it takes a deliberate pull) and spins while the scan runs.
- **DS display filters fixed:** LCD and CRT were almost invisible on the DS (melonDS and DeSmuME). Each screen now gets its own filter strength, so they show properly.
- **Microphone question for the DS:** the "Enable microphone" card is gone. Android now asks once, the first time you start a DS game, and a refusal is never asked about again.

The full list is in the [1.1.4 release notes](docs/RELEASE_NOTES_1.1.4.md).

## What's New in 1.1.3

- **Buttons stay apart:** making buttons bigger in Edit Controls no longer piles them on top of each other. Groups like the A/B/X/Y diamond grow as one, and the size stops where everything still fits.
- **Fixed a game that would not start:** "Something bad happened with your save file" (from 1.1.0) could stop a game from opening on any console.
- **DS screens:** the DS now shows a big and a small screen sideways on both melonDS and DeSmuME, with Swap, filters and touch working, and also with a gamepad connected.
- **Immersive mode (off by default):** a soft blur fills the empty space around the game. Console skins keep their look, and the Minimal skins turn see-through.
- **Gamepad cursor in the library:** the selected cover now has a ring and the list scrolls with it.

The full list is in the [1.1.3 release notes](docs/RELEASE_NOTES_1.1.3.md).

## What's New in 1.1.2

- **Library fix:** if Android took back access to your ROMs folder, Arcadune could remove every game from your library. Games, favourites and saves are now kept, the library asks you to choose the folder again, and Factory reset keeps your folder. If you are on 1.1.0 or 1.1.1, please update.
- **Safer saves:** a save that cannot be read no longer starts the game empty, the replaced save is kept, and games with the same file name on different consoles no longer share a save.
- Downloaded cores are checked before they are used, and double-tapping a game no longer starts it twice.

## What's New in 1.1.1

- **Crash fix:** the app no longer closes when you open a choice dialog in Settings (Display filter, Viewport alignment, Vibrate on touch, Cache size limit and the like) or tap a console under Change Cores. If you are on 1.1.0, please update.

## What's New in 1.1.0

- **Ten new systems** (35 in total, 52 cores): Dreamcast, Saturn, 32X, 3DO, Atari 5200, Atari 8-bit, ColecoVision, C64, Apple II and MSX.
- **RetroAchievements** with a live in-game browser, offline unlock queue and encrypted sign-in. Hardcore Mode is built and tested but stays locked in public builds until RetroAchievements approves Arcadune ([compliance review](docs/HARDCORE_COMPLIANCE_REVIEW.md)).
- **Saves & backups manager** and per-game play time.
- **Faster fast-forward** (2x to 8x) on every console, including the DS, and a much quicker exit from a game.
- **Rebuilt controller layouts:** Exit is always on the controller, every console's buttons were arranged by hand with equal sizes and gaps, and the DS and 3DS have new defaults that adapt to your phone's shape.
- **Fixes:** gamepad shortcuts for Quick Save, Quick Load and Fast-Forward can now be set in Settings.

The full list is in the [1.1.0 release notes](docs/RELEASE_NOTES_1.1.0.md).

## Highlights

- **Native RetroAchievements (`rcheevos 12.5`):** Sign in once under **Settings > RetroAchievements** (with Android Autofill and hardware-backed Android Keystore `AES-256-GCM` token protection) to track trophies across NES/FDS, SNES, Game Boy, GBA, N64, DS, PlayStation, PSP, Dreamcast, Saturn, 3DO, Sega consoles, PC Engine, Arcade, ColecoVision, C64, Apple II, MSX, and more. Includes non-intrusive glassmorphic unlock popups with a synthesized **Unlock Chime** and **tactile haptic celebration**, live progress & active-challenge indicators, durable offline unlock & leaderboard queueing, Rich Presence, and an in-game **Achievements** browser with tap-to-inspect trophy details (`Points`, `Rarity`, `Missable` / `Progression` / `Win` tags).
- **29 Built-In Default Cores + 23 On-Demand Alternative Cores:** Every console works immediately with its default core, and **Settings > Change Cores** lets you download alternative cores on demand (such as `armGBA`, `gpSP`, `VBA-M`, `SameBoy`, `Mesen`, `Nestopia UE`, `Beetle Supafaust`, `bsnes`, `SwanStation`, `Beetle PSX`, `Beetle Saturn`, `Azahar`, `DeSmuME`, `ParaLLEl N64`, `BlastEm`, and more) and manage or clear cached downloads anytime.
- **Saves & Backups Manager:** Manage your progress directly from **Settings > Saves & backups** — inspect storage usage across in-game saves and save states, export all raw save files (`.srm`, memory cards, PSP/3DS saves) to a visible folder (`Documents`, `Downloads`, or SD card), export or import individual `.srm` game saves, or back up and restore everything (saves + crisp `256dp` save states) as a single `.zip` archive.
- **A Controller Made for Every Console:** Each system features its own sculpted controller skin in console-accurate colors (PlayStation & DualShock, N64, DS, 3DS, SNES, NES, Game Boy, GBA, Sega Genesis 3/6-button, Saturn & 3D Pad, Dreamcast, 3DO, PSP, C64, MSX, and more), plus a clean Minimal skin option.
- **3-Layer Studio Layout Editor:** Independently move and resize buttons, adjust individual game screens (including independent Top & Bottom screens on DS and 3DS), and drag the Portrait console background (`BG`) height with a live 3-layer stack (`BG` bottom -> `Screen` middle -> `Buttons` top) via **Game Menu > Edit Controls** or **Settings > Controllers**.
- **Glassmorphic In-Game Menu & Per-Game Settings:** Configure shaders (`Auto`, `Sharp`, `Smooth`, `CRT`, `LCD`), fast-forward speed (`2x`–`8x` with progressive speed LED pips), an always-on `EXIT` button plus optional `FAST`, Quick Save and Quick Load buttons, tilt sensor mappings, audio mute, and core variables globally for a console or **only for a single game**.
- **Built-in Cheats:** Search and apply cheats from the online Libretro cheat database matched by game title, or add custom cheat codes, from the pause menu or before you play: long-press a game in the library and tap **Cheats**. Cheats switched on there are active from the moment the game starts, and the box shows how many are on. The Cheats option only appears on consoles whose emulator supports cheats (not on 3DO, Neo Geo Pocket, Atari 2600/5200/7800/8-bit, Lynx, ColecoVision, Apple II and arcade).
- **Smart Library & Cover Manager:** Swipe smoothly across Favorites, Recently Played, and console pages with low memory usage and instant prefix search. Automatically fetches regional box art from the `libretro-thumbnails` mirror, lets you search Google Images with an editable query on long-press, re-fetches covers when you rename a game, and includes a batch **Cover Manager** for missing artwork.
- **30-Second Rewind:** Hold the **Rewind** button to step backward up to 30 seconds in real time on supported classic consoles.

### Supported Systems (35 Consoles & Home Computers)

| System | Built-In Default Core | On-Demand Alternative Cores (`Settings > Change Cores`) |
|---|---|---|
| **Atari 2600** | `Stella` | `Stella 2014` |
| **Atari 5200** | `a5200` | — |
| **Atari 7800** | `ProSystem` | — |
| **Atari 8-bit (400/800/XL/XE)** | `Atari800` | — |
| **Atari Lynx** | `Handy` | `Gearlynx` |
| **Nintendo (NES / FDS)** | `FCEUmm` | `Mesen`, `Nestopia UE`, `QuickNES` |
| **Super Nintendo (SNES)** | `Snes9x` | `Beetle Supafaust`, `bsnes` |
| **Nintendo 64 (N64)** | `Mupen64Plus-Next` | `ParaLLEl N64` |
| **Game Boy (GB)** | `Gambatte` | `armGBA`, `SameBoy`, `Gearboy`, `VBA-M` |
| **Game Boy Color (GBC)** | `Gambatte` | `armGBA`, `SameBoy`, `Gearboy`, `VBA-M` |
| **Game Boy Advance (GBA)** | `mGBA` | `armGBA`, `gpSP`, `VBA-M`, `Beetle GBA` |
| **Nintendo DS (NDS)** | `melonDS` | `DeSmuME` |
| **Nintendo 3DS (3DS)** *(64-bit ARM)* | `Citra` | `Azahar` |
| **PlayStation (PSX)** | `PCSX-ReARMed` | `SwanStation`, `Beetle PSX` |
| **PlayStation Portable (PSP)** | `PPSSPP` | — |
| **Sega Master System (SMS)** | `Genesis Plus GX` | `Gearsystem`, `PicoDrive` |
| **Sega Game Gear (GG)** | `Genesis Plus GX` | `Gearsystem` |
| **Sega SG-1000** | `Genesis Plus GX` | `Gearsystem` |
| **Sega Genesis / Mega Drive** | `Genesis Plus GX` | `BlastEm`, `PicoDrive` |
| **Sega CD / Mega-CD** | `Genesis Plus GX` | `PicoDrive` |
| **Sega 32X** | `PicoDrive` | — |
| **Sega Saturn** | `YabaSanshiro` | `Beetle Saturn` |
| **Sega Dreamcast** | `Flycast` | — |
| **NEC PC Engine / TurboGrafx-16 / CD** | `Beetle PCE Fast` | `Beetle PCE` |
| **3DO Interactive Multiplayer** | `Opera` | — |
| **SNK Neo Geo Pocket & Color** | `Beetle NeoPop` | `RACE` |
| **Bandai WonderSwan & Color** | `Beetle Cygne` | — |
| **ColecoVision** | `Gearcoleco` | — |
| **Commodore 64 (C64)** | `VICE x64` | — |
| **Apple II** | `AppleWin` | — |
| **Microsoft MSX / MSX2** | `fMSX` | — |
| **Arcade (FinalBurn Neo)** | `FBNeo` | — |
| **Arcade (MAME 2003-Plus)** | `MAME 2003-Plus` | — |
| **MS-DOS** | `DOSBox-Pure` | — |

*(Note: GB/GBC, Neo Geo Pocket/Color, and WonderSwan/Color each appear as dedicated console entries in the library, totaling 36 distinct `SystemID` targets.)*

## Using a frontend (ZNeko, ES-DE, Pegasus, Daijisho)

Arcadune opens games sent by other launchers. Add your ROM folder in Arcadune once (Settings → Directory) and let the scan finish: Arcadune plays its own library copy, so saves, save states and RetroAchievements stay the same.

- **ZNeko** (custom emulator): `-a android.intent.action.VIEW -d {file.uri} -t application/octet-stream -p io.github.shahrukhmaniyar.arcadune`
- **Daijisho** (new player, one argument per line, then set it as the platform's Default player under the pencil icon → Player settings):
  ```
  -n io.github.shahrukhmaniyar.arcadune/com.swordfish.lemuroid.app.shared.game.ExternalGameLauncherActivity
  -a android.intent.action.VIEW
  -d {file.uri}
  -t application/octet-stream
  ```
- **ES-DE** (custom `es_find_rules.xml` and `es_systems.xml` in ES-DE/custom_systems): an emulator `ARCADUNE` with the rule entry `io.github.shahrukhmaniyar.arcadune/com.swordfish.lemuroid.app.shared.game.ExternalGameLauncherActivity`, and the command `%EMULATOR_ARCADUNE% %ACTION%=android.intent.action.VIEW %DATA%=%ROMPROVIDER%`.
- **Pegasus** (metadata file): `launch: am start -n io.github.shahrukhmaniyar.arcadune/com.swordfish.lemuroid.app.shared.game.ExternalGameLauncherActivity -a android.intent.action.VIEW -d {file.uri}`

## Build from Source

Requires **JDK 17**, the **Android SDK**, and **NDK 26.3.11579264** (for compiling `libretrodroid` + `rcheevos`).

```bash
git clone --recurse-submodules https://github.com/shahrukhmaniyar/Arcadune.git
cd Arcadune

# Lite APK (downloads cores on demand)
./gradlew :lemuroid-app:assembleFreeDynamicRelease

# Full APK (29 default cores bundled + 23 optional cores downloadable on demand)
./gradlew :lemuroid-app:assembleFreeBundleRelease
```

On Windows, run `powershell -ExecutionPolicy Bypass -File scripts\fix-bundled-cores.ps1` once after cloning before building the full bundled APK.

Controller artwork is procedurally generated by code. After modifying a controller layout, regenerate its assets with `./gradlew -p tools/skin-studio art` (see [tools/skin-studio](tools/skin-studio/README.md)).

## Design & Author

Designed and maintained by **[Shahrukh Maniyar](https://shahrukhmaniyar.com)**, a UI/UX Designer and Art Director based in Mumbai.

**Website:** [shahrukhmaniyar.com](https://shahrukhmaniyar.com) · **Behance:** [behance.net/shahrukhmaniyar](https://www.behance.net/shahrukhmaniyar)

## Credits & License

Arcadune is free software released under the [GNU General Public License v3.0](COPYING).

- **Upstream Attribution & Modification Notice (GPLv3 §4–5):** Arcadune is a modified fork (2026, maintained by Shahrukh Maniyar) based on [Lemuroid](https://github.com/Swordfish90/Lemuroid) and [LibretroDroid](https://github.com/Swordfish90/LibretroDroid) by `Swordfish90`, which originated from [Retrograde](https://github.com/retrograde/retrograde-android). Original copyright notices are preserved in the source files.
- **Emulation Cores & Aggregate Distribution Notice (GPLv3 §5):** Bundled and on-demand [Libretro](https://www.libretro.com/) core `.so` binaries are built from source at [shahrukhmaniyar/ArcaduneCores](https://github.com/shahrukhmaniyar/ArcaduneCores) and loaded as separate shared libraries over the standard C Libretro API boundary under their respective upstream FOSS and non-commercial licenses. Every core, its license, and its upstream project URL are listed inside the app (**Settings > Info / About > Emulator Cores & Licenses**) and in [docs/HARDCORE_COMPLIANCE_REVIEW.md](docs/HARDCORE_COMPLIANCE_REVIEW.md).
- **Achievements Engine:** Native RetroAchievements integration is powered by [rcheevos](https://github.com/RetroAchievements/rcheevos), licensed under the MIT License.
- **Cheat Database:** Cheat codes are sourced from the [libretro-database](https://github.com/libretro/libretro-database), licensed under [CC BY-SA 4.0](https://creativecommons.org/licenses/by-sa/4.0/).
- **Privacy:** See [PRIVACY.md](PRIVACY.md) for full details on local storage, optional network endpoints, and credential protection.
