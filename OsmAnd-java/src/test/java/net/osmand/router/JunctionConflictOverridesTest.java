package net.osmand.router;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import java.io.File;
import java.io.IOException;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

import org.junit.Test;

public class JunctionConflictOverridesTest {

	private static final String VALID_CONTENT =
			"# Junction conflict runtime overrides\n"
			+ "\n"
			+ "default_lane_conflict_time=10\n"
			+ "default_lane_merge_time=15\n"
			+ "protected_bike_lane_cost_bonus=10.0\n"
			+ "highway_cost_multiplier.motorway=200.0\n"
			+ "highway_cost_multiplier.motorway_link=200.0\n"
			+ "highway_cost_multiplier.trunk=100.0\n"
			+ "highway_cost_multiplier.trunk_link=100.0\n"
			+ "highway_cost_multiplier.primary=100.0\n"
			+ "highway_cost_multiplier.primary_link=100.0\n"
			+ "highway_cost_multiplier.secondary=50.0\n"
			+ "highway_cost_multiplier.secondary_link=50.0\n"
			+ "highway_cost_multiplier.tertiary=2.0\n"
			+ "highway_cost_multiplier.tertiary_link=2.0\n"
			+ "highway_cost_multiplier.default=1.0\n";

	private static File tempFile(String content) throws IOException {
		File file = File.createTempFile("junction_conflict", ".properties");
		file.deleteOnExit();
		Files.write(file.toPath(), content.getBytes(StandardCharsets.UTF_8));
		return file;
	}

	private static void assertInvalid(String content, String... expectedMessageParts) throws IOException {
		File file = tempFile(content);
		try {
			JunctionConflictOverrides.load(file);
			fail("Expected IllegalArgumentException");
		} catch (IllegalArgumentException e) {
			String message = e.getMessage();
			assertNotNull(message);
			assertTrue("Message should contain file path: " + message,
					message.contains(file.getAbsolutePath()));
			for (String part : expectedMessageParts) {
				assertTrue("Message should contain '" + part + "': " + message, message.contains(part));
			}
		}
	}

	@Test
	public void testAbsentFileReturnsEmptyMap() throws IOException {
		File file = File.createTempFile("junction_conflict_missing", ".properties");
		assertTrue(file.delete());
		assertTrue(JunctionConflictOverrides.load(file).isEmpty());
	}

	@Test
	public void testCompleteValidFileReturnsAllKeys() throws IOException {
		File file = tempFile(VALID_CONTENT);
		Map<String, String> overrides = JunctionConflictOverrides.load(file);
		assertEquals(JunctionConflictOverrides.REQUIRED_KEYS.size(), overrides.size());
		assertEquals(new HashSet<>(JunctionConflictOverrides.REQUIRED_KEYS), overrides.keySet());
		assertEquals("10", overrides.get("default_lane_conflict_time"));
		assertEquals("15", overrides.get("default_lane_merge_time"));
		assertEquals("10.0", overrides.get("protected_bike_lane_cost_bonus"));
		assertEquals("200.0", overrides.get("highway_cost_multiplier.motorway"));
		assertEquals("1.0", overrides.get("highway_cost_multiplier.default"));
	}

	@Test
	public void testParseReaderAcceptsCompleteContent() throws IOException {
		Map<String, String> overrides = JunctionConflictOverrides.parse(new StringReader(VALID_CONTENT));
		assertEquals(JunctionConflictOverrides.REQUIRED_KEYS.size(), overrides.size());
	}

	@Test
	public void testMissingKeyRejected() throws IOException {
		String content = VALID_CONTENT.replace("highway_cost_multiplier.tertiary_link=2.0\n", "");
		assertInvalid(content, "missing key", "highway_cost_multiplier.tertiary_link");
	}

	@Test
	public void testUnknownKeyRejected() throws IOException {
		String content = VALID_CONTENT + "highway_cost_multiplier.foo=1.0\n";
		assertInvalid(content, "unknown key", "highway_cost_multiplier.foo");
	}

	@Test
	public void testDuplicateKeyRejected() throws IOException {
		String content = VALID_CONTENT + "highway_cost_multiplier.tertiary=7.0\n";
		assertInvalid(content, "duplicate key", "highway_cost_multiplier.tertiary");
	}

	@Test
	public void testMalformedLineRejected() throws IOException {
		String content = VALID_CONTENT + "this is not a key value line\n";
		assertInvalid(content, "malformed line");
	}

	@Test
	public void testInvalidValuesRejected() throws IOException {
		for (String value : Arrays.asList("not-a-number", "-1", "NaN", "Infinity", "")) {
			String content = VALID_CONTENT.replace("highway_cost_multiplier.tertiary=2.0",
					"highway_cost_multiplier.tertiary=" + value);
			assertInvalid(content, "invalid value", "highway_cost_multiplier.tertiary");
		}
	}

	@Test
	public void testParseReaderReportsSource() {
		try {
			JunctionConflictOverrides.parse(new StringReader("bad line"));
			fail("Expected IllegalArgumentException");
		} catch (IllegalArgumentException e) {
			assertTrue(e.getMessage().contains("<junction_conflict.properties>"));
			assertTrue(e.getMessage().contains("malformed line"));
		} catch (IOException e) {
			fail("Unexpected IOException: " + e);
		}
	}

	@Test
	public void testLoadedMapReachesRouterConfiguration() throws IOException {
		String content = VALID_CONTENT
				.replace("default_lane_conflict_time=10", "default_lane_conflict_time=12.5")
				.replace("default_lane_merge_time=15", "default_lane_merge_time=6.5")
				.replace("protected_bike_lane_cost_bonus=10.0", "protected_bike_lane_cost_bonus=2.5")
				.replace("highway_cost_multiplier.tertiary=2.0", "highway_cost_multiplier.tertiary=100.0")
				.replace("highway_cost_multiplier.default=1.0", "highway_cost_multiplier.default=3.0");
		Map<String, String> params = new HashMap<>(JunctionConflictOverrides.load(tempFile(content)));
		params.put(GeneralRouter.LOW_TRAFFIC_STRESS_TOLERANCE, "true");
		ConflictCostConfiguration config = RoutingConfiguration.getDefault()
				.build("bicycle", new RoutingConfiguration.RoutingMemoryLimits(1, 1), params)
				.router.getConflictCostConfiguration();
		assertEquals(12.5, config.getLaneConflictTimeSeconds(), 1e-6);
		assertEquals(6.5, config.getLaneMergeTimeSeconds(), 1e-6);
		assertEquals(2.5, config.getProtectedBikeLaneCostBonus(), 1e-6);
		assertEquals(100.0, config.getHighwayCostMultiplier("tertiary"), 1e-6);
		assertEquals(102.5, config.getHighwayCostMultiplier("tertiary", true), 1e-6);
		assertEquals(3.0, config.getHighwayCostMultiplier(null), 1e-6);
	}

	@Test
	public void testRequiredKeysMatchPlan() {
		Set<String> expected = new HashSet<>(Arrays.asList(
				"default_lane_conflict_time",
				"default_lane_merge_time",
				"protected_bike_lane_cost_bonus",
				"highway_cost_multiplier.motorway",
				"highway_cost_multiplier.motorway_link",
				"highway_cost_multiplier.trunk",
				"highway_cost_multiplier.trunk_link",
				"highway_cost_multiplier.primary",
				"highway_cost_multiplier.primary_link",
				"highway_cost_multiplier.secondary",
				"highway_cost_multiplier.secondary_link",
				"highway_cost_multiplier.tertiary",
				"highway_cost_multiplier.tertiary_link",
				"highway_cost_multiplier.default"));
		assertEquals(expected, new HashSet<>(JunctionConflictOverrides.REQUIRED_KEYS));
	}
}
