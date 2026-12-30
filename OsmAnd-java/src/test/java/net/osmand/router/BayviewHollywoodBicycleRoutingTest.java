package net.osmand.router;

import static org.junit.Assert.assertTrue;

import java.util.Locale;

import org.junit.Test;

import net.osmand.data.LatLon;

public class BayviewHollywoodBicycleRoutingTest {

	private static final double INCLUDED_RADIUS_METERS = 20.0;
	private static final double EXCLUDED_RADIUS_METERS = 10.0;

	private static final LatLon START = new LatLon(43.77060415, -79.38975355);
	private static final LatLon DESTINATION = new LatLon(43.77110072, -79.38808071);
	private static final LatLon INCLUDED_CROSSING = new LatLon(43.77431820, -79.38976310);
	private static final LatLon EXCLUDED_CROSSING = new LatLon(43.77076949, -79.38897632);

	@Test
	public void testRouteIncludesEmpressIntersectionAndExcludesHollywoodCrossing() throws Exception {
		RouteTestSupport.RouteResult route = RouteTestSupport.route(
				RouteTestSupport.torontoRoadMap(), "bicycle", START, DESTINATION,
				RouteTestSupport.params(GeneralRouter.USE_HEIGHT_OBSTACLES, "true"));
		String context = String.format(Locale.US, "start %s -> destination %s (ways=%s)",
				START, DESTINATION, route.ways);

		assertTrue(context + " has no elevation data", route.hasElevation);

		RouteTestSupport.assertIncludesLocation(route, INCLUDED_CROSSING, INCLUDED_RADIUS_METERS, context);
		RouteTestSupport.assertExcludesLocation(route, EXCLUDED_CROSSING, EXCLUDED_RADIUS_METERS, context);
	}
}
