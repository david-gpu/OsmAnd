package net.osmand.router;

import java.util.Map;

import org.junit.Test;

import net.osmand.data.LatLon;

public class JunctionConflictRoutingTest {

	private static final String MAP = "src/test/resources/routing/junction_conflict_test.obf";

	private static Map<String, String> conflictParams() {
		return RouteTestSupport.params(
				GeneralRouter.LANE_CONFLICT_TIME, "30",
				GeneralRouter.LANE_MERGE_TIME, "20");
	}

	private static void assertCrossing101Route(RouteTestSupport.RouteResult route) {
		RouteTestSupport.assertIncludesWay(route, 101L);
		RouteTestSupport.assertIncludesPoint(route, 101L, 1);
		RouteTestSupport.assertExcludesWay(route, 102L);
	}

	@Test
	public void testSameWayStraightAcrossCrossingRoadStaysOnRoad() throws Exception {
		LatLon start = new LatLon(51.9998, 13.0);
		LatLon end = new LatLon(52.0002, 13.0);
		assertCrossing101Route(RouteTestSupport.route(MAP, "bicycle", start, end, conflictParams()));
	}

	@Test
	public void testPlanRoadDirectionKeepsRouteSelection() throws Exception {
		LatLon start = new LatLon(51.9998, 13.0);
		LatLon end = new LatLon(52.0002, 13.0);
		for (int direction = -1; direction <= 1; direction++) {
			assertCrossing101Route(RouteTestSupport.route(MAP, "bicycle", start, end, conflictParams(), direction));
		}
	}

	@Test
	public void testTrafficSignalCrossingStaysOnApproachWay() throws Exception {
		LatLon start = new LatLon(52.0098, 13.0);
		LatLon end = new LatLon(52.0102, 13.0);
		RouteTestSupport.RouteResult route = RouteTestSupport.route(MAP, "bicycle", start, end, conflictParams());
		RouteTestSupport.assertIncludesWay(route, 104L);
		RouteTestSupport.assertIncludesPoint(route, 104L, 1);
		RouteTestSupport.assertExcludesWay(route, 105L);
	}

	@Test
	public void testTJunctionRouteUsesBothLegs() throws Exception {
		LatLon start = new LatLon(52.0198, 13.0);
		LatLon end = new LatLon(52.02, 12.9998);
		RouteTestSupport.RouteResult route = RouteTestSupport.route(MAP, "bicycle", start, end, conflictParams());
		RouteTestSupport.assertIncludesWay(route, 106L);
		RouteTestSupport.assertIncludesWay(route, 107L);
		RouteTestSupport.assertIncludesPoint(route, 106L, 1);
		RouteTestSupport.assertIncludesPoint(route, 107L, 1);
	}

	@Test
	public void testCrossingFootwayStaysOnRoad() throws Exception {
		LatLon start = new LatLon(52.0298, 13.0);
		LatLon end = new LatLon(52.0302, 13.0);
		RouteTestSupport.RouteResult route = RouteTestSupport.route(MAP, "bicycle", start, end, conflictParams());
		RouteTestSupport.assertIncludesWay(route, 108L);
		RouteTestSupport.assertIncludesPoint(route, 108L, 1);
		RouteTestSupport.assertExcludesWay(route, 109L);
	}

	@Test
	public void testWayTransitionUsesBothWays() throws Exception {
		LatLon start = new LatLon(52.04, 12.9998);
		LatLon end = new LatLon(52.04, 13.0002);
		RouteTestSupport.RouteResult route = RouteTestSupport.route(MAP, "bicycle", start, end, conflictParams());
		RouteTestSupport.assertIncludesWay(route, 110L);
		RouteTestSupport.assertIncludesWay(route, 111L);
		RouteTestSupport.assertIncludesPoint(route, 110L, 1);
		RouteTestSupport.assertIncludesPoint(route, 111L, 0);
	}

	@Test
	public void testShapePointWayStaysOnWay() throws Exception {
		LatLon start = new LatLon(52.05, 12.9997);
		LatLon end = new LatLon(52.05, 13.0003);
		RouteTestSupport.RouteResult route = RouteTestSupport.route(MAP, "bicycle", start, end, conflictParams());
		RouteTestSupport.assertIncludesWay(route, 112L);
		RouteTestSupport.assertIncludesPoint(route, 112L, 1);
		RouteTestSupport.assertIncludesPoint(route, 112L, 2);
		RouteTestSupport.assertIncludesPoint(route, 112L, 3);
	}

	@Test
	public void testHHFallbackKeepsRouteSelection() throws Exception {
		LatLon start = new LatLon(51.9998, 13.0);
		LatLon end = new LatLon(52.0002, 13.0);
		assertCrossing101Route(RouteTestSupport.route(MAP, "bicycle", start, end, conflictParams(), true));
	}
}
