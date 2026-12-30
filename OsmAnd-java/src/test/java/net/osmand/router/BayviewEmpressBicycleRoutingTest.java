package net.osmand.router;

import java.util.Locale;

import org.junit.Test;

import net.osmand.data.LatLon;

public class BayviewEmpressBicycleRoutingTest {

	private static final double INCLUDED_RADIUS_METERS = 3.0;
	private static final double EXCLUDED_RADIUS_METERS = 20.0;

	private static final LatLon START = new LatLon(43.77444110, -79.39368736);
	private static final LatLon DESTINATION = new LatLon(43.77537037, -79.38797306);
	private static final LatLon INCLUDED_INTERSECTION = new LatLon(43.77431820, -79.38976310);
	private static final LatLon EXCLUDED_CROSSING = new LatLon(43.77525390, -79.38997780);

	@Test
	public void testRouteIncludesSignalizedIntersectionAndExcludesUncontrolledCrossing() throws Exception {
		RouteTestSupport.RouteResult route = RouteTestSupport.route(
				RouteTestSupport.torontoRoadMap(), "bicycle", START, DESTINATION,
				RouteTestSupport.params());
		String context = String.format(Locale.US, "start %s -> destination %s (ways=%s)",
				START, DESTINATION, route.ways);

		RouteTestSupport.assertIncludesLocation(route, INCLUDED_INTERSECTION, INCLUDED_RADIUS_METERS, context);
		RouteTestSupport.assertExcludesLocation(route, EXCLUDED_CROSSING, EXCLUDED_RADIUS_METERS, context);
	}
}
