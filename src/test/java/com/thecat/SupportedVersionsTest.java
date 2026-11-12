package com.thecat;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import net.fabricmc.loader.api.Version;
import net.fabricmc.loader.api.metadata.version.VersionPredicate;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Build check: the {@code depends.minecraft} range in the built fabric.mod.json (parsed with Fabric Loader's own
 * predicate parser) must accept every version in gradle.properties {@code supported_minecraft_versions}, reject the
 * neighbouring versions, and the version being compiled against must be in that list.
 */
class SupportedVersionsTest {
	private static final List<String> SUPPORTED = Arrays.stream(
		System.getProperty("thecat.supportedMinecraftVersions", "").split(",")).map(String::trim).filter(s -> !s.isEmpty()).toList();

	private static String minecraftDependency() throws Exception {
		try (InputStream in = SupportedVersionsTest.class.getResourceAsStream("/fabric.mod.json")) {
			assertNotNull(in, "fabric.mod.json not on the test classpath");
			String json = new String(in.readAllBytes(), StandardCharsets.UTF_8);
			Matcher m = Pattern.compile("\"minecraft\"\\s*:\\s*\"([^\"]*)\"").matcher(json);
			assertTrue(m.find(), "fabric.mod.json has no string depends.minecraft");
			return m.group(1);
		}
	}

	@Test void supportedListIsPassedByTheBuild() {
		assertFalse(SUPPORTED.isEmpty(), "thecat.supportedMinecraftVersions system property missing");
	}

	@Test void compiledVersionIsSupported() {
		assertTrue(SUPPORTED.contains(System.getProperty("thecat.minecraftVersion")),
			"minecraft_version " + System.getProperty("thecat.minecraftVersion") + " not in " + SUPPORTED);
	}

	@Test void fabricModJsonRangeMatchesSupportedVersions() throws Exception {
		VersionPredicate p = VersionPredicate.parse(minecraftDependency());
		for (String v : SUPPORTED) assertTrue(p.test(Version.parse(v)), p + " rejects supported " + v);
		for (String v : List.of("26.1.2", "26.4", "27.0")) {
			if (!SUPPORTED.contains(v)) assertFalse(p.test(Version.parse(v)), p + " accepts unsupported " + v);
		}
	}
}
