# Fix wave B report: per-player islands

Status: DONE_WITH_CONCERNS. The build is green: 151 unit tests and 64 gametests pass, and `runGameTest` passed 10 times in a row. Nothing was checked with a client or with real multiplayer connections; see "Limitations".

## Design

### Slot grid
- `com.thecat.logic.IslandSlots` is pure Java, with no Minecraft imports.
  - `ISLAND_SPACING = 64` is the grid pitch.
  - `ISLAND_WIDTH = StarterLayout.ISLAND` = 25.
  - `ISLAND_GAP = 39` is the open space between neighbouring islands.
  - `MAX_SITE_SHIFT = 8` is how far the normal-world site search may move an island from its grid point.
- Slot 0 is at the base origin. Later slots follow a square spiral:
  - 1 (1,0), 2 (1,1), 3 (0,1), 4 (-1,1), 5 (-1,0), 6 (-1,-1), 7 (0,-1), 8 (1,-1), 9 (2,-1), and so on.
  - Ring k starts at index (2k-1)^2, at cell (k, -(k-1)).
- Methods:
  - `cell(slot)` and `offset(slot)` (block offset = cell x pitch).
  - `slotAt(dx, dz)`, the inverse; it returns -1 for a position that is not a grid point.
  - `clampShift`, `boxesOverlap`.
  - `pitchSeparatesBoxes()`: pitch - 2*8 > 24. A static initialiser throws if the constants ever break this.

### Persistence
- `com.thecat.logic.IslandSlotBook` is pure Java. It holds:
  - the base origin, saved once at the first allocation
  - the next slot index, which only grows (freed slots are never reused)
  - a map from UUID string to `Entry(slot, x, y, z)`. The standing cell is (x, y+1, z).
- `allocate` returns the existing entry when the player already has one (rejoin).
- `setOrigin` stores the origin after the site search.
- `allocate` and `setOrigin` both throw if the new box would overlap any other island (`checkNoOverlap`). This is the safety check at slot allocation.
- `adoptLegacy` handles islands from old saves. `put` and `remove` are used by tests.
- The book is serialised with `serialize` and `parse`. `parse` moves `next` past every stored slot.
- World storage is `com.thecat.event.IslandRegistry`. It is a persistent Fabric data attachment `thecat:island_slots` (a `Codec.STRING` holding the serialised book) on the overworld `ServerLevel`.
  - This is the same world-level storage the existing bloodline ledgers (`thecat:bloodline_ledgers`) already use.
  - Fabric saves level attachments with the level's data, so they survive restarts and can be read while the owner is offline.
  - I did not add a vanilla `SavedData`. Using the attachment matches the existing code. It is registered at mod init through `IslandRegistry.register()`, before any world loads.
- `IslandRegistry.standingCell(server, uuid)`:
  - returns the cell from the island book
  - else the cell from the owner's bloodline ledger origin (islands built by tests or old saves)
  - else null.
- At `SERVER_STARTED`, `adoptLegacyIslands` gives every ledger owner who has no slot yet a slot at their existing origin. Old single-island saves therefore never get a second island built on top of the old one.

### First join (`StarterKitHandler.joinIsland` / `startIsland`)
- A player who already has a slot is never rebuilt; only the STARTED flag is set.
- A player who is STARTED but has no slot is an old save: they adopt the origin from their ledger.
- Otherwise the order is:
  1. Set the STARTED flag (flag before build, kept from before).
  2. Allocate the slot and save it, so it stays reserved if anything after fails.
  3. Choose the site. Void worlds: `voidLayout` at the grid point. Normal worlds: `findSite` around the grid point, with radius `min(16, MAX_SITE_SHIFT)` and the result clamped to ±8.
  4. Store the moved origin and save again.
  5. Run `buildWorld`.
  6. Register the bloodline ledger.
  7. Teleport the player to their island, which also handles a player who joined in another dimension.
  8. Set the personal respawn point.
- Everything is in try/catch: an error is logged and the join does not loop on later joins.
- The base origin is the world spawn at the moment slot 0 is allocated.
- `buildWorld` has a new `setWorldSpawn` flag. Only slot 0 in a void world moves the world spawn.
- The old 6-argument `buildWorld` and `build` overloads keep their old behaviour (spawn moved when `voidWorld`) for existing callers and tests.

### Personal respawn
- `ServerPlayer.setRespawnPosition(new ServerPlayer.RespawnConfig(LevelData.RespawnData.of(Level.OVERWORLD, cell, yaw, 0), true), false)`.
  - forced = true, so vanilla respawns there when the two cells are free.
  - A bed set later replaces it, as in vanilla.
- The respawn hook (`AFTER_RESPAWN`, death respawns into the overworld) calls `fixRespawn(level, player, voidWorld)`. It looks up the player's own standing cell by UUID; players without an island are never touched.
- The pure rule is `IslandRespawn.moveToOwnIsland`:
  - Void world and an unsafe landing: move to the own cell.
  - Already on the own island: leave the player alone.
  - Personal respawn point, no respawn point, or a landing more than 12 blocks (Manhattan) from the respawn point (vanilla fell back to the world spawn, for example onto another player's slot-0 island): move to the own cell.
  - A bed elsewhere with a safe landing: leave the player alone.
- This now runs in normal worlds too (the fallback case), not only in void worlds.

### Rescue, dog and reset
- **Cat rescue:** `SpecialCatEntity.rescueAnchor` uses the owner's `IslandRegistry.standingCell` in the overworld. A cat with no owner or no island falls back to the world spawn, as before.
- **Dog targeting:** `HostileDogEntity.huntsCat(e)` accepts a special or bloodline cat only when `islandOwner` is null or equals the cat's owner (`BloodlineHandler.islandOwnerOf`). It is used by the target goal's predicate and by `findTarget`. The chew goal follows `getTarget()` unchanged.
- **Dog rescue:** the dog goes only to cats that pass `huntsCat`. If he has none, a linked dog goes to his owner's standing cell (overworld only); an unlinked dog keeps the old `spawnFallback`.
- **Reset:**
  - The reset already used the per-UUID ledger origin, and that is kept.
  - `discardEntities` now skips another owner's special cat, bloodline cats and dog inside the box; after the clear, their own void rescue brings them home.
  - Only slot 0, or an island with no slot, moves the world spawn on rebuild.
  - The discard guard `tracksDeaths(owner)` is per owner; a gametest checks that B's pending reset does not affect A's handling.
  - The staged recoverable reset from wave A is unchanged.

## Files changed
- **New:**
  - `logic/IslandSlots.java`
  - `logic/IslandSlotBook.java`
  - `logic/IslandRespawn.java`
  - `event/IslandRegistry.java`
  - `src/gametest/java/com/thecat/IslandGameTest.java`
  - `src/test/java/com/thecat/logic/IslandSlotsTest.java`
  - `src/test/java/com/thecat/logic/IslandSlotBookTest.java`
- `TheCatMod.java`: calls `IslandRegistry.register()`.
- `event/StarterKitHandler.java`:
  - new `joinIsland`, `startIsland` (two overloads, one with a pluggable site function for gametests), `IslandStart`, `layoutOf`, `adoptOldIsland`
  - `fixRespawn` and `setPersonalRespawn`; `fixVoidRespawn` now delegates to `fixRespawn`
  - `findSite` is bounded to `MAX_SITE_SHIFT` and clamped
  - `buildWorld` has the `setWorldSpawn` overload.
- `event/BloodlineHandler.java`: the reset sets the world spawn only for slot 0 or a missing slot; `discardEntities` skips other owners' mod entities; new `belongsToAnotherIsland` and `islandOwnerOf`.
- `entity/HostileDogEntity.java`: `huntsCat`, owner-filtered rescue, `ownIslandFallback`.
- `entity/SpecialCatEntity.java`: `rescueAnchor` uses the owner's island.
- `logic/GuideBook.java`:
  - New page 15: "NEIGHBOURS ... Islands sit 64 blocks apart, so the next one is a 39 block bridge away. A dog only hunts the cats of his own player." It is built from `ISLAND_SPACING` and `ISLAND_GAP`.
  - "He always hunts the cat" became "He always hunts your cat".
  - The book now has 16 pages, which is within the test's 8 to 16 limit and the 13-line limit.
- `src/gametest/resources/fabric.mod.json`: added `IslandGameTest`.
- **Docs:**
  - Spec: first-spawn section with a new per-player islands bullet, normal-world site, respawn check, cat rescue, reset scope, dog hunting and rescue, components, testing.
  - Plan Global Constraints: removed "Per-player islands are not done yet (all players share the spawn origin)", replaced the world-spawn sentence, and added a fix wave B line. There was no literal "single-player only" text elsewhere in the docs.

## Tests
### Added
- **Unit `IslandSlotsTest` (7 tests):**
  - the constants (64, 25, 39)
  - slot 0 = (0,0)
  - the first 8 slots surround slot 0 at Chebyshev distance one pitch, diagonals included
  - 200 offsets are unique, consecutive slots are edge-adjacent, and `slotAt` inverts `offset`
  - the minimum distance is the pitch, and boxes never overlap, even with both islands shifted 8 toward each other
  - clamp and overlap
  - the respawn decision table.
- **Unit `IslandSlotBookTest` (6 tests):**
  - the base is saved once and a moved spawn is ignored
  - rejoin keeps the slot
  - freed slots are not reused
  - serialise/parse round trip, plus malformed input
  - parse never hands out a taken slot
  - overlap is rejected and leaves the entry unchanged
  - legacy adoption.
- **Unit `GuideBookTest.neighboursTextUsesTheGridConstants`.**
- **Gametest `IslandGameTest.twoPlayersGetSeparateIslandsAndResetsStayOnTheirOwn`.** It runs high above its test, with a private book whose entries are written to the world registry. It checks:
  - Allocation and layout:
    - slots 0 and 1
    - a moved spawn does not move slot 1
    - disjoint block sets, open air across the gap, gap = 39
  - Contents:
    - exactly one cat, one dog and one chest with the guide book per island, with the right owners
    - A's chest (with an extra stack of A's own) is unchanged by B's build
  - Rejoin: builds nothing, allocates no slot, the entry is identical, and the world entry is stored.
  - Lookups:
    - standing cells by UUID
    - each cat's rescue anchor is its own owner's cell, and B's landing is on B's island
  - Respawn: B landing in the void next to A, or on A's island, is moved to B's own cell; on B's own island B is left alone.
  - B's reset:
    - B's ledger is reset and B is killed once
    - A's ledger, every non-air block, chest, cat and dog (same instances and positions) are unchanged
    - an A kitten inside B's box survives, and `tracksDeaths(A)` is true while B is pending
    - B's old entities, junk block and dropped item are gone, and the new cat and dog (generation 1) and the book are there
    - A's kitten removal is still handled afterwards.
- **Gametest `IslandGameTest.dogHuntsOnlyItsOwnersCats`:**
  - A's dog has B's special cat and B's kitten nearest, in line of sight, within 32 blocks; every tick it never targets them.
  - A's kitten, added at tick 60 and further away, does get targeted.
  - An unlinked dog still accepts any special or bloodline cat.
- **Gametest `IslandGameTest.dogRescueGoesToItsOwnersCat`:** rescue goes to A's cat, not B's nearer cat.
- **Mutation check:** with `huntsCat` set to always return true, both dog tests fail.

### Changed
- **`StarterGameTest.voidRespawnFixMovesUnsafeLandingsToStandingCell`.** The respawn fix now looks the island up by UUID, so the test:
  - first asserts that a player without an island is not moved (new)
  - registers the mock player's island with `IslandRegistry.putForTest`
  - gives the "solid ground elsewhere" case a bed-style respawn point at that spot, because the new rule moves a player who did not land at their respawn point
  - forgets the entry in `finally`.

  Every original assertion is kept.

### Removed
- None.

## Results
- `JAVA_HOME=/opt/homebrew/opt/openjdk@25/libexec/openjdk.jdk/Contents/Home ./gradlew build --rerun-tasks`: BUILD SUCCESSFUL, 151 unit tests (was 137) and 64 gametests (was 61), all passing.
- `./gradlew runGameTest --rerun-tasks` 10 times in a row: 10 of 10 passed, 64 of 64 gametests each run.

## Limitations and unverified
- **No client and no real multiplayer:**
  - Not checked: real joins of several players on a dedicated server, the personal respawn in a real death and respawn cycle, and vanilla's handling of a forced respawn config on a non-bed block.
  - The join flow is covered through the player-free `startIsland`. `joinIsland` and `onRespawn` themselves are not driven by gametests, because the join kit is disabled there.
  - The slot-0 world-spawn move inside `startIsland` (void preset) is not exercised by a gametest; the gametest builds with `voidWorld = false` so it does not move the shared test world's spawn.
- **Normal worlds:**
  - Islands are built on the terrain at their grid point, moved at most 8 blocks per axis to avoid lava (the search radius fell from 16 to 8, so lava-heavy spots may now fall back to the grid point with a warning).
  - Bridging between them happens over terrain rather than over void.
  - The grid's base y is the spawn y; each island takes its own surface height.
- **Joining while others' islands load:** building loads only the joining player's island chunks. A player joining while another island's reset retries is independent, because the reset is keyed per UUID.
- **Old saves:**
  - Legacy owners adopt a slot at their old origin, which is the world spawn (slot 0's grid point).
  - If several legacy players shared that origin, they all keep it, with no overlap check.
  - A started player without a ledger origin is recorded nowhere, so they are not rebuilt.
- **Respawn check:** it only acts on overworld death respawns. A player who landed more than 12 blocks from their respawn point counts as a vanilla fallback. An anchor or bed respawn usually lands within 1 to 2 blocks.
- **Wandering entities:** another player's cat that wanders into a box being reset is left in place over the cleared volume. It falls and is rescued to its own island; it is not killed.

## Follow-up: flaky IslandGameTest

### Reported failure
`twoPlayersGetSeparateIslandsAndResetsStayOnTheirOwn: Expected dogs on <B> to be 1: was 0 on tick 0`. It failed in 1 of 13 of the coordinator's runs.

### Diagnosis
I added diagnostics to the assertion messages: whether the dog's position is entity-ticking, the dog's tickCount and its position. Then I looped the runs.

- **Before any fix:** 25 `runGameTest` runs gave 1 failure, `regenerationRules` "sleeping dog stops regeneration". The tick-0 dog count did not fail again in those 25 runs.
- **Root cause 1, the reported flake:** island B is built one pitch (64 blocks) from the test's own area, in chunks that no test force-loads. The framework force-loads each test's own area, but nothing loads B's chunks.
  - When B's chunks are not entity-ticking, a freshly added dog sits in a hidden entity section.
  - Area queries (`level.getEntities(type, box, ...)`) skip hidden sections, so the count is 0.
  - This is a test-environment visibility issue, not a lost entity. In production the entity stays in the section manager and appears once the chunk loads.
- **The first fix attempt made a neighbour test worse.** I force-loaded both islands and then released them with `setChunkForced(false)`. Island B overlaps a neighbouring test's area, so the release dropped the framework's own force-load of that shared chunk.
  - Evidence from `dogHuntsOnlyItsOwnersCats`: 3 of 6 `build` runs failed with "dog ticks 31-41 at tick 202, entity ticking false". The dog stopped ticking once the shared chunk was released.
- **Root cause 2, `regenerationRules` failures caused by my new tests:** `regenerationRules` requires that no awake dog is within 16 blocks.
  - `dogRescueGoesToItsOwnersCat` rescued a `stranger` dog to the world spawn column and left it there awake.
  - Both new dog tests also left awake dogs in their own areas after they succeeded, and those areas sit next to other tests.
  - Seen as 1 of 25 runs failing, then 2 of 25 after the first part of the fix.

### Fix (test-only; assertions are unchanged except for added diagnostic text in the messages)
- **`twoPlayers…`:**
  - Force-loads only the island chunks that are not already force-loaded (`getForceLoadedChunks()`), waits with `thenWaitUntil` until both islands are entity-ticking, then runs the same body.
  - In `finally` it releases exactly the chunks it forced.
  - maxTicks went from 40 to 200 for the wait.
- **`dogHuntsOnlyItsOwnersCats`:**
  - A 3-high barrier ring now keeps the free-willed dog inside its 8x8 area. Barriers are see-through, so line of sight inside the area is kept.
  - A's kitten moved from (6,1,7) to (6,1,6) so it is inside the ring.
  - All of the test's entities are discarded on success.
- **`dogRescueGoesToItsOwnersCat`:** the rescued dogs and the test's cats are discarded in the same tick.
- **Shared-area check:**
  - The islands sit at y = maxY - 26 (box from maxY - 36 up). This is above every other gametest's island boxes, which go up to relative y 294 from their own areas.
  - The test asserts that both boxes are empty before building.
  - Other tests' reset boxes are 25x25 around their own areas and lower down. The discard of another owner's mod entities is also skipped by the production change in this wave.

### After the fix
- `./gradlew runGameTest --rerun-tasks` 25 times: 25 of 25 passed (64 gametests each).
- `./gradlew build --rerun-tasks` 5 times: 5 of 5 passed (151 unit tests and 64 gametests).
- No production code changed in this follow-up. A temporary debug method on `HostileDogEntity` was removed again.

## Follow-up 2: CatDayGameTest.regenerationRules flake

### Evidence
- **Before:** the coordinator saw 1 failure in 15 `runGameTest` runs ("no regeneration while the dog sleeps", tick 180, `/tmp/gtC-11.log`).
- I added diagnostics to the test's assertion messages:
  - every dog within 16 blocks of the cat, with UUID, position, asleep flag, tickCount and island owner
  - a per-tick record of any awake dog that is not the test's own
  - the cat's tickCount, whether its chunk is entity-ticking and force-loaded, and its last attacker and damage source.
- 70 more runs gave 3 failures:
  - Twice in phase 1 ("400 -> 401 on tick 45"), when the test has no dog of its own.
  - Once in the sleep window ("402 -> 403 on tick 180").
- In every failure:
  - the cat had ticked every tick (cat ticks = test ticks) and its chunk was entity-ticking and force-loaded
  - the cat took no damage
  - a foreign awake dog was within 16 blocks for part of the window: about 30 to 40 ticks old, at floor height, with an island owner set.
- Test areas are about 15 blocks apart. The only floor-level, free-willed, owner-linked dog that stays alive for more than a few ticks is the one in the new `IslandGameTest.dogHuntsOnlyItsOwnersCats`. It is alive until it targets A's kitten, around tick 60 to 70.
- Ruled out by the logs:
  - the test's own sleep ending early (it was asleep, tick 90 of a 10000-tick sleep)
  - rescue teleports and damage (lastDamage null)
  - chunk ticking, and day or roll hooks.

### Root cause and fix (option b, production)
- **Root cause:** `SpecialCatEntity.canRegenerate` counted any awake dog within 16 blocks. A neighbouring test's dog, which hunts only its own owner's cats and never this cat, blocked the regeneration.
- The same thing would happen in real multiplayer: a neighbour's dog near your cat on a bridge would stop your cat's regeneration even though it never hunts your cat.
- **Fix:** the threat check is now `dog.isAlive() && !dog.isAsleep() && dog.huntsCat(this)`.
  - A dog of the same island owner counts.
  - A dog with no island link (old saves, gametests) counts for every cat, as before.
  - Another player's dog does not count.
- The spec's regeneration line is updated. `SpecialCatEntity.DOG_RANGE` is now public so the test diagnostics can use it.
- **New gametest `IslandGameTest.onlyADogThatHuntsTheCatStopsRegeneration`.** It runs on a platform at relative y 120, more than 16 blocks from every other test's dogs. It checks:
  - another player's awake dog does not stop A's cat
  - a linked dog does not stop an ownerless cat
  - A's own awake dog stops A's cat
  - an unlinked awake dog stops both the owned and the ownerless cat
  - a sleeping dog stops neither.
- `regenerationRules` is unchanged except for the added diagnostic text in its messages; there are no new tolerances.
- I did not choose option (a) or (c):
  - (c): the sleeping state was already deterministic, and the logs show it was not the cause.
  - (a): test areas are fixed by the framework's layout, so the test cannot be moved far enough from the dog tests.

### After
- `./gradlew runGameTest --rerun-tasks` 40 times in a row: 40 of 40 passed (65 gametests each).
- `./gradlew build --rerun-tasks` 5 times: 5 of 5 passed (151 unit tests and 65 gametests).
