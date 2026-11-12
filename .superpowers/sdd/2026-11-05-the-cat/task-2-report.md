# Task 2 Report: Bond and prize logic (pure Java)

Status: DONE

## Files created
- <repo>/src/main/java/com/thecat/logic/BondLogic.java
- <repo>/src/main/java/com/thecat/logic/PrizeRoller.java
- <repo>/src/test/java/com/thecat/logic/BondLogicTest.java
- <repo>/src/test/java/com/thecat/logic/PrizeRollerTest.java

## Failing run (Step 2, before implementation)
Command: `JAVA_HOME=/opt/homebrew/opt/openjdk@25/libexec/openjdk.jdk/Contents/Home ./gradlew test`
Result: compileTestJava FAILED, 12 errors, e.g. `cannot find symbol: variable PrizeRoller` (PrizeRollerTest.java) and `cannot find symbol: variable BondLogic` / `FoodTier` (BondLogicTest.java). `BUILD FAILED in 3s`.

## Passing run (Step 4, after implementation)
Command: same as above.
```
> Task :compileJava
> Task :compileTestJava
> Task :test
BUILD SUCCESSFUL in 5s
```
Test results (build/test-results/test/*.xml):
- com.thecat.logic.PrizeRollerTest: tests=2, failures=0, errors=0
- com.thecat.logic.BondLogicTest: tests=2, failures=0, errors=0

## Deviations
- Test imports: `com.thecat.logic.BondLogic.FoodTier` and `com.thecat.logic.PrizeRoller.PrizeEntry` imported explicitly, as the brief instructed. Names not renamed.
- Added a private constructor to both utility classes (`BondLogic`, `PrizeRoller`) to prevent instantiation. Not in the brief's code; does not change the public API.
- Test files use `org.junit.jupiter.api` imports (not in the brief's snippet, which omitted them).
- No git commit (no repo).
