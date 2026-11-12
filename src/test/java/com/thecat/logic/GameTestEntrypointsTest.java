package com.thecat.logic;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The gametest entrypoints are listed by hand in src/gametest/resources/fabric.mod.json. Every gametest source file
 * (a class with an {@code @GameTest} method) must be listed there, and every listed class must exist, so a new
 * gametest class cannot be skipped silently. Runs from the project directory (Gradle's default test working dir).
 */
class GameTestEntrypointsTest {
    @Test void everyGameTestClassIsAnEntrypoint() throws IOException {
        Path root = Path.of("src/gametest");
        assertTrue(Files.isDirectory(root), "run from the project directory: " + Path.of("").toAbsolutePath());
        Set<String> classes = new TreeSet<>();
        Path srcDir = root.resolve("java");
        try (Stream<Path> files = Files.walk(srcDir)) {
            for (Path f : files.filter(p -> p.toString().endsWith(".java")).toList()) {
                String text = Files.readString(f, StandardCharsets.UTF_8);
                if (!text.contains("@GameTest")) continue;
                String rel = srcDir.relativize(f).toString().replace(java.io.File.separatorChar, '.');
                classes.add(rel.substring(0, rel.length() - ".java".length()));
            }
        }
        var json = com.google.gson.JsonParser.parseString(
            Files.readString(root.resolve("resources/fabric.mod.json"), StandardCharsets.UTF_8)).getAsJsonObject();
        Set<String> listed = new TreeSet<>();
        json.getAsJsonObject("entrypoints").getAsJsonArray("fabric-gametest").forEach(e -> listed.add(e.getAsString()));
        assertTrue(classes.size() >= 4, "found only " + classes);
        assertEquals(classes, listed, "gametest classes vs fabric-gametest entrypoints");
        assertTrue(List.copyOf(listed).stream().allMatch(c -> c.startsWith("com.thecat.")));
    }
}
