# Task 1 report: DONE_WITH_CONCERNS

Files created: settings.gradle, gradle.properties, build.gradle, src/main/resources/fabric.mod.json, src/main/java/com/thecat/TheCatMod.java, plus the wrapper (gradlew, gradlew.bat, gradle/wrapper/*).

Versions used: Minecraft 26.3 (stable), Fabric Loader 0.20.1, Fabric API 0.165.2+26.3, Loom 1.20.0-alpha.4 (printed at configure time), Gradle wrapper 9.8.2 (same as the official template), JUnit BOM 5.11.0, Java release 25.

Deviations from the brief:
- Plugin id is `net.fabricmc.fabric-loom`, taken from the official example mod. The template pins loom 1.19-SNAPSHOT; I kept the brief's 1.20.0-alpha.4, set as `loom_version` in gradle.properties, and it resolved and built.
- The wrapper is Gradle 9.8.2, not the installed 9.0.0, because that is what the template uses.
- The template's `splitEnvironmentSourceSets` and client entrypoint were left out. This is the plain single-source-set scaffold.
- The Java floor of >=25 matches the template.
- gradle.properties uses `mod_version`; build.gradle maps it to `version`.

Commands:
- `gradle wrapper` failed with "Unsupported class file major version 70". The default JDK 26 is too new for Gradle 9.0.0.
- I bootstrapped the wrapper with `JAVA_HOME=/opt/homebrew/opt/openjdk@25/libexec/openjdk.jdk/Contents/Home /opt/homebrew/Cellar/gradle/9.0.0/libexec/bin/gradle wrapper --gradle-version 9.8.2`. build.gradle had to be moved aside during this step because the plugin block is evaluated first.
- `./gradlew build` with JAVA_HOME set to JDK 25: BUILD SUCCESSFUL, producing build/libs/thecat-0.1.0.jar and thecat-0.1.0-sources.jar.
- `./gradlew test`: BUILD SUCCESSFUL, "test NO-SOURCE" because there are no tests yet.
- `runClient` was NOT run. This session has no display. The mod loading in game is unverified.

Concerns:
- Builds must run with JDK 25 (`JAVA_HOME=/opt/homebrew/opt/openjdk@25/libexec/openjdk.jdk/Contents/Home`). JDK 26, the machine default, breaks the build, and the Homebrew openjdk@22, @23 and @24 links all actually point to 26.
- The `loom_version` property pattern means the plugin version lives in gradle.properties.
