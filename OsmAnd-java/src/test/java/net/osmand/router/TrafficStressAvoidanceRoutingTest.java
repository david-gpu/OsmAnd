package net.osmand.router;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.io.File;
import java.io.RandomAccessFile;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.Test;

import net.osmand.binary.BinaryMapIndexReader;
import net.osmand.binary.ObfConstants;
import net.osmand.data.LatLon;
import net.osmand.router.RoutingConfiguration.RoutingMemoryLimits;

public class TrafficStressAvoidanceRoutingTest {

	private static final String MAP = "src/test/resources/routing/traffic_stress_avoidance_test.obf";
	private static final RoutingMemoryLimits MEMORY_LIMITS = new RoutingMemoryLimits(64, 64);
	private static final LatLon START = new LatLon(51.9990991, 13.0);
	private static final LatLon END = new LatLon(52.0009009, 12.9978050);

	private static final long EAST_ROAD = 201L;
	private static final long BIG_CROSS_ROAD = 202L;
	private static final long WEST_ROAD = 203L;
	private static final long SMALL_SOUTH_ROAD = 204L;

	private static class RouteResult {
		final List<Long> ways = new ArrayList<>();
		double distance;
	}

	private RouteResult route(String tolerance, boolean conflictEnabled) throws Exception {
		RandomAccessFile raf = new RandomAccessFile(MAP, "r");
		try {
			BinaryMapIndexReader[] maps = new BinaryMapIndexReader[] {
					new BinaryMapIndexReader(raf, new File(MAP))
			};
			Map<String, String> params = new HashMap<>();
			if (conflictEnabled) {
				params.put(GeneralRouter.TRAFFIC_STRESS_TOLERANCE, tolerance);
			} else {
				params.put(GeneralRouter.CONFLICT_LANE_TIME, "0");
				params.put(GeneralRouter.CONFLICT_LANE_CHANGE_TIME, "0");
			}
			RoutingConfiguration config = RoutingConfiguration.getDefault().build("bicycle", MEMORY_LIMITS, params);
			RoutePlannerFrontEnd fe = new RoutePlannerFrontEnd();
			fe.CALCULATE_MISSING_MAPS = false;
			RoutingContext ctx = fe.buildRoutingContext(config, null, maps,
					RoutePlannerFrontEnd.RouteCalculationMode.NORMAL);
			ctx.leftSideNavigation = false;
			List<RouteSegmentResult> segments = fe.searchRoute(ctx, START, END, java.util.Collections.emptyList()).detailed;
			RouteResult result = new RouteResult();
			for (RouteSegmentResult seg : segments) {
				long id = ObfConstants.getOsmObjectId(seg.getObject());
				if (result.ways.isEmpty() || result.ways.get(result.ways.size() - 1) != id) {
					result.ways.add(id);
				}
				result.distance += seg.getDistance();
			}
			return result;
		} finally {
			raf.close();
		}
	}

	@Test
	public void testWithoutConflictCostShorterUnprotectedLeftRouteWins() throws Exception {
		RouteResult route = route("50", false);
		assertTrue("Expected short road route: " + route.ways, route.ways.contains(BIG_CROSS_ROAD));
		assertFalse("Expected no low-stress detour: " + route.ways, route.ways.contains(SMALL_SOUTH_ROAD));
		assertTrue("Expected short route through East/West roads: " + route.ways,
				route.ways.contains(EAST_ROAD) && route.ways.contains(WEST_ROAD));
	}

	@Test
	public void testLowStressChoosesProtectedLeftTurnOverUnprotectedTJunctionCrossing() throws Exception {
		RouteResult route = route("0", true);
		assertTrue("Expected direct protected left turn: " + route.ways, route.ways.contains(BIG_CROSS_ROAD));
		assertFalse("Expected no southern detour: " + route.ways, route.ways.contains(SMALL_SOUTH_ROAD));
	}

	@Test
	public void testBalancedStressToleranceChoosesProtectedLeftTurnOverUnprotectedTJunctionCrossing()
			throws Exception {
		RouteResult route = route("50", true);
		assertTrue("Expected direct protected left turn: " + route.ways, route.ways.contains(BIG_CROSS_ROAD));
		assertFalse("Expected no southern detour: " + route.ways, route.ways.contains(SMALL_SOUTH_ROAD));
	}
}
