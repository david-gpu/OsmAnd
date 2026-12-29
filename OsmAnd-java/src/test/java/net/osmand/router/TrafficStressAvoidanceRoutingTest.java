package net.osmand.router;

import static net.osmand.router.RouteTestSupport.assertExcludesWay;
import static net.osmand.router.RouteTestSupport.assertIncludesWay;

import java.util.HashMap;
import java.util.Map;

import org.junit.Test;

import net.osmand.data.LatLon;

public class TrafficStressAvoidanceRoutingTest {

	private static final String MAP = "src/test/resources/routing/traffic_stress_avoidance_test.obf";
	private static final LatLon START = new LatLon(51.9990991, 13.0);
	private static final LatLon END = new LatLon(52.0009009, 12.9978050);

	private static final long EAST_ROAD = 201L;
	private static final long BIG_CROSS_ROAD = 202L;
	private static final long WEST_ROAD = 203L;
	private static final long SMALL_SOUTH_ROAD = 204L;

	private RouteTestSupport.RouteResult route() throws Exception {
		return RouteTestSupport.route(MAP, "bicycle", START, END, new HashMap<>());
	}

	@Test
	public void testDirectRouteWinsWithTurnCosts() throws Exception {
		RouteTestSupport.RouteResult route = route();
		assertIncludesWay(route, BIG_CROSS_ROAD);
		assertExcludesWay(route, SMALL_SOUTH_ROAD);
		assertIncludesWay(route, EAST_ROAD);
		assertIncludesWay(route, WEST_ROAD);
	}
}
