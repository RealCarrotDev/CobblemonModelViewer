# Cobblemon Model Viewer

Opens a Blockbench `.bbmodel` file in the real Minecraft + Cobblemon game and plays its animations live, without building a resource pack first.

## Start it

You need 64-bit Windows 10 or 11, a graphics card that runs Minecraft, and about 3 GB of free space. Nothing has to be installed.

1. Download the zip from **Releases** and unzip it into a normal folder (not inside the zip).
2. Double-click `Test my model.bat`.

The first start downloads Java, Minecraft, Cobblemon and the other mods, so it takes a few minutes. After that it takes about a minute.

- Double-click `Test my model.bat`, or drop a `.bbmodel` file on it.
- In the window, click **Open model...** or drop a file onto it.

## What it does

- A button for every animation in the file, and **Auto** to play them all
- Reloads the model when you save in Blockbench
- **Left / Right shoulder**: puts the model on a test player who can stand, walk or sneak, drawn by Cobblemon's own shoulder code
- **Water surface / Underwater**: puts the model in a tank of real water, with a control for how deep it floats
- Switches between the textures in the file (normal, shiny and so on)
- **Show texture**: the flat texture next to the model, with zoom and pixel positions
- **Animated textures** play on the model and in the texture window, with the speed, order and blending set in Blockbench. Frames can be stacked in one tall picture, or be separate textures called `name_1`, `name_2`, `name_3`
- **Glow**: a texture with `emissive` or `glow` in its name is drawn as a glowing layer over the texture it belongs to (`fox_emissive` over `fox`). Use **Night** to see it better
- **Particles...**: search and play every particle in Cobblemon, or open your own `.particle.json` from Snowstorm (or drop it on the window). Choose which locator it plays at. It reloads when you save
- Particle keys in your animations play by themselves
- Drag to turn, mouse wheel to zoom

The buttons pick a matching animation by name:

| Button | Animation names it looks for |
| --- | --- |
| On the ground | `ground_idle`, `idle` |
| Left / Right shoulder | `shoulder_left`, `shoulder_right` |
| Water surface | `water_surface_idle`, `surfacewater_idle`, `float` |
| Underwater | `underwater_swim`, `water_swim`, `swim` |

## Good to know

- On the shoulder, the game uses the species' `baseScale` and hitbox width to place the model. Set **Size** and **Hitbox width** to match your species file.
- Cobblemon only shows cubes with box UV. Meshes and cubes with per-face UV are left out, and the viewer says so.
- A particle's picture should be next to its `.particle.json` file, or in its normal place in a resource pack.
- The shoulder view doesn't show particles.
- Sounds are off.
- Cobblemon ignores animation keys on a model's top bone unless that bone is called `root_part` in the animation file. The viewer still plays them, and shows a yellow note so you know to rename it in your pack.

## Files

- `src/main/java/apt/BB.java`: turns a `.bbmodel` into Cobblemon's files
- `src/main/java/apt/Mine.java`: the viewer window
- `src/main/java/apt/Fx.java`: particles
- `src/main/java/apt/Test.java`: starts the test world and opens the viewer

No game files, mods or models are included in this repository.
