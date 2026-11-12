# Task 3 Report: Hunger, hostility, hunger bar and damage rules (pure Java)

Status: DONE

## Files created
- `src/main/java/com/thecat/logic/HungerLogic.java`
- `src/main/java/com/thecat/logic/DamageRules.java`
- `src/main/java/com/thecat/logic/HungerBar.java` (imports `com.thecat.logic.BondLogic.FoodTier`)
- `src/test/java/com/thecat/logic/HungerLogicTest.java` (6 tests)
- `src/test/java/com/thecat/logic/DamageRulesTest.java` (2 tests)
- `src/test/java/com/thecat/logic/HungerBarTest.java` (6 tests)

No git repo, so no commits. No files outside task scope were touched.

## Failing run (before implementation)
Command: `JAVA_HOME=/opt/homebrew/opt/openjdk@25/libexec/openjdk.jdk/Contents/Home ./gradlew test --rerun-tasks`

```
> Task :compileTestJava FAILED
  DamageRulesTest.java: error: package DamageRules does not exist
  HungerBarTest.java: error: package HungerBar does not exist
  ... 35 errors
BUILD FAILED in 994ms
```

## Passing run (after implementation)
Command: same, with `--rerun-tasks` so tests actually executed.

```
> Task :compileJava
> Task :compileTestJava
> Task :test
BUILD SUCCESSFUL in 1s
```

Per-class results from `build/test-results/test/`:
- HungerLogicTest: 6 tests, 0 failures, 0 errors
- DamageRulesTest: 2 tests, 0 failures, 0 errors
- HungerBarTest: 6 tests, 0 failures, 0 errors
- BondLogicTest: 2 tests, 0 failures, 0 errors (pre-existing)
- PrizeRollerTest: 2 tests, 0 failures, 0 errors (pre-existing)

## Deviations
- Added private constructors to the three new utility classes (`HungerLogic`, `DamageRules`) and to `HungerBar`, matching the style of `BondLogic`. Behaviour and public API are unchanged.
- `HungerBarTest` imports `FoodTier` via `import com.thecat.logic.BondLogic.FoodTier;` rather than the fully qualified `BondLogic.FoodTier` in the brief. Same type, cleaner test code.
- `HungerBar.java` imports `FoodTier` directly, so `feedAmount(FoodTier tier)` is used instead of `feedAmount(BondLogic.FoodTier tier)`. Same signature after erasure of the import.
- Test file contents otherwise match the brief verbatim; imports were added for JUnit assertions.

## Concerns
None blocking.
