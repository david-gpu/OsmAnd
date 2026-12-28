package net.osmand.router;

import static net.osmand.router.RouteTestSupport.assertExcludesWay;
import static net.osmand.router.RouteTestSupport.assertIncludesWay;

import java.util.HashMap;
import java.util.Map;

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

	private RouteTestSupport.RouteResult route(boolean lowStress, boolean conflictEnabled) throws Exception {
		Map<String, String> params = new HashMap<>();
		if (conflictEnabled) {
			if (lowStress) {
				params.put(GeneralRouter.LOW_TRAFFIC_STRESS_TOLERANCE, "true");
			}
		} else {
			params.put(GeneralRouter.LANE_CONFLICT_TIME, "0");
			params.put(GeneralRouter.LANE_MERGE_TIME, "0");
		}
		return RouteTestSupport.route(MAP, "bicycle", START, END, params);
	}

	private void assertStaysOnMainStreet(RouteTestSupport.RouteResult route) {
		assertIncludesWay(route, MAIN_STREET);
		assertExcludesWay(route, CROSS_STREET);
		assertExcludesWay(route, WEST_SIDEWALK);
		assertExcludesWay(route, PEDESTRIAN_CROSSING);
		assertExcludesWay(route, EAST_SIDEWALK);
	}

	@Test
	public void testDirectStaysOnMainStreet() throws Exception {
		assertStaysOnMainStreet(route(false, true));
	}

	@Test
	public void testLowStressStaysOnMainStreetBecauseProtectedCrossingIsNotConflictExempt() throws Exception {
		assertStaysOnMainStreet(route(true, true));
	}

	@Test
	public void testDirectRouteMatchesNoConflictCostRoute() throws Exception {
		RouteTestSupport.RouteResult direct = route(false, true);
		RouteTestSupport.RouteResult noConflictCost = route(false, false);
		assertStaysOnMainStreet(direct);
		assertStaysOnMainStreet(noConflictCost);
		RouteTestSupport.assertSameRoute(noConflictCost, direct);
	}
}
