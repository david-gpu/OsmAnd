package net.osmand.router;

import static net.osmand.router.RouteTestSupport.assertExcludesWay;
import static net.osmand.router.RouteTestSupport.assertIncludesWay;

import java.util.HashMap;

import org.junit.Test;

import net.osmand.data.LatLon;

public class IntersectionBypassRoutingTest {

	private static final String MAP = "src/test/resources/routing/intersection_bypass_test.obf";
	private static final LatLon START = new LatLon(52.0, 13.0002);
	private static final LatLon END = new LatLon(52.0, 13.0038);

	private static final long MAIN_STREET = 101L;
	private static final long CROSS_STREET = 102L;
	private static final long WEST_SIDEWALK = 103L;
	private static final long PEDESTRIAN_CROSSING = 104L;
	private static final long EAST_SIDEWALK = 105L;

	private RouteTestSupport.RouteResult route() throws Exception {
		return RouteTestSupport.route(MAP, "bicycle", START, END, new HashMap<>());
	}

	@Test
	public void testUsesSignalizedSidewalkBypass() throws Exception {
		RouteTestSupport.RouteResult route = route();
		assertIncludesWay(route, MAIN_STREET);
		assertExcludesWay(route, CROSS_STREET);
		assertIncludesWay(route, WEST_SIDEWALK);
		assertIncludesWay(route, PEDESTRIAN_CROSSING);
		assertIncludesWay(route, EAST_SIDEWALK);
	}
}
