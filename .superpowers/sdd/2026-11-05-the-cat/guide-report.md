# Guide book report

Status: DONE_WITH_CONCERNS (see Concerns).

## Real 26.3 API used (checked with javap on .gradle/loom-cache/.../minecraft-merged-1b0498e74c-26.3.jar)
- `net.minecraft.core.component.DataComponents.WRITTEN_BOOK_CONTENT` (DataComponentType<WrittenBookContent>)
- `net.minecraft.world.item.component.WrittenBookContent(Filterable<String> title, String author, int generation, List<Filterable<Component>> pages, boolean resolved)`; built with generation 0, resolved = true (literal text, nothing to resolve).
- `net.minecraft.server.network.Filterable.passThrough(T)` (raw value, no filtered variant) for title and each page; pages are `Component.literal(...)`.
- Limits: `WrittenBookContent.TITLE_MAX_LENGTH = 32` (codec), `TITLE_LENGTH = 16` (signing UI), `PAGE_LENGTH = 32767`; `WritableBookContent.MAX_PAGES = 100`, `PAGE_EDIT_LENGTH = 1024`. `SharedConstants.TICKS_PER_SECOND`.

## Files changed
- NEW src/main/java/com/thecat/logic/GuideBook.java (pure Java: TITLE, AUTHOR, pages() built from HungerBar, HungerLogic, ChewRules, BondLogic, StarterLayout constants; mirrors CAT_MAX_HEALTH, BONE_CALM_TICKS, vanilla limits).
- src/main/java/com/thecat/event/StarterKitHandler.java: `guideBook()`; book is slot 0 of `starterItems()`, other five stacks in slots 1..5; fillChest javadoc.
- NEW src/test/java/com/thecat/logic/GuideBookTest.java (5 tests: title/author/limit, page limits (count, <=256 chars, <=14 lines), no placeholders, mentions real constants plus current literal values, food ids match food_tiers.json).
- src/gametest/java/com/thecat/StarterGameTest.java: chest assertions now slot 0 guide book (title, author, resolved, generation 0, no filtered title, pages equal GuideBook.pages()), slots 1..5 the old stacks, exactly 6 stacks, exactly one written book, no wooden hoe; fillChest compares 6 slots; new gametest `guideBookConstantsMatchGame` (mirrored constants equal vanilla/entity constants).
- docs/superpowers/specs/2026-11-05-the-cat-design.md: chest line includes the guide book.

## Final page text
Page 1 (163 chars):
Welcome!

You start in a dirt cube with a 5x5 room, your cat and this chest.

A dog is sealed in his own dirt cell against the east wall. He will chew his way out.

Page 2 (145 chars):
Dirt takes the dog 20 s per block. Two dirt blocks stand between him and you, so expect him in well under a minute.

Get ready before he arrives.

Page 3 (131 chars):
THE CAT

Your cat has 500 HP. While calm, only the dog and starvation hurt it.

While hostile, everything hurts it except the void.

Page 4 (168 chars):
If the cat falls into the void, gets stuck, or is left far behind, it comes back to you.

If the dog or hunger kills it, it is gone for good and two normal cats appear.

Page 5 (159 chars):
SLEEP PRIZES

Every time you sleep the cat gives a prize from one pool. Each premium food it eats makes rare prizes more likely.

No prize while it is hostile.

Page 6 (151 chars):
FEEDING

Ordinary: raw or cooked cod and salmon. +4 hunger, no bond.

Premium: golden carrot, golden apple, enchanted golden apple. +8 hunger, +1 bond.

Page 7 (115 chars):
HUNGER

The bar holds 20 and loses 1 every 120 s.

At 0 the cat takes 5 damage every 4 s. Feeding stops it at once.

Page 8 (171 chars):
Feed the cat once every day. If a whole day passes unfed, there is a 55% chance it turns hostile for the next day.

A hostile cat attacks you and feeding does not calm it.

Page 9 (189 chars):
THE DOG

He always hunts the cat and cannot die. Dirt, gravel, sand and wool take him 20 s to chew, other blocks 200 s. Obsidian, crying obsidian, bedrock and reinforced deepslate stop him.

Page 10 (120 chars):
A bone calms him for 60 s. A lead holds him, but he hits you while leashed. Fences slow him down until he chews through.

Page 11 (112 chars):
TIPS

Keep the cat fed.
Keep the dog boxed in.
The saplings and gravel in this chest are your start.

Good luck!


## Facts cross-checked
- Room 5 (StarterLayout.ROOM); dog cell against +X (east) wall (spec, StarterLayout/gametest); dog crosses 2 dirt blocks (spec: ~800 ticks chewing, ~42 s) -> "well under a minute".
- Cat 500 HP (SpecialCatEntity.MAX_HEALTH); damage rules DamageRules.allows (DOG/STARVATION always, OTHER only hostile, VOID never).
- Teleport back: below world, trapped, owner in other dimension, owner > 64 blocks (SpecialCatEntity rescue rule, SpecialCatTracker for unloaded chunks).
- Death by dog or starvation -> two vanilla cats (SpecialCatEntity ~line 303, spec).
- Prize: one pool, weight = base * (1 + bond * tier) (PrizeRoller); bond +1 per premium food, 0 for ordinary (BondLogic); no prize while hostile (HungerLogic.canGivePrize).
- Foods (food_tiers.json): ordinary cod, salmon, cooked cod, cooked salmon; premium golden carrot, golden apple, enchanted golden apple. Feed +4/+8 (HungerBar.feedAmount).
- Hunger MAX 20, drain 1 per 2400 ticks = 120 s; starvation 5 dmg per 80 ticks = 4 s; feed resets starve timer (HungerBar.State.feed).
- Hostile: missed full day -> 55% (HungerLogic.HOSTILE_CHANCE), hostile until next day start; feeding does not calm (spec; isHostile ignores lastFed). Hostile cat attacks owner (CatHostilityRules.ownerIsEnemy).
- Dog: immortal (HostileDogEntity/DogRescueRules.allowsDamage); chew soft 400 ticks = 20 s, other 4000 = 200 s, immune obsidian/crying obsidian/bedrock/reinforced deepslate (ChewRules); bone 1200 ticks = 60 s (HostileDogEntity.BONE_CALM_TICKS); leash targets holder (LeashHolderTargetGoal); fences chewed at the default rate.

## Tests
`JAVA_HOME=/opt/homebrew/opt/openjdk@25/libexec/openjdk.jdk/Contents/Home ./gradlew build --rerun-tasks` -> BUILD SUCCESSFUL; unit 50/50 pass (45 + 5 new), gametests "All 16 required tests passed" (15 + 1 new).

## Concerns / not verifiable without a client
- Title is 23 chars: inside the codec limit TITLE_MAX_LENGTH = 32, but above TITLE_LENGTH = 16 (the limit when a player signs a book in the UI). Codec and server accept it; how the client tooltip/book screen shows a 23-char title was not seen.
- Page rendering (line wrapping, whether every page fits on one screen at ~14 lines) not seen; pages are kept <= 189 chars with few line breaks, under the 256-char own limit.
- "East wall" assumes +X = east (vanilla convention).
