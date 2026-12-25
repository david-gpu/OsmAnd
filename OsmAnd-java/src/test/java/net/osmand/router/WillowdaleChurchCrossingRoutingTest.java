package net.osmand.router;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.io.File;
import java.io.RandomAccessFile;
import java.util.ArrayList;
import java.util.Arrays;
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
 * Willowdale Avenue crossing scenario in North York, Toronto.
 *
 * <p>The start is on Dudley Avenue near McKee Avenue and the destination is on
 * Longmore Street. Willowdale Avenue is a busy tertiary road with
 * {@code cycleway=track}. Church Avenue crosses Willowdale with traffic
 * signals and continues east as way 44521854 ({@code maxspeed=30}) to
 * Longmore Street. McKee, Norton and Parkview cross Willowdale without
 * signals.</p>
 *
 * <p>These tests characterize the current routing behavior: with the
 * protected-bike-lane bonus, the steeper highway multipliers, and the
 * right-turn-on-red conflicts on protected pedestrian crossings, low-stress
 * routing crosses Willowdale Avenue via the signalized Church Avenue road
 * intersection instead of the unprotected McKee footway crossing. Direct
 * routing uses the unprotected Norton Avenue crossing. The protected Church
 * footway crossing is not selected at low stress, for direct routing, or even
 * when Church Avenue east is forced.</p>
 */
public class WillowdaleChurchCrossingRoutingTest {

	private static final String MAP = "src/test/resources/routing/willowdale_church_crossing_test.obf";
	private static final RoutingMemoryLimits MEMORY_LIMITS = new RoutingMemoryLimits(64, 64);

	private static final LatLon START = new LatLon(43.77399534, -79.40672564);
	private static final LatLon END = new LatLon(43.77506849, -79.40146127);
	// Midpoint of Church Avenue east of Willowdale (way 44521854).
	private static final LatLon CHURCH_EAST_MID = new LatLon(43.7762, -79.4030);
	// Church Avenue / Longmore Street intersection.
	private static final LatLon CHURCH_LONGMORE = new LatLon(43.7764487, -79.4020450);

	private static final long DUDLEY_SOUTH = 44521852L;
	private static final long MCKEE_WEST = 507689462L;
	private static final long MCKEE_EAST = 79424477L;
	private static final long LONGMORE = 14884394L;
	private static final long NORTON_WEST = 18963868L;
	private static final long NORTON_EAST = 35345411L;
	private static final long CHURCH_WEST = 1445381363L;
	private static final long CHURCH_EAST = 44521854L;

	// Unprotected footway crossing of Willowdale Avenue just north of McKee Avenue.
	private static final long MCKEE_WILLOWDALE_CROSSING = 1444303159L;
	// Protected (signalized) footway crossing of Willowdale Avenue at Church Avenue.
	private static final long CHURCH_WILLOWDALE_CROSSING = 1444303164L;

	private static class RouteResult {
		final List<Long> ways = new ArrayList<>();
		double routingTime;
		double distance;
	}

	private RouteResult route(boolean lowStress, List<LatLon> intermediates) throws Exception {
		RandomAccessFile raf = new RandomAccessFile(MAP, "r");
		try {
			BinaryMapIndexReader[] maps = new BinaryMapIndexReader[] {
					new BinaryMapIndexReader(raf, new File(MAP))
			};
			Map<String, String> params = new HashMap<>();
			if (lowStress) {
				params.put(GeneralRouter.LOW_TRAFFIC_STRESS_TOLERANCE, "true");
			}
			RoutingConfiguration config = RoutingConfiguration.getDefault().build("bicycle", MEMORY_LIMITS, params);
			RoutePlannerFrontEnd fe = new RoutePlannerFrontEnd();
			fe.CALCULATE_MISSING_MAPS = false;
			RoutingContext ctx = fe.buildRoutingContext(config, null, maps,
					RoutePlannerFrontEnd.RouteCalculationMode.NORMAL);
			ctx.leftSideNavigation = false;
			List<RouteSegmentResult> segments = fe.searchRoute(ctx, START, END, intermediates).detailed;
			RouteResult result = new RouteResult();
			result.routingTime = ctx.routingTime;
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

	private RouteResult route(boolean lowStress) throws Exception {
		return route(lowStress, Collections.emptyList());
	}

	@Test
	public void testLowStressUsesChurchAvenueIntersection() throws Exception {
		RouteResult route = route(true);
		assertTrue("Expected the route to use Church Avenue west and east: " + route.ways,
				route.ways.contains(CHURCH_WEST) && route.ways.contains(CHURCH_EAST));
		assertFalse("Expected the protected Church/Willowdale footway crossing not to be used: " + route.ways,
				route.ways.contains(CHURCH_WILLOWDALE_CROSSING));
		assertFalse("Expected the route not to use the McKee footway crossing: " + route.ways,
				route.ways.contains(MCKEE_WILLOWDALE_CROSSING));
	}

	@Test
	public void testDirectUsesUnprotectedNortonAvenueCrossing() throws Exception {
		RouteResult route = route(false);
		assertTrue("Expected the direct route to use Norton Avenue: " + route.ways,
				route.ways.contains(NORTON_WEST) && route.ways.contains(NORTON_EAST));
		assertFalse("Expected the protected Church/Willowdale crossing not to be used: " + route.ways,
				route.ways.contains(CHURCH_WILLOWDALE_CROSSING));
	}

	@Test
	public void testProtectedChurchCrossingNotSelectedForLowStressOrDirect() throws Exception {
		RouteResult lowStress = route(true);
		assertFalse("Low-stress should not select the protected Church footway crossing: " + lowStress.ways,
				lowStress.ways.contains(CHURCH_WILLOWDALE_CROSSING));
		assertTrue("Low-stress should use the Church Avenue road intersection: " + lowStress.ways,
				lowStress.ways.contains(CHURCH_WEST) && lowStress.ways.contains(CHURCH_EAST));
		RouteResult direct = route(false);
		assertFalse("Direct should not select the protected Church footway crossing: " + direct.ways,
				direct.ways.contains(CHURCH_WILLOWDALE_CROSSING));
		assertFalse("Direct should not use Church Avenue: " + direct.ways,
				direct.ways.contains(CHURCH_WEST) || direct.ways.contains(CHURCH_EAST));
	}

	@Test
	public void testForcedLowStressChurchRouteUsesChurchAvenueEast() throws Exception {
		RouteResult direct = route(true);
		RouteResult forced = route(true, Arrays.asList(CHURCH_LONGMORE));
		assertFalse("Forced route should not use the protected Church/Willowdale footway crossing: " + forced.ways,
				forced.ways.contains(CHURCH_WILLOWDALE_CROSSING));
		assertTrue("Forced route should use Church Avenue west (way 1445381363): " + forced.ways,
				forced.ways.contains(CHURCH_WEST));
		assertTrue("Forced route should continue east on Church Avenue (way 44521854): " + forced.ways,
				forced.ways.contains(CHURCH_EAST));
		assertEquals("Forced Church route should match the low-stress direct distance ("
				+ forced.distance + " vs " + direct.distance + ")",
				direct.distance, forced.distance, 1e-3);
		assertEquals("Forced Church route should match the low-stress direct time ("
				+ forced.routingTime + " vs " + direct.routingTime + ")",
				direct.routingTime, forced.routingTime, 0.05);
	}
}
