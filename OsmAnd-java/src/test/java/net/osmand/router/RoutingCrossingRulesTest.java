package net.osmand.router;

import static org.junit.Assert.assertEquals;

import java.util.HashMap;
import java.util.Map;

import org.junit.Test;

import net.osmand.binary.BinaryMapRouteReaderAdapter.RouteRegion;
import net.osmand.binary.RouteDataObject;
import net.osmand.router.GeneralRouter.RouteDataObjectAttribute;
import net.osmand.router.RoutingConfiguration.RoutingMemoryLimits;

public class RoutingCrossingRulesTest {

	private static final RoutingMemoryLimits MEMORY_LIMITS = new RoutingMemoryLimits(64, 64);
	private static final Map<String, GeneralRouter> ROUTERS = new HashMap<>();

	private static final String[] OLD_SIGNALIZED = {
			"highway", "crossing", "crossing", "traffic_signals" };
	private static final String[] NEW_SIGNALIZED = {
			"highway", "crossing", "crossing:signals", "yes", "crossing:markings", "zebra" };
	private static final String[] OLD_MARKED = {
			"highway", "crossing", "crossing", "uncontrolled" };
	private static final String[] NEW_MARKED = {
			"highway", "crossing", "crossing:signals", "no", "crossing:markings", "zebra" };
	private static final String[] OLD_UNMARKED = {
			"highway", "crossing", "crossing", "unmarked" };
	private static final String[] NEW_UNMARKED = {
			"highway", "crossing", "crossing:signals", "no", "crossing:markings", "no" };

	@Test
	public void testBicycleCrossingCosts() {
		GeneralRouter router = router("bicycle");
		assertPointPair("bicycle", 15f, OLD_SIGNALIZED, NEW_SIGNALIZED);
		assertPointPair("bicycle", 5f, OLD_MARKED, NEW_MARKED);
		assertPointPair("bicycle", 5f, OLD_UNMARKED, NEW_UNMARKED);
		assertPointPair("bicycle", 15f,
				new String[] { "crossing", "traffic_signals" },
				new String[] { "crossing:signals", "yes" });
		assertPointPair("bicycle", 15f, OLD_SIGNALIZED, new String[] {
				"highway", "crossing", "crossing:signals", "yes", "crossing:markings", "no" });

		assertEquals("bicycle signalized crossing routing obstacle",
				0f, router.defineRoutingObstacle(pointRoad(OLD_SIGNALIZED), 0, false), 0.001f);
		assertEquals("bicycle signalized crossing routing obstacle",
				0f, router.defineRoutingObstacle(pointRoad(NEW_SIGNALIZED), 0, false), 0.001f);
	}

	@Test
	public void testPedestrianCrossingCosts() {
		String profile = "pedestrian";
		assertPointPair(profile, 30f, OLD_SIGNALIZED, NEW_SIGNALIZED);
		assertPointPair(profile, 5f, OLD_MARKED, NEW_MARKED);
		assertPointPair(profile, 10f, OLD_UNMARKED, NEW_UNMARKED);
		assertPointPair(profile, 30f,
				new String[] { "crossing", "traffic_signals" },
				new String[] { "crossing:signals", "yes" });
		assertPointPair(profile, 30f, OLD_SIGNALIZED, new String[] {
				"highway", "crossing", "crossing:signals", "yes", "crossing:markings", "no" });
	}

	@Test
	public void testHighwayTrafficSignalsPrecedence() {
		assertPointPair("bicycle", 15f,
				new String[] { "highway", "traffic_signals", "crossing", "traffic_signals" },
				new String[] { "highway", "traffic_signals", "crossing:signals", "yes" });
		assertPointPair("pedestrian", 5f,
				new String[] { "highway", "traffic_signals", "crossing", "traffic_signals" },
				new String[] { "highway", "traffic_signals", "crossing:signals", "yes" });
	}

	@Test
	public void testBicycleStraightCostsForCrossingWays() {
		GeneralRouter router = router("bicycle");
		for (RouteDataObjectAttribute attribute : new RouteDataObjectAttribute[] {
				RouteDataObjectAttribute.UNPROTECTED_STRAIGHT_COST,
				RouteDataObjectAttribute.PROTECTED_STRAIGHT_COST }) {
			RouteDataObject legacy = wayRoad("highway", "footway", "crossing", "uncontrolled");
			RouteDataObject modern = wayRoad("highway", "footway", "crossing:signals", "no",
					"crossing:markings", "zebra");
			RouteDataObject unmarked = wayRoad("highway", "footway", "crossing:signals", "no",
					"crossing:markings", "no");

			assertEquals(attribute + " legacy crossing way",
					5d, router.evaluateTurnCost(legacy, attribute), 0.001d);
			assertEquals(attribute + " modern crossing way",
					5d, router.evaluateTurnCost(modern, attribute), 0.001d);
			assertEquals(attribute + " unmarked crossing way",
					0d, router.evaluateTurnCost(unmarked, attribute), 0.001d);
		}
	}

	@Test
	public void testBicycleUTurnCostsForCrossingWays() {
		GeneralRouter router = router("bicycle");
		for (RouteDataObjectAttribute attribute : new RouteDataObjectAttribute[] {
				RouteDataObjectAttribute.UNPROTECTED_UTURN_COST,
				RouteDataObjectAttribute.PROTECTED_UTURN_COST }) {
			assertEquals(attribute + " safe road",
					0d, router.evaluateTurnCost(wayRoad("highway", "residential"), attribute), 0.001d);
			assertEquals(attribute + " legacy crossing",
					Double.POSITIVE_INFINITY,
					router.evaluateTurnCost(wayRoad("highway", "footway", "crossing", "traffic_signals"),
							attribute), 0.001d);
			assertEquals(attribute + " modern signals",
					Double.POSITIVE_INFINITY,
					router.evaluateTurnCost(wayRoad("highway", "footway", "crossing:signals", "yes"),
							attribute), 0.001d);
			assertEquals(attribute + " modern markings",
					Double.POSITIVE_INFINITY,
					router.evaluateTurnCost(wayRoad("highway", "footway", "crossing:markings", "zebra"),
							attribute), 0.001d);
			assertEquals(attribute + " modern island",
					Double.POSITIVE_INFINITY,
					router.evaluateTurnCost(wayRoad("highway", "footway", "crossing:island", "yes"),
							attribute), 0.001d);
		}
	}

	private static void assertPointPair(String profile, float expectedObstacleTime,
			String[] legacyTags, String[] modernTags) {
		GeneralRouter router = router(profile);
		RouteDataObject legacy = pointRoad(legacyTags);
		RouteDataObject modern = pointRoad(modernTags);

		assertEquals(profile + " legacy obstacle_time",
				expectedObstacleTime, router.defineObstacle(legacy, 0, false), 0.001f);
		assertEquals(profile + " modern obstacle_time",
				expectedObstacleTime, router.defineObstacle(modern, 0, false), 0.001f);
		assertEquals(profile + " legacy/modern routing obstacle",
				router.defineRoutingObstacle(legacy, 0, false),
				router.defineRoutingObstacle(modern, 0, false), 0.001f);
	}

	private static GeneralRouter router(String profile) {
		return ROUTERS.computeIfAbsent(profile, p -> RoutingConfiguration.getDefault()
				.build(p, MEMORY_LIMITS, new HashMap<>()).router);
	}

	private static RouteDataObject pointRoad(String... tagValues) {
		RouteRegion region = new RouteRegion();
		RouteDataObject road = new RouteDataObject(region);
		road.pointsX = new int[] { 0 };
		road.pointsY = new int[] { 0 };
		road.pointTypes = new int[][] { rules(region, tagValues) };
		return road;
	}

	private static RouteDataObject wayRoad(String... tagValues) {
		RouteRegion region = new RouteRegion();
		RouteDataObject road = new RouteDataObject(region);
		road.types = rules(region, tagValues);
		return road;
	}

	private static int[] rules(RouteRegion region, String... tagValues) {
		if (tagValues.length % 2 != 0) {
			throw new IllegalArgumentException("Expected tag/value pairs");
		}
		int[] ids = new int[tagValues.length / 2];
		for (int i = 0; i < tagValues.length; i += 2) {
			int id = region.routeEncodingRules.size();
			region.initRouteEncodingRule(id, tagValues[i], tagValues[i + 1]);
			ids[i / 2] = id;
		}
		return ids;
	}
}
