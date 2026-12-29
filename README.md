# The Cat

![The Cat](release/gallery-1280x720.png)

A Fabric mod for Minecraft **26.2 and 26.3** (one jar for both). Licensed under the BSD 3-Clause License.

**ALPHA 0.1.0-alpha.1** for Minecraft 26.2 and 26.3 (Fabric).

The Cat is a skyblock-style survival start. You begin on a small floating island with a special, nearly immortal cat that leaves you a prize whenever you sleep. Next to you is a hostile, immortal dog that hunts the cat and slowly chews blocks. Keep the cat fed, keep the dog contained, and do not let the whole bloodline die.

**Skyblock worlds only.** The mod only does anything in worlds created with the **Skyblock** world type. In any other world (a normal world, superflat, and so on) it does nothing at all: no island, no cat, no dog, no chest. When you join such a world you get one chat message telling you to create a Skyblock world.

## ALPHA notice (please read)

This is an early alpha. It is covered by 162 unit tests and 72 gametests on Minecraft 26.2 and 26.3 and has been played in a real client. Expect rough edges. Back up your worlds.

> **WARNING: island reset is destructive.** When the special cat has died and the last bloodline cat dies, the bloodline ends: **you die**, and your island is deleted and rebuilt. The reset clears a 25x25 area (35 blocks tall, from 10 blocks below to 24 blocks above the island's grass layer) and destroys every block and non-player entity in it, including anything you built there. Only use this mod in worlds you can afford to lose.

## Features

- **The island and the Skyblock world preset.** Choose the "Skyblock" world type when creating a world. The overworld is empty void, and you start on a 25x25 grass island (10 blocks of dirt deep) with a real spruce tree, a chest and a small block pen. The Nether and End stay vanilla.
- **The special cat and the guide book.** Your cat is larger than normal, wears a gold collar, is named "The Cat" and has a particle aura (calm, starving or hostile). It has very high health and, while calm, only the dog and starvation can hurt it. It never follows you; if it falls into the void or gets stuck it is rescued back to your island and emerges from the ground. Your chest holds a guide book that explains the rules, plus a water bucket, a lava bucket, a fishing rod and 2 gravel.
- **Hunger, feeding and hostility.** The cat has a hunger bar (0 to 20) that drains over time; at 0 it takes starvation damage. Feed it raw cod/salmon/tropical fish (+1 bond/day), cooked cod/salmon (+2/day), golden carrot (+4/day), golden apple (+8/day), or enchanted golden apple (+16/day); better foods raise bond faster across days. If a day passes without feeding there is a 55% chance it turns hostile for the next day: it attacks you, gives no prize and loses its damage immunity.
- **Sleep prizes and the 2% wildcard.** Sleep through the night with the cat within 32 blocks and it leaves a prize by your bed. Higher bond unlocks and scales rarer tiers (`minBond` 10 / 30 / 80). Each prize also has a 2% chance to be a wildcard: a bond-ranked raw (not crafted or smithed) survival item.
- **The immortal dog.** He cannot be killed and always hunts your cat, chewing blocks as he goes (dirt-like blocks in 20 seconds, most others in about 3 minutes 20 seconds). He starts inside a pen of special dog-pen dirt that takes him 5 minutes per block to chew. Feed him a bone to put him to sleep for 60 seconds (he curls up and Z particles float above him). Fences and walls hold him for a while, but he chews through them eventually. A lead keeps him near you, but he hits you while leashed.
- **Bloodline cats and the island reset.** If the dog or starvation kills the special cat, two mortal bloodline cats carry on. When the special cat is dead and the last bloodline cat dies, you die and your island is reset with a new cat, dog, chest, tree and book.
- **Per-player islands.** In multiplayer every player gets their own island on a grid, 64 blocks apart (a 39-block gap between 25-wide islands, short enough to bridge), with their own cat, dog, chest and respawn point. A dog only hunts the cats of his own player. One player's reset never touches another player's island.

## How to play

1. Install Minecraft 26.2 or 26.3, Fabric Loader 0.20.1 or newer, Fabric API and Java 25.
2. Put the mod jar in your `mods` folder.
3. Create a new world and set the world type to **Skyblock**. The mod does nothing in worlds created with any other world type.
4. Read the guide book in your chest.

## Requirements

- Minecraft 26.2 and 26.3 (the same jar works on both)
- Fabric Loader >= 0.20.1
- Fabric API (0.161.0+26.2 or newer on 26.2, 0.165.2+26.3 or newer on 26.3)
- Java 25

## Multiplayer notes

The mod is needed on the server, and on clients (it has client-side rendering for the dog, particles and cat animations). Islands are allocated on first join and kept forever; a player's slot is never reused. If a player's bloodline ends while they are offline, they die when they next join.

## Download

Jars, sources jar and checksums are in [`release/`](release) and on the GitHub Releases page when published. Verify with `shasum -a 256 -c release/SHA256SUMS.txt`.

## Building from source

You need **Java 25** (JDK 26 does not work with the current build tooling: "Unsupported class file major version 70"). Fabric Loom 1.20.0-alpha.4, Fabric Loader 0.20.1 and the Gradle wrapper (9.8.2) are pinned in the repo.

```sh
export JAVA_HOME=/path/to/jdk-25
./gradlew build          # compiles, runs the unit tests and the server gametests, writes build/libs/
./gradlew test           # unit tests only
./gradlew runGameTest    # server gametests only
```

`./gradlew build` targets Minecraft 26.3 by default. To build and test against 26.2:

```sh
./gradlew build -Pminecraft_version=26.2 -Pfabric_api_version=0.161.0+26.2 \
  -PbuildDirName=build-26.2 --project-cache-dir /tmp/thecat-gcache-26.2
```

The two builds produce the same classes (only the manifest's `Fabric-Minecraft-Version` line differs), so one jar works on both versions.

## Project layout

| Path | What is in it |
|---|---|
| `src/main/java/com/thecat/logic` | Pure Java rules with no Minecraft imports (hunger, damage, chewing, prize rolls, raw-item filter, bloodline ledger, island slots, guide book text), unit tested |
| `src/main/java/com/thecat/entity`, `goal`, `block` | The special cat, hostile dog, bloodline cats, chew goal and the dog-pen dirt block |
| `src/main/java/com/thecat/event` | Starter island and chest, sleep prizes, bloodline reset, island registry, the Skyblock-world gate |
| `src/main/java/com/thecat/client` | Renderers, model poses and the sleep particle (client only) |
| `src/main/java/com/thecat/compat` | Small shims for differences between 26.2 and 26.3 |
| `src/main/resources` | `fabric.mod.json`, prize pool, food tiers, world preset, loot tables, textures, lang |
| `src/test` | JUnit 5 unit tests |
| `src/gametest` | Fabric server gametests (run by `./gradlew build`) |
| `src/clientgametest` | Leftover client gametest setup for screenshots; not part of `build` |
| `docs/superpowers` | Design spec and implementation plan |
| `docs/release` | Store listing text, changelog and the logo and gallery generators |
| `.superpowers/sdd` | Per-task development reports that record how each change was made |
| `release/` | Built jars, store descriptions, checklist, logo, gallery image, checksums |

## Tuning

- Prize odds: `src/main/resources/data/thecat/prize_pool.json` (`item`, `weight`, `tier`, optional `count`). Weight is multiplied by `1 + bond * tier`, so higher tiers grow with bond. String, feathers and 3-wool are tier 0.
- Cat foods: `src/main/resources/data/thecat/food_tiers.json` (`ordinary` and `premium`).
- Wildcard exclusions (stone, cobblestone, obsidian, rabbit hide, logs): `RawItemFilter`.
- Island spacing (64 blocks), emerge time (80 ticks), dog sleep (1200 ticks), chew times and hostility chance (55%) are constants in the `logic` and `event` classes.

## Status

Alpha. Covered by 162 unit tests and 72 gametests on Minecraft 26.2 and 26.3. Expect rough edges and back up your worlds. See [`release/CHANGELOG.md`](release/CHANGELOG.md).

Planned but not started: a Minecraft 1.21.1 port (Java 21, with some reductions) and a NeoForge port. A Pumpkin server (Rust) cannot run Fabric mods.

## License

BSD 3-Clause License. Copyright (c) 2026, Viren Vijay Mane. See [`LICENSE`](LICENSE).
