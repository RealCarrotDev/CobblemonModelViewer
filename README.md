# Cobblemon Model Viewer

Opens a Blockbench `.bbmodel` file in the real Minecraft + Cobblemon game and plays its animations live, without building a resource pack first.

## Start it

You need 64-bit Windows 10 or 11, a graphics card that runs Minecraft, and about 3 GB of free space. Nothing has to be installed.

1. Download the zip from **Releases** and unzip it into a normal folder (not inside the zip).
2. Double-click `Test my model.bat`.

The first start downloads Java, Minecraft, Cobblemon and the other mods, so it takes a few minutes. After that it takes about a minute.

- Double-click `Test my model.bat`, or drop a `.bbmodel` file on it.
- In the window, click **Open** or drop a file onto it.

## What it does

- A list of every animation in the file, and **Auto** to play them all. `♪` has sounds, `*` has particles
- Reloads the model when you save in Blockbench
- **L / R shoulder**: puts the model on a test player who can stand, walk or sneak, drawn by Cobblemon's own shoulder code
- **On water / Underwater**: puts the model in a tank of real water, with a control for how deep it floats
- **Variant**: switches between the textures in the file (normal, shiny and so on)
- **Texture**: the flat texture next to the model, with zoom and pixel positions
- **Animated textures** play on the model and in the texture window, with the speed, order and blending set in Blockbench. Frames can be stacked in one tall picture, or be separate textures called `name_1`, `name_2`, `name_3`
- **Glow**: a texture with `emissive` or `glow` in its name is drawn as a glowing layer over the texture it belongs to (`fox_emissive` over `fox`). Use **Night** to see it better
- **Particles**: search and play every particle in Cobblemon, or open your own `.particle.json` from Snowstorm (or drop it on the window). Choose which locator it plays at. It reloads when you save
- **Sound**: search and play every sound in Cobblemon and Minecraft, or open your own `.ogg` (or drop it on the window). **With animation** plays it every time the animation starts
- Particle and sound keys in your animations play by themselves
- **Camera**: drag to turn (all the way over the top and underneath), right-drag or Shift + drag to move, mouse wheel to zoom. **Angle** jumps between front, left, back, right, top and below. `R` or **Reset view** puts it back
- `H` hides all buttons (handy for recording)

The buttons pick a matching animation by name:

| Button | Animation names it looks for |
| --- | --- |
| Ground | `ground_idle`, `idle` |
| L / R shoulder | `shoulder_left`, `shoulder_right` |
| On water | `water_surface_idle`, `surfacewater_idle`, `float` |
| Underwater | `underwater_swim`, `water_swim`, `swim` |

## Good to know

- On the shoulder, the game uses the species' `baseScale` and hitbox width to place the model. Set **Size** and **Hitbox width** to match your species file.
- Cobblemon only shows cubes with box UV. Meshes and cubes with per-face UV are left out, and the viewer says so.
- A particle's picture should be next to its `.particle.json` file, or in its normal place in a resource pack.
- The shoulder view doesn't show particles.
- Sounds have to be Ogg Vorbis (`.ogg`), like in Minecraft. The viewer plays them at the same loudness from any distance; the real game makes them quieter further away.
- Cobblemon ignores animation keys on a model's top bone unless that bone is called `root_part` in the animation file. The viewer still plays them, and shows a yellow note so you know to rename it in your pack.

## Files

- `src/main/java/apt/BB.java`: turns a `.bbmodel` into Cobblemon's files
- `src/main/java/apt/Mine.java`: the viewer window
- `src/main/java/apt/Fx.java`: particles, `Snd.java`: sounds, `Btn.java`: the buttons
- `src/main/java/apt/Test.java`: starts the test world and opens the viewer

No game files, mods or models are included in this repository.

## Requests, changes and license

- **Found a bug or have an idea?** [Open a request](https://github.com/RealCarrotDev/CobblemonModelViewer/issues/new).
- **Changed something yourself?** You can change the viewer for your own use. If you want your change in the main version, make a pull request.
- **Please don't redistribute it.** Uploading or giving out copies, changed or not, needs written consent from RealCarrotDev.

See [LICENSE](LICENSE) for the details.
