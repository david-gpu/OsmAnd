package net.osmand.router;

import java.util.Locale;

import org.junit.Test;

import net.osmand.data.LatLon;

public class BrookviewFairholmeBicycleRoutingTest {

	private static final double INCLUDED_RADIUS_METERS = 10.0;
	private static final double EXCLUDED_RADIUS_METERS = 3.0;

	private static final LatLon START = new LatLon(43.71866577, -79.43529586);
	private static final LatLon DESTINATION = new LatLon(43.71619820, -79.43788794);
	private static final LatLon INCLUDED_1 = new LatLon(43.71697012, -79.43635935);
	private static final LatLon INCLUDED_2 = new LatLon(43.71757314, -79.43511482);
	private static final LatLon EXCLUDED_1 = new LatLon(43.71808741, -79.43494413);
	private static final LatLon EXCLUDED_2 = new LatLon(43.71733555, -79.43462461);
	private static final LatLon EXCLUDED_3 = new LatLon(43.71657617, -79.43793781);

	@Test
	public void testRouteIncludesFairholmeCrossingsAndExcludesBrookviewCrossings() throws Exception {
		RouteTestSupport.RouteResult route = RouteTestSupport.route(
				RouteTestSupport.torontoRoadMap(), "bicycle", START, DESTINATION,
				RouteTestSupport.params());
		String context = String.format(Locale.US, "start %s -> destination %s (ways=%s)",
				START, DESTINATION, route.ways);

		RouteTestSupport.assertIncludesLocation(route, INCLUDED_1, INCLUDED_RADIUS_METERS, context);
		RouteTestSupport.assertIncludesLocation(route, INCLUDED_2, INCLUDED_RADIUS_METERS, context);
		RouteTestSupport.assertExcludesLocation(route, EXCLUDED_1, EXCLUDED_RADIUS_METERS, context);
		RouteTestSupport.assertExcludesLocation(route, EXCLUDED_2, EXCLUDED_RADIUS_METERS, context);
		RouteTestSupport.assertExcludesLocation(route, EXCLUDED_3, EXCLUDED_RADIUS_METERS, context);
	}
}
