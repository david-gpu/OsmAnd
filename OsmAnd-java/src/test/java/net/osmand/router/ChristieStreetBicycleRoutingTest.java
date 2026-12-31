package net.osmand.router;

import java.util.Locale;

import org.junit.Test;

import net.osmand.data.LatLon;

public class ChristieStreetBicycleRoutingTest {

	private static final double RADIUS_METERS = 3.0;

	private static final LatLon START = new LatLon(43.68636106, -79.42355442);
	private static final LatLon DESTINATION = new LatLon(43.68014849, -79.42264922);
	private static final LatLon[] INCLUDED = {
			new LatLon(43.68592970, -79.42338727),
			new LatLon(43.68416884, -79.42267508),
			new LatLon(43.68199661, -79.42354452)
	};
	private static final LatLon[] EXCLUDED = {
			new LatLon(43.68591497, -79.42346631),
			new LatLon(43.68595091, -79.42329971),
			new LatLon(43.68412095, -79.42265132),
			new LatLon(43.68418866, -79.42259299),
			new LatLon(43.68204165, -79.42332654),
			new LatLon(43.68048486, -79.42290799)
	};

	@Test
	public void testRouteUsesSafeCrossingsAndAvoidsUnprotectedLeftTurns() throws Exception {
		RouteTestSupport.RouteResult route = RouteTestSupport.route(
				RouteTestSupport.torontoRoadMap(), "bicycle", START, DESTINATION,
				RouteTestSupport.params());
		String context = String.format(Locale.US, "start %s -> destination %s (ways=%s)",
				START, DESTINATION, route.ways);

		for (int i = 0; i < INCLUDED.length; i++) {
			RouteTestSupport.assertIncludesLocation(route, INCLUDED[i], RADIUS_METERS,
					context + " included point " + (i + 1));
		}
		for (int i = 0; i < EXCLUDED.length; i++) {
			RouteTestSupport.assertExcludesLocation(route, EXCLUDED[i], RADIUS_METERS,
					context + " excluded point " + (i + 1));
		}
	}
}
