package net.osmand.router;

import static org.junit.Assert.assertTrue;

import java.util.Locale;

import org.junit.Test;

import net.osmand.data.LatLon;

public class AvenueRoadDunblaineBicycleRoutingTest {

	private static final double INCLUDED_RADIUS_METERS = 3.0;
	private static final double EXCLUDED_RADIUS_METERS = 20.0;

	private static final LatLon START = new LatLon(43.734873, -79.420638);
	private static final LatLon DESTINATION = new LatLon(43.735209, -79.419087);
	private static final LatLon INCLUDED_INTERSECTION = new LatLon(43.7359189, -79.4200878);
	private static final LatLon EXCLUDED_CROSSING = new LatLon(43.7350242, -79.4198969);

	@Test
	public void testRouteIncludesSignalizedIntersectionAndExcludesUncontrolledCrossing() throws Exception {
		RouteTestSupport.RouteResult route = RouteTestSupport.route(
				RouteTestSupport.torontoRoadMap(), "bicycle", START, DESTINATION,
				RouteTestSupport.params(GeneralRouter.USE_HEIGHT_OBSTACLES, "true"));
		String context = String.format(Locale.US, "start %s -> destination %s (ways=%s)",
				START, DESTINATION, route.ways);

		assertTrue(context + " has no elevation data", route.hasElevation);

		RouteTestSupport.assertIncludesLocation(route, INCLUDED_INTERSECTION, INCLUDED_RADIUS_METERS, context);
		RouteTestSupport.assertExcludesLocation(route, EXCLUDED_CROSSING, EXCLUDED_RADIUS_METERS, context);
	}
}
