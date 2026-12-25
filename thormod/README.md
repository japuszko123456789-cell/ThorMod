# Thor: God of Thunder (Forge 1.20.1, Java 17)

Mod id `thormod`, package `com.thormod`.

**Status: not compiled and not run.** Forge and Minecraft could not be downloaded where this was
written. Java syntax, JSON, texture references and sound files were checked. API names, signatures
and all in-game behaviour are unverified.

## Build
1. Download the Forge **1.20.1 MDK (47.x)** from files.minecraftforge.net and unzip it.
2. Delete its `src` folder, then copy in this project's `src`, `build.gradle`, `settings.gradle`
   and `gradle.properties`, replacing the MDK's copies. Keep the MDK's `gradlew` and `gradle/`.
3. With JDK 17: `./gradlew build` (Windows: `gradlew build`). The jar is in `build/libs/`.
4. `./gradlew runClient` starts a test game.

If the build fails, send back the first `error:` lines.

**MCreator:** this is a plain Forge project. MCreator regenerates its own source files, so build
it this way rather than pasting it into an MCreator workspace.

## Controls
| Input | Mjolnir | Stormbreaker |
|---|---|---|
| Left click | Thunder Charge Slam | Charged Strike |
| Right click | Throw (returns) | Throw (returns) |
| Jump twice | Flight | Storm God Descent |
| Sneak or left click in flight | Dive into God Slam | Dive |

Sneak + click on the ground does the normal Minecraft action. Chests, doors and levers still open
with a plain right click. Both weapons are in the "God of Thunder" creative tab.

## Recipes
- Mjolnir: top `III`, middle `ISI`, bottom ` L ` (I iron block, S nether star, L lead).
- Stormbreaker: `NSN`, `NBI`, ` B ` (N netherite ingot, S nether star, I iron block, B blaze rod).

Change them with a datapack that overrides `data/thormod/recipes/`.

## Config
- `<world>/serverconfig/thormod-server.toml`: damage, radius, knockback, cooldowns, flight time,
  launch strength, throw distance and speed, durability, `blockDamage` (off by default).
- `config/thormod-client.toml`: lightning intensity, particle density, camera shake, volume,
  double-tap window. Lightning flashes a lot; lower `lightningIntensity` if that is a problem.

## Where things are
| Folder under `com/thormod` | Contents |
|---|---|
| `registry`, `item`, `config` | Registration, weapon item, settings |
| `combat` | Ability state machine, damage and block rules |
| `entity` | Thrown and returning weapon |
| `network` | Request, state and effect packets |
| `client` | Input, poses, lightning, particles, sounds, rendering |

## Design notes and limits
- **No animation library.** Poses move whole arms and lean the body. Elbows and knees do not bend.
- A thrown weapon stays in your inventory, hidden in your hand, while a visual projectile flies.
  This is what prevents duplication and loss.
- Lightning is custom additive geometry. There is no bloom or dynamic light, so shader packs will
  change how it looks. First-person arcs are placed approximately.
- The "electrical field" after a slam is visual only.
- Models are original blocky designs inspired by the legend, with generated 32x textures.
  Sounds are synthesized.
- Dying resets ability cooldowns. Logging out does not.

## Test checklist
- Each of the six abilities, in survival and creative, first and third person.
- Throw, then drop the item, switch slots, die, log out, change dimension. One weapon should remain.
- Fly into water, under a low ceiling, over the void, and log out mid-flight.
- Dedicated server with two players and `allow-flight=false`: no flying kick, both see effects.
