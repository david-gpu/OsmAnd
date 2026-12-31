package net.osmand.router;

import java.util.Locale;

import org.junit.Test;

import net.osmand.data.LatLon;

public class LeslieSteelesBicycleRoutingTest {

	private static final double INCLUDED_RADIUS_METERS = 2.0;
	private static final double EXCLUDED_RADIUS_METERS = 10.0;

	private static final LatLon START = new LatLon(43.80607237, -79.37281179);
	private static final LatLon DESTINATION = new LatLon(43.80894678, -79.37290054);
	private static final LatLon EXCLUDED_JUNCTION = new LatLon(43.80807358, -79.37238457);
	private static final LatLon INCLUDED_CROSSING = new LatLon(43.80844357, -79.37242363);
	private static final LatLon INCLUDED_LANDING = new LatLon(43.80867407, -79.37252428);

	@Test
	public void testRouteIncludesSignalizedCrossingsAndExcludesLeslieJunction() throws Exception {
		RouteTestSupport.RouteResult route = RouteTestSupport.route(
				RouteTestSupport.torontoRoadMap(), "bicycle", START, DESTINATION,
				RouteTestSupport.params());
		String context = String.format(Locale.US, "start %s -> destination %s (ways=%s)",
				START, DESTINATION, route.ways);

		RouteTestSupport.assertIncludesLocation(route, INCLUDED_CROSSING, INCLUDED_RADIUS_METERS, context);
		RouteTestSupport.assertIncludesLocation(route, INCLUDED_LANDING, INCLUDED_RADIUS_METERS, context);
		RouteTestSupport.assertExcludesLocation(route, EXCLUDED_JUNCTION, EXCLUDED_RADIUS_METERS, context);
	}
}
