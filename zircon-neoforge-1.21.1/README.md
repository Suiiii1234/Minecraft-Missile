# Zircon (NeoForge, Minecraft 1.21.1)

3M22 Zircon hypersonic cruise missile. Models are built in Blender by `tools/build_assets.py`.

## Install
Put the jar from the `zircon` workflow run (Actions tab, "zircon" artifact) into `mods/`.
Needs NeoForge 21.1 for Minecraft 1.21.1. Incoming is optional (see Explosion).

## Play
Take the **Target Designator** from the "Zircon" creative tab, look at a block 60 or more blocks away and
right-click. A launcher appears beside you on open ground, fires, and reloads itself after 5 seconds.

To fire from a launcher of your own, place it, load it with a **Zircon Missile** and sneak + right-click it
with the designator. Operators and command blocks: `/zircon fire <launcher> <target>`.

Flight: vertical boost, booster separation, high scramjet cruise, steep dive.

## Explosion
With [Incoming](https://www.curseforge.com/minecraft/mc-mods/incoming) 3.14.2 or newer installed, the warhead
also sets off Incoming's cruise missile explosion for the visuals and sound. Zircon always makes its own
crater and damage.

## Config
`<world>/serverconfig/zircon-server.toml`: `cruiseSpeed`, `blastRadius`, `minRange`, `maxRange`, `destroyBlocks`,
`autoDeploy`, `reloadSeconds`, `incomingExplosion`.

## Models
`blender/zircon_missile.blend` opens in Blender. To regenerate every model, texture, sound and data file:

    pip install bpy pillow numpy soundfile
    python tools/build_assets.py

The script overwrites hand edits. The shape is a stylised guess from public depictions, not real design data.
