package net.osmand.router;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.io.File;
import java.io.RandomAccessFile;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.Test;

import net.osmand.binary.BinaryMapIndexReader;
import net.osmand.binary.ObfConstants;
import net.osmand.data.LatLon;
import net.osmand.router.RoutingConfiguration.RoutingMemoryLimits;

/**
 * A cyclist riding straight through a signalized intersection should not detour
 * onto an offset signalized pedestrian crossing. The crossing itself is
 * conflict-exempt, so without meaningful turn and footway costs it can be
 * cheaper than staying on the road.
 */
public class IntersectionBypassRoutingTest {

	private static final String MAP = "src/test/resources/routing/intersection_bypass_test.obf";
	private static final RoutingMemoryLimits MEMORY_LIMITS = new RoutingMemoryLimits(64, 64);
	private static final LatLon START = new LatLon(52.0, 13.0002);
	private static final LatLon END = new LatLon(52.0, 13.0038);

	private static final long MAIN_STREET = 101L;
	private static final long WEST_SIDEWALK = 103L;
	private static final long PEDESTRIAN_CROSSING = 104L;
	private static final long EAST_SIDEWALK = 105L;

	private static class RouteResult {
		final List<Long> ways = new ArrayList<>();
		double time;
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
			List<RouteSegmentResult> segments = fe.searchRoute(ctx, START, END, Collections.emptyList()).detailed;
			RouteResult result = new RouteResult();
			for (RouteSegmentResult seg : segments) {
				long id = ObfConstants.getOsmObjectId(seg.getObject());
				if (result.ways.isEmpty() || result.ways.get(result.ways.size() - 1) != id) {
					result.ways.add(id);
				}
			}
			result.time = ctx.routingTime;
			return result;
		} finally {
			raf.close();
		}
	}

	private void assertStaysOnMainStreet(RouteResult route) {
		assertTrue("Expected route on Main Street: " + route.ways, route.ways.contains(MAIN_STREET));
		assertFalse("Route must not use the offset pedestrian crossing: " + route.ways,
				route.ways.contains(PEDESTRIAN_CROSSING));
		assertFalse("Route must not detour onto the west sidewalk: " + route.ways,
				route.ways.contains(WEST_SIDEWALK));
		assertFalse("Route must not detour onto the east sidewalk: " + route.ways,
				route.ways.contains(EAST_SIDEWALK));
	}

	@Test
	public void testBalancedToleranceStaysOnMainStreet() throws Exception {
		assertStaysOnMainStreet(route("50", true));
	}

	@Test
	public void testDirectToleranceStaysOnMainStreet() throws Exception {
		assertStaysOnMainStreet(route("100", true));
	}

	@Test
	public void testLowStressToleranceUsesProtectedCrossingToAvoidIntersection() throws Exception {
		RouteResult route = route("0", true);
		assertTrue("Low-stress route should use the protected crossing: " + route.ways,
				route.ways.contains(PEDESTRIAN_CROSSING));
	}

	@Test
	public void testDirectToleranceSetsConflictAndMergeCostsToZero() throws Exception {
		RouteResult direct = route("100", true);
		RouteResult noConflictCost = route("100", false);
		assertEquals(noConflictCost.time, direct.time, 1e-3);
	}
}
