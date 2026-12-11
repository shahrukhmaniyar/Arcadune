# Arcadune 1.1.9

Open games from other frontends, cheats from the library, a full-screen DS, and fixes.

## New

- **Open games from other frontends:** ZNeko, ES-DE, Pegasus and Daijisho can now start games in Arcadune. The game has to be in your Arcadune library too (add its folder under Settings → Directory), so saves, save states, settings and RetroAchievements are the same as when you start it from Arcadune. If it is not in the library yet, Arcadune says so. (issue #17)
- **Cheats from the library:** long-press a game and tap **Cheats** to look up cheats online or add your own before you play. Cheats switched on there are active from the moment the game starts, and the box shows how many are on. The option only shows on consoles whose emulator supports cheats. (issue #18)
- **DS Screen size:** the DS now has its own Screen size in the game menu (Settings → Screen size), for all DS games or one game. (issue #5)
- **Full-screen DS sideways:** with Stretch to fill, the main screen fills the whole phone with the controls on top, and the second screen floats over it in a small window. By default it sits on the right, under R and the swap button, clear of every button; with a controller connected it goes to the bottom right.
- **Small screen setting (DS):** put the floating screen in any corner, or hide it. You can also drag it anywhere and pinch to resize it in Edit Controls; picking a corner again puts it back. The swap button still switches which screen is big.

## Changed

- **Stretch to fill sideways now goes edge to edge,** behind the camera notch too, on every console. The buttons still keep clear of the notch.
- **DS screens keep clear of the buttons** at every Screen size: if a screen would sit on a button, it slides a little (or gets a little smaller) to make room. Screens you placed yourself in Edit Controls stay where you put them.

## Fixed

- **Starting a game from a frontend while another game was running** showed a black screen. You are now taken back to the running game with a message.
- **No sound after pausing**, when headphones, Bluetooth or a screen recorder changed the sound output while the game was paused. The game stayed silent until it was opened again; the sound now comes back.
- **Cheat names showed `&amp;` instead of `&`** (like "Mario `&amp;` Luigi"): they now show the plain character.
