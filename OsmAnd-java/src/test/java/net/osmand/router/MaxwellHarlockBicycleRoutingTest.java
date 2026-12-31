package net.osmand.router;

import java.util.Locale;

import org.junit.Test;

import net.osmand.data.LatLon;

public class MaxwellHarlockBicycleRoutingTest {

	private static final double INCLUDED_RADIUS_METERS = 20.0;
	private static final double EXCLUDED_RADIUS_METERS = 20.0;

	private static final LatLon START = new LatLon(43.75539556, -79.44630885);
	private static final LatLon DESTINATION = new LatLon(43.75254604, -79.44514178);
	private static final LatLon INCLUDED_INTERSECTION = new LatLon(43.75451593, -79.44334565);
	private static final LatLon EXCLUDED_CROSSING = new LatLon(43.75401409, -79.44576788);

	@Test
	public void testRouteIncludesBryantIntersectionAndExcludesHarlockCrossing() throws Exception {
		assertRoute(START, DESTINATION);
	}

	@Test
	public void testReverseRouteIncludesBryantIntersectionAndExcludesHarlockCrossing() throws Exception {
		assertRoute(DESTINATION, START);
	}

	private void assertRoute(LatLon start, LatLon destination) throws Exception {
		RouteTestSupport.RouteResult route = RouteTestSupport.route(
				RouteTestSupport.torontoRoadMap(), "bicycle", start, destination,
				RouteTestSupport.params());
		String context = String.format(Locale.US, "start %s -> destination %s (ways=%s)",
				start, destination, route.ways);

		RouteTestSupport.assertIncludesLocation(route, INCLUDED_INTERSECTION, INCLUDED_RADIUS_METERS, context);
		RouteTestSupport.assertExcludesLocation(route, EXCLUDED_CROSSING, EXCLUDED_RADIUS_METERS, context);
	}
}
