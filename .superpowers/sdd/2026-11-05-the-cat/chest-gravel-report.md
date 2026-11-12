# Chest change report
Chest now always holds lava bucket, water bucket, fishing rod, 4 spruce saplings, 2 gravel (slots 0-4); no hoe, no roll.
Files: src/main/java/com/thecat/event/StarterKitHandler.java (starterItems(), fillChest(chest)), src/gametest/java/com/thecat/StarterGameTest.java (exact-content, no-hoe, 5-stack count, fillChest check), design spec, plan.
No unit test touched chest contents (none existed); the bundle-roll gametest assertions were replaced.
Test: `./gradlew build --rerun-tasks` (JDK 25): BUILD SUCCESSFUL, 15/15 gametests pass; unit tests passed (45 baseline, none removed).
