# Bloodline rule report

Status: DONE_WITH_CONCERNS. The full build passes. Nothing was checked with a client; see "Not verified" at the end.

## What was built
- **`thecat:bloodline_cat`** (`entity/BloodlineCatEntity extends Cat`).
  - Registered in `TheCatMod` with `EntityType.Builder.of(...)` and size 0.6x0.7. Its default attributes are `Cat.createAttributes()`, registered through `FabricDefaultAttributeRegistry`. On the client, `TheCatClient` registers the vanilla `CatRenderer::new`.
  - It is mortal, with the normal 10 HP and normal damage from everything.
  - It never despawns: `setPersistenceRequired()` is set in the constructor, `removeWhenFarAway` returns false and `requiresCustomPersistence` returns true.
  - It saves its owner's UUID as `thecatIslandOwner` (`UUIDUtil.CODEC`). `bindToOwner` tames it with `setTame(true,true)` and `setOwnerReference(EntityReference.of(uuid))`, which works even when the owner is offline.
  - **No breeding:** `canFallInLove` returns false, `canMate` returns false, `setInLove` does nothing, `setInLoveTime` always sets 0, `spawnChildFromBreeding` does nothing and `getBreedOffspring` returns null. `isFood` is unchanged, so cat food still heals a hurt bloodline cat.
  - **No morning gift:** after `super.registerGoals()` the cat removes vanilla's private `Cat$CatRelaxOnOwnerGoal` with `goalSelector.removeAllGoals(...)`, matching it by its simple class name. That goal's `stop()` is what drops the gift. `SleepPrizeHandler` was not changed; it still only looks for `SpecialCatEntity`.
- **Dog** (`HostileDogEntity`).
  - Its target goal is now `NearestAttackableTargetGoal<Cat>`. Both the selector and the `findTarget` candidate filter use `isHuntedCat`, which accepts the special cat or a bloodline cat and never a plain vanilla cat. Line of sight is still ignored.
  - `ChewBlockGoal` already digs toward `dog.getTarget()`, so it needed no change.
  - Leash, sleep, immortality and rescue are unchanged.
  - New saved fields: `thecatIslandOwner` and `thecatIslandGeneration`. On the first server tick after loading, a dog whose generation is older than its owner's reset count discards itself. This handles an old dog that was in an unloaded chunk during a reset.
- **Ledger** (`logic/BloodlineLedger`, no Minecraft imports).
  - It tracks: whether the special cat is alive, the bloodline UUIDs, the origin and the void flag, the reset count, a once-only `fired` trigger and `pendingDeath`.
  - It is saved as one line, for example `v=1;alive=..;fired=..;pending=..;resets=..;origin=x,y,z;void=..;cats=a,b`.
  - Methods: `markSpecialDied`, `addBloodline`, `removeBloodline` (idempotent), `isExtinct`, `tryFireExtinction` (fires once) and `resetAfterRemake` (re-arms the trigger, clears the cats, adds one to the reset count, and keeps the origin and `pendingDeath`).
- **Where the ledger and origin are stored:** a persistent Fabric attachment `thecat:bloodline_ledgers` (`AttachmentType<Map<String,String>>`, `Codec.unboundedMap`) on the **overworld ServerLevel**, keyed by owner UUID. It is the same `AttachmentRegistry` mechanism as `thecat_started`. The attached map is replaced on every change, never edited in place, so the level is marked dirty. The ledger, including the origin and the void flag, is written on first join right after `build(...)`. I put it on the level instead of the player because a bloodline cat can die while its owner is offline, and a player attachment cannot be updated then.
- **Wiring**
  - `SpecialCatEntity.die` spawns `BLOODLINE_KITTENS = 2` bloodline cats bound to the owner. It then calls `BloodlineHandler.onSpecialCatDied`, which marks the special cat dead and adds the IDs of the cats that actually spawned. If no cat could be spawned, it logs a warning and the bloodline ends immediately.
  - `BloodlineCatEntity.die` calls `onBloodlineCatDied`, which removes the cat from the ledger and checks for extinction.
  - Players with no ledger (untamed cats, or saves from before this feature) never get a reset.
- **Reset sequence** (`BloodlineHandler.checkExtinction` → `resetIsland`). It runs at most once because `tryFireExtinction` is saved before any world work.
  1. Kill callback. The default kills an online, alive owner with `player.hurtServer(level, damageSources().source(thecat:bloodline_ended), Float.MAX_VALUE)`. The owner drops their items in the normal way.
  2. Load the island chunks (`StarterKitHandler.loadIslandChunks`, using `level.getChunk`).
  3. Discard every non-player entity in the box x/z ±12, y sy-10..sy+`TREE_CLEARANCE_HEIGHT`(24). This includes the death drops, item entities and XP. It also discards this owner's loaded dogs anywhere in the overworld.
  4. Clear the box to air with `BULK_FLAGS` (`UPDATE_CLIENTS | UPDATE_SKIP_ALL_SIDEEFFECTS`). Block entities are removed first. About 22k cells are processed, all in one tick.
  5. Reset the ledger.
  6. `StarterKitHandler.buildWorld(level, layout, voidWorld, owner, resets, yaw)`. This is the same build code the first join uses, now without needing a player. The tree seeds come from `StarterLayout.treeSeeds(worldSeed, resets)`; reset 0 gives the same seeds as before. It builds the island, the pen, the hollow and the dog, the chest with the book and contents, and a new special cat tamed by UUID. In void worlds it sets the world spawn to the standing cell again.
- **Death message:** `data/thecat/damage_type/bloodline_ended.json` with `message_id` `thecat.bloodline`. The lang key `death.attack.thecat.bloodline` reads "%1$s died because the cat's bloodline ended". The type is added to the vanilla `bypasses_armor`, `invulnerability`, `effects`, `resistance`, `enchantments`, `shield` and `no_knockback` tags. That means totems, armour and creative mode cannot stop the death.
- **Offline owner:** the world part runs immediately and the ledger gets `pendingDeath=true`. `StarterKitHandler.onJoin` first calls `BloodlineHandler.onJoin`, which clears the flag and then kills the player, once. If the owner is online but already dead, the kill is skipped.
- **Respawn:** the existing `AFTER_RESPAWN` hook is unchanged. It reads the world spawn, which the reset sets back to the same standing cell, and moves the player there if their landing is unsafe.
  - A player with a bed elsewhere respawns at that bed (vanilla) and the remade island is still at the world spawn.
  - A bed on the old island is deleted, so vanilla falls back to the world spawn, which is the new island.
  - This reasoning is covered by the existing `voidRespawnFix` gametest only; no real respawn was run.
- **Guide book:** I moved the WOOL text onto the HUNGER page and added a BLOODLINE page. The book is still 12 pages, so the 8..12 page limit and the 256-character page limit still hold. It now says: "When the cat dies, its 2 bloodline kittens carry on. The dog hunts them too. They give no prizes and do not breed. If they all die, you die and the island starts over." The "two normal cats" text is gone.
- **Docs:** updated the cat and dog sections and the test list in the spec, and the global constraints in the plan. The plan's old step text is marked as superseded.

## Files
- **New:**
  - `logic/BloodlineLedger.java`
  - `entity/BloodlineCatEntity.java`
  - `event/BloodlineHandler.java`
  - `data/thecat/damage_type/bloodline_ended.json`
  - 7 files under `data/minecraft/tags/damage_type/*.json`
  - `test/.../BloodlineLedgerTest.java`
  - `gametest/.../BloodlineGameTest.java`
- **Changed:**
  - `TheCatMod`
  - `client/TheCatClient`
  - `SpecialCatEntity` (death path, `BLOODLINE_KITTENS`)
  - `HostileDogEntity`
  - `StarterKitHandler`: `build` now returns the cat and splits into `buildWorld` and `loadIslandChunks`; `growTree(level, l, resets)`; ledger registration and the pending death on join.
  - `StarterLayout` (`TREE_CLEARANCE_HEIGHT`, the clear-box methods, `treeSeeds(seed, resets)`)
  - `GuideBook`
  - `en_us.json`
  - `GuideBookTest`, `StarterTreeTest`, `DogGameTest`, `StarterGameTest` (the kittens constant check)
  - `gametest fabric.mod.json`
  - spec and plan

## Removed or replaced tests
- `DogGameTest.catKilledByDogSplitsIntoTwoVanillaCats` was replaced by `catKilledByDogLeavesTwoBloodlineCatsThatTheDogHunts`. The old test expected two vanilla cats, which the new rule removes. The new test asserts no special cat, 0 vanilla cats, exactly 2 bloodline cats, and that the dog then targets one of them, so it checks more than before.
- No other test was removed.

## Tests added
- **Unit, `BloodlineLedgerTest` (11):**
  - the death flow
  - removing the same cat twice is harmless
  - adding the same ID twice, or an invalid ID, is rejected
  - extinction fires exactly once
  - the special cat dying with no bloodline counts as extinct
  - a living special cat never counts as extinct
  - the trigger re-arms after a reset and the count increases
  - a reset keeps the pending death and the origin
  - a save-and-load round trip, including the trigger state
  - malformed input is rejected
- **Unit, `StarterTreeTest` (+2):** reset seeds differ from each other and reset 0 equals the old seeds; the clear box covers the grass, dirt, pen, chest and any spruce.
- **Unit, `GuideBookTest` (+1):** the bloodline text.
- **Gametest, `BloodlineGameTest` (4):**
  - Two cats appear after the special cat dies. They are tamed to the owner, carry the marker, are persistent, have 10 HP, cannot fall in love or mate, do not enter love mode when fed cod (or when `setInLove` is called), and have no gift goal.
  - The dog targets a bloodline cat and ignores a nearer vanilla cat.
  - A full chain on a real island at y=140:
    - After the special cat dies, the ledger has the cat dead and 2 IDs.
    - After the first kitten dies, nothing is reset.
    - After the last kitten dies, the reset runs once. Afterwards:
      - the old dog, a dropped item and a block the player had placed are gone
      - the grass, dirt, pen, hollow, chest with the book and contents, and spruce logs are back
      - there is exactly 1 new tamed special cat and 1 new dog with generation 1
      - the ledger is reset and the death is pending (the mock owner is offline)
    - A second death callback and a second `checkExtinction` do nothing, and the killer is called 0 times.
  - A direct test of the callback form: the special cat dies with no bloodline, the killer is called once with the right UUID, and the ledger is re-armed. It also checks that the damage type is loaded, that its `msgId` is `thecat.bloodline`, and that it carries the `bypasses_invulnerability` tag.

## Results
`cd <repo> && JAVA_HOME=/opt/homebrew/opt/openjdk@25/libexec/openjdk.jdk/Contents/Home ./gradlew build --rerun-tasks`: BUILD SUCCESSFUL. 125 unit tests (111 before) and 35 gametests (31 before) all passed.

## Not verified (no display or client)
- The death screen and chat text.
- A real ServerPlayer dying, dropping items and respawning on the remade island. The gametest mock player is not online, so the default killer took the pending-death path.
- The kill on login.
- The bloodline cats' rendering and textures.
- Multiplayer behaviour.

## Limitations
- **All players share one island spot.** Every player's island origin comes from the world spawn. A second player's island is built on top of the first, and one player's reset deletes and rebuilds the shared island, including the other player's cat and entities in that box (other owners' dogs outside the box are kept).
- **Normal (non-void) worlds:** the reset clears terrain inside the box and rebuilds the island floating over the cleared hole.
- **Entities in unloaded chunks are not discarded.** A stale dog removes itself when it loads, but stale items or mobs in unloaded chunks inside the box would come back when the chunk loads.
- **Existing saves are not covered.** Players who started before this feature have no ledger, so the rule never applies to them.
- **The reset runs inside the dying cat's `die()` call,** in the same tick: about 22k block changes plus the rebuild.
- **Death drops are lost:** they are discarded with the island, as specified.
- **The new special cat is tamed by UUID only,** so the vanilla tame advancement does not fire for it.
- **The emerge animation is not played** for the new special cat.
