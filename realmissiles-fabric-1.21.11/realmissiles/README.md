# Real Missiles (Fabric, Minecraft 1.21.11)

**Not compiled or tested in game yet.** If the build fails, send the error text.

## Build
Easiest, with nothing to install: upload this folder to a GitHub repository (include the hidden
`.github` folder). The Actions tab builds it; download "Artifacts" from the finished run.

On your computer: install JDK 25, then run `./gradlew build` (Windows: `gradlew.bat build`).

The jar is in `build/libs/`. Put it in `mods/` together with Fabric API for 1.21.11.

## Play
Take a missile from the "Real Missiles" creative tab, or `/missile give tomahawk`.
Look at a block (up to 160 blocks away) and right-click.
`/missile list` and `/missile reload` also exist. Commands need operator / cheats.

## Missiles
| id | name | flight | blast radius (blocks) | length x diameter (m) |
|---|---|---|---|---|
| hellfire | AGM-114 Hellfire | direct | 5 | 1.63 x 0.18 |
| maverick | AGM-65 Maverick | direct | 9 | 2.49 x 0.30 |
| tomahawk | BGM-109 Tomahawk | cruise | 19 | 5.56 x 0.52 |
| atacms | MGM-140 ATACMS | ballistic | 15 | 3.98 x 0.61 |
| iskander | 9K720 Iskander-M | ballistic | 22 | 7.3 x 0.92 |
| v2 | V-2 (A4) | ballistic | 25 | 14.0 x 1.65 |

Sizes are approximate public figures. Blast radii are game estimates scaled from warhead size,
not measured military data. Damage reaches twice the block radius. Models are simplified shapes.

## Editing
Run the game once, then edit `config/realmissiles.json` and use `/missile reload`.

- `name`, `blastRadius` (1-64), `maxDamage`, `speed`, `cooldownSeconds`
- `flight`: `direct`, `cruise` or `ballistic`
- `model`: length, diameter, noseLength, colours, fin and wing sizes, `renderScale`
- Add a missile by copying an entry and giving it a new `id`. Set `icon` to a built-in id.
- `destroyBlocks: false` keeps your world intact. `maxRange` sets targeting distance.

A new name applies to missiles you get after reloading; rejoin to refresh the creative tab.
On a server, edit the server's file, and keep players' copies the same for the creative tab.

## Limits
- No crafting recipes.
- A missile that flies into an unloaded chunk disappears.
- Cruise and ballistic missiles can hit hills or ceilings on the way.
