package net.osmand.router;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.io.File;
import java.io.RandomAccessFile;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.Test;

import net.osmand.binary.BinaryMapIndexReader;
import net.osmand.binary.ObfConstants;
import net.osmand.data.LatLon;
import net.osmand.router.RoutingConfiguration.RoutingMemoryLimits;

/**
 * Geometry approximating the intersection of Sentinel Road and Murray Ross Parkway
 * (York University Heights, Toronto), with the Finch Corridor Recreational Trail
 * crossing Sentinel Road south of Murray Ross Parkway.
 *
 * <p>Sentinel Road is split into one-way northbound and southbound carriageways.
 * Murray Ross Parkway is split into one-way eastbound and westbound carriageways.
 * The trail is a two-way cycleway that crosses the northbound and southbound
 * carriageways at two separate signalized crossing nodes.</p>
 */
public class SentinelTrailCrossingRoutingTest {

	private static final String MAP = "src/test/resources/routing/sentinel_trail_crossing_test.obf";
	private static final RoutingMemoryLimits MEMORY_LIMITS = new RoutingMemoryLimits(64, 64);

	// Finch Corridor Recreational Trail east of Sentinel Road
	private static final LatLon START = new LatLon(43.7648458, -79.4997603);
	// Sentinel Road south of Murray Ross Parkway (southbound carriageway)
	private static final LatLon END = new LatLon(43.7633412, -79.5008811);

	private static final long TRAIL_CROSSING = 1179801839L;
	private static final long SENTINEL_SOUTHBOUND = 488576822L;
	private static final long SENTINEL_NORTHBOUND = 8068383L;
	private static final long MURRAY_ROSS_WESTBOUND = 416812476L;
	private static final Set<Long> LOOP_WAYS = new HashSet<>(
			Arrays.asList(SENTINEL_NORTHBOUND, 33073980L, MURRAY_ROSS_WESTBOUND, 33073983L));

	private List<Long> routeWays(boolean conflictEnabled) throws Exception {
		RandomAccessFile raf = new RandomAccessFile(MAP, "r");
		try {
			BinaryMapIndexReader[] maps = new BinaryMapIndexReader[] {
					new BinaryMapIndexReader(raf, new File(MAP))
			};
			Map<String, String> params = new HashMap<>();
			if (conflictEnabled) {
				params.put(GeneralRouter.LOW_TRAFFIC_STRESS_TOLERANCE, "true");
			} else {
				params.put(GeneralRouter.LANE_CONFLICT_TIME, "0");
				params.put(GeneralRouter.LANE_MERGE_TIME, "0");
			}
			RoutingConfiguration config = RoutingConfiguration.getDefault().build("bicycle",
					MEMORY_LIMITS, params);
			RoutePlannerFrontEnd fe = new RoutePlannerFrontEnd();
			fe.CALCULATE_MISSING_MAPS = false;
			RoutingContext ctx = fe.buildRoutingContext(config, null, maps,
					RoutePlannerFrontEnd.RouteCalculationMode.NORMAL);
			ctx.leftSideNavigation = false;
			List<RouteSegmentResult> segments = fe.searchRoute(ctx, START, END, Collections.emptyList()).detailed;
			List<Long> ways = new ArrayList<>();
			for (RouteSegmentResult seg : segments) {
				long id = ObfConstants.getOsmObjectId(seg.getObject());
				if (ways.isEmpty() || ways.get(ways.size() - 1) != id) {
					ways.add(id);
				}
			}
			return ways;
		} finally {
			raf.close();
		}
	}

	private void assertDirectTrailToSouthboundSentinel(List<Long> ways) {
		assertTrue("Route should use the trail crossing: " + ways, ways.contains(TRAIL_CROSSING));
		assertTrue("Route should enter southbound Sentinel Road: " + ways, ways.contains(SENTINEL_SOUTHBOUND));
		for (Long loopWay : LOOP_WAYS) {
			assertFalse("Route must not detour through the intersection loop (way " + loopWay + "): " + ways,
					ways.contains(loopWay));
		}
	}

	@Test
	public void testTrailToSouthboundSentinelWithoutConflictCost() throws Exception {
		assertDirectTrailToSouthboundSentinel(routeWays(false));
	}

	@Test
	public void testTrailToSouthboundSentinelWithConflictCostAvoidsForbiddenTurn() throws Exception {
		List<Long> ways = routeWays(true);
		assertFalse("Route should avoid the protected trail crossing with conflict cost enabled: " + ways,
				ways.contains(TRAIL_CROSSING));
		assertTrue("Route should detour through the intersection loop: " + ways,
				ways.contains(SENTINEL_SOUTHBOUND) && !Collections.disjoint(ways, LOOP_WAYS));
		assertFalse("Route must not turn directly from the protected trail crossing into southbound Sentinel Road: "
				+ ways,
				ways.contains(TRAIL_CROSSING) && ways.contains(SENTINEL_SOUTHBOUND)
						&& Collections.disjoint(ways, LOOP_WAYS));
	}
}
