# Task 4 Report: Chew rules and data files

Status: DONE

## Files created
- src/main/java/com/thecat/logic/ChewRules.java (per brief; added a private constructor)
- src/main/resources/data/thecat/prize_pool.json (verbatim from brief, one entry per line)
- src/main/resources/data/thecat/food_tiers.json (verbatim from brief)
- src/test/java/com/thecat/logic/ChewRulesTest.java (per brief)
- src/test/java/com/thecat/logic/DataFilesTest.java (new; regex-based parse, JDK APIs only, no JSON dependency)

## Failing run (TDD step: ChewRulesTest written before implementation)
```
> Task :compileTestJava FAILED
ChewRulesTest.java:10: error: cannot find symbol  ChewRules.ticksToBreak(...)
... 5 errors
BUILD FAILED in 795ms
```

## Passing run
```
> Task :compileJava
> Task :processResources
> Task :compileTestJava
> Task :test
BUILD SUCCESSFUL in 1s
```
Results: ChewRulesTest tests=2 failures=0 errors=0; DataFilesTest tests=2 failures=0 errors=0.

## Deviations
- ChewRules has a private constructor (utility class). Behaviour unchanged.
- DataFilesTest checks that the regex matched every `"item"` occurrence in prize_pool.json, so a malformed entry fails the test instead of being silently skipped.
- No git commit performed (no repo).
