# Arcadune 1.2.0

Sega Saturn shows its picture again, Sega CD gets its own page, each console keeps its own display filter, cheat files can be imported, and covers no longer vanish after a big import.

## New

- **Sega CD has its own library page.** Sega CD games used to be mixed in with Genesis cartridges; they now have their own page, and Genesis shows only cartridges.
- **Import cheat files.** The Cheats screen has a new **Import file** button that adds the cheats from a libretro `.cht` file on your phone. Like cheats found online, they start switched off. (Suggested by noroshia.)
- **Buttons can go down to 10% opacity** in Edit Controls (was 20%), for players who want the game almost free of overlays. (Suggested by noroshia.)
- **Display filter for each console.** In the in-game menu, Settings > Display filter with "All console games" now saves the filter for that console only, so Game Boy Advance can stay on LCD while NES uses CRT. Consoles you never changed keep using the filter in Settings. (Suggested by noroshia.)
- **A hint when the phone can't keep up.** If the sound keeps breaking up while a game's resolution is set above the lowest (PlayStation, PSP, 3DS, Dreamcast, Saturn), Arcadune says so once and names the setting to lower. On a Galaxy A50s, Ape Escape on SwanStation is smooth at 1x and 2x but breaks up from 3x.
- **Restart asks first.** Restart in the game menu now asks "Restart the game?" before it starts the game over, on the phone and on TV, since anything since your last save is lost.

## Removed

- **Saturn "Polygon mode" setting.** Its other choices froze the whole app as soon as a game started, with no way back into the menu. A choice saved before is ignored, so those games start again.

## Fixed

- **Covers could all go blank after copying a lot of games.** Covers were kept in Android's cache folder, which Android empties when storage runs low, so every cover had to download again. They are now kept in the app's own storage, and the covers you already have are moved over, so nothing downloads again. (Reported by noroshia.)
- **Sega Saturn showed a black screen** with the default YabaSanshiro emulator. The game was running, but its picture never reached the screen. Saturn games now show up. Saturn is a heavy console, so on older phones some games may run slowly.
- **Saturn BIOS files were not recognised** by their checksum (`saturn_bios.bin`, `sega_101.bin`, `mpr-17933.bin`). They are now found correctly.
