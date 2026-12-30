package net.osmand.router;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

import org.junit.Test;

import net.osmand.data.LatLon;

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

	@Test
	public void testTrailToSouthboundSentinelUsesDirectCrossing() throws Exception {
		RouteTestSupport.RouteResult route = RouteTestSupport.route(
				RouteTestSupport.torontoRoadMap(), "bicycle", START, END, RouteTestSupport.params());
		assertTrue("Route should use the trail crossing: " + route.ways,
				route.ways.contains(TRAIL_CROSSING));
		assertTrue("Route should enter southbound Sentinel Road: " + route.ways,
				route.ways.contains(SENTINEL_SOUTHBOUND));
		for (Long loopWay : LOOP_WAYS) {
			assertFalse("Route must not detour through the intersection loop (way " + loopWay + "): " + route.ways,
					route.ways.contains(loopWay));
		}
	}
}
