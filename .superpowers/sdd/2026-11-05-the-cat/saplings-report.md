# Saplings report
Changed:
- src/main/java/com/thecat/event/StarterKitHandler.java: chest fill extracted to public static fillChest(chest, bonus). Slots 0-3 lava, water, rod, 4 spruce saplings (always); slots 4-5 gravel x2 + wooden hoe only when bonus (single 50% roll unchanged). Chest has 27 slots.
- src/gametest/java/com/thecat/StarterGameTest.java: asserts saplings (count 4) at slot 3 and shifted bundle slots on the real spawn; plus deterministic checks of fillChest with bundle present and absent.
- docs/superpowers/specs/2026-11-05-the-cat-design.md: chest line updated.
Tests: `JAVA_HOME=/opt/homebrew/opt/openjdk@25/libexec/openjdk.jdk/Contents/Home ./gradlew build --rerun-tasks` -> BUILD SUCCESSFUL; 45 unit tests, 15 gametests passed.
