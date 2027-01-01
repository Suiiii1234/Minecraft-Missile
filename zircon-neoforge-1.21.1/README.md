# Zircon (NeoForge, Minecraft 1.21.1)

3M22 Zircon hypersonic cruise missile. Models are built in Blender by `tools/build_assets.py`.

## Install
Put the jar from the `zircon` workflow run (Actions tab, "zircon" artifact) into `mods/`.
Needs NeoForge 21.1 for Minecraft 1.21.1. It is a standalone mod and does not need Incoming.

## Play
1. Place a **Zircon Launcher** with open sky above it.
2. Right-click it with a **Zircon Missile**.
3. Sneak + right-click the launcher with the **Target Designator** to link it.
4. Look at a block 48 or more blocks from the launcher and right-click.

All three are in the "Zircon" creative tab and have crafting recipes.
Operators and command blocks: `/zircon fire <launcher> <target>`.

Flight: vertical boost, booster separation, high scramjet cruise, steep dive.

## Config
`<world>/serverconfig/zircon-server.toml`: `cruiseSpeed`, `blastRadius`, `minRange`, `maxRange`, `destroyBlocks`.

## Models
`blender/zircon_missile.blend` opens in Blender. To regenerate every model, texture, sound and data file:

    pip install bpy pillow numpy soundfile
    python tools/build_assets.py

The script overwrites hand edits. The shape is a stylised guess from public depictions, not real design data.
