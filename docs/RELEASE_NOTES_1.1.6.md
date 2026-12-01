# Arcadune 1.1.6

Screen size options, HD mode back, several fixes from your reports, and Dreamcast saves that work.

## New

- **Screen size:** in Settings > General, and per game in the game menu: Original, Stretch to fill, 4:3, 16:9, 3:2 or 1:1. With the Minimal skin, Stretch to fill puts the controls on top of a full-screen picture. The DS and 3DS keep their own two-screen layout. (issues #5, #6)
- **HD mode is back:** Settings > General has an HD mode switch with a quality slider (Low, Medium, High), like in Lemuroid. While it is on, the Display filter is not used and is hidden from the game menu. (issues #5, #6)
- **Ask before leaving a game:** Back and the exit button now ask "Leave the game?" first, so a stray tap does not end your game. The game pauses while the question is shown, and a gamepad can answer it (A leaves, B stays). You can turn it off in Settings > General. (issue #7)
- **More than one ROM folder:** Settings > Add another folder, for example one on internal storage and one on an SD card. Each extra folder has an X to stop using it. (issue #7)
- **BIOS page:** it shows how many BIOS files are found and has a "Pick BIOS files" button to add them from anywhere on your phone. (issue #7)
- **Update notice:** it has an X that hides it until the next version, and sideways it is one slim row instead of covering the screen. (issue #8)

## Fixed

- **Dreamcast could not save:** games said "No VMU found". Arcadune asked the Dreamcast core for the wrong controller name, so the memory card was never plugged in. Saves now work. This is likely also the cause of Jet Set Radio stopping at "The controller has been removed from Port A, or a VM is being recognized" (issue #9). The second controller slot is now empty by default instead of holding a rumble pack, and there is a setting in the game menu to add it back.
- **Crackling sound on GBA, Game Boy and arcade games:** the sound was converted to your phone's rate (48 kHz) by simple interpolation, which made the sharp square waves of these systems sound harsh and crackly (Golden Sun, Dragon Warrior and others). The sound now plays at the system's own rate and is converted with a proper filter, and the small speed correction that keeps the sound in step with the picture now uses a high-quality filter too instead of straight-line interpolation, which dulled and roughened the treble many times a second. A timing error that kept the sound buffer drifting on systems that run slightly under 60 fps (GBA, Game Boy, arcade) is also fixed. Thanks to the person on Reddit who reported it.
- **Big games opened slowly every time:** Dreamcast and PlayStation games are copied into Arcadune's cache before they start, which takes about 13 seconds for a 1.2 GB Dreamcast game. The cache was too small (1 GB on most phones), so that copy was thrown away after each game and made again at the next start. The cache is now bigger by default (about 3% of your storage, 4 GB on a 128 GB phone), and the game you played last is never removed from it. The first start of a game still takes the copy time; after that it opens in about a second. You can change the size in Settings > Advanced settings > Cache size limit.
- **BIOS files not found:** a BIOS file in a console's folder (for example a PS1 BIOS in a "PS1" folder) was added to the library as a game instead of being used as a BIOS. (issue #7)
- **PlayStation analog sticks:** the PlayStation core now starts with the DualShock controller, so games see the analog sticks. If you chose Standard before, that choice is kept. (issue #7)
- **Minimal skin upright:** it no longer draws a coloured body behind the buttons, the same as sideways. Only the outlined buttons show.
- **Crash with a gamepad on an empty library:** pressing L or R with no games in the library closed the app.
- **Crash when choosing a ROMs folder** from some screens.

## Other

- Android TV settings have Screen size and Ask before leaving a game.

Both APKs are signed with the same key as earlier releases, so you can install over your current version. `Arcadune.apk` (Lite) downloads each core the first time you use it; `Arcadune-full.apk` includes the default cores.
