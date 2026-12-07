# Arcadune 1.1.8

Light guns, gamepad buttons per console, dark skins, the Game Boy clock kept, the Super Game Boy, and fixes from your reports.

## New

- **Light guns:** the NES Zapper, the SNES Super Scope and the Master System Light Phaser. Tap the picture to aim and shoot; the gun's buttons are on the skin. Known gun games (Duck Hunt, Hogan's Alley, Super Scope 6, Yoshi's Safari, Safari Hunt, Gangster Town and more) start on the gun by themselves. The gun choice is kept per game, so picking the Zapper for Duck Hunt does not change Contra. Change it in the game menu under Settings > Controller. (issue #12)
- **Gamepad buttons per console:** Settings > External devices now lists every console. Each one can have its own button mapping, showing only the buttons that console has with their real names, or use the mapping for all consoles. (issue #14)
- **Turbo buttons:** Turbo A, B, X, Y, L1 and R1 can be bound on a gamepad; held down, they press 10 times a second. (issue #14)
- **Dark skins:** every console with colours now has three looks: Console, Minimal and Dark. Consoles whose skin was already dark keep that look as Dark and get a new light Console look; nothing changes unless you pick it. (issue #7)
- **Super Game Boy:** with SameBoy on Game Boy, the new setting Super Game Boy adds the border and colours to games made for it (like Pokémon Blue). It takes effect when the game is opened again. (issue #16)
- **DS screen size:** the DS has its own Screen size in the game menu (for all DS games or one game), and Stretch to fill keeps the two screens side by side when the phone is turned. (issue #5)
- **PlayStation analog sticks setting:** "Analog sticks: The game decides / Always on" in the game menu, for the few games that read the sticks without switching them on.

## Fixed

- **Pokémon Gold, Silver and Crystal lost their clock** every time the game was closed. The cartridge clock is now saved next to the save file (as a .rtc file, the same name RetroArch uses) and read back when the game starts. (issue #15)
- **PlayStation DualShock gave no input in SwanStation** in games made before the DualShock, like the first Crash Bandicoot. 1.1.7 switched analog mode on for every game, and those games ignore a pad in analog mode. Now the game decides, as on the console, and in digital mode the left stick still presses the D-pad. (issue #7)
- **Ape Escape closed on start in SwanStation** when Resolution scaling was set high: the picture was bigger than the phone's graphics chip can hold. Resolution scaling now offers only the steps your phone's chip can hold (up to 16x on strong phones, 8x on a Galaxy A50s), a higher saved value is lowered to the highest that fits, and if the chip still refuses a size the game keeps going at the last size that worked.
- **DS 16:9 squashed both screens:** each screen now gets the shape, not the pair.
- **Arcade (6 buttons) had no letters** on its buttons in any look: now LP MP HP on top and LK MK HK below.
- **A look picked in Controllers jumped back** to the old one in the list after scrolling away (the game used the right one).
