package net.osmand.router;

import static org.junit.Assert.assertTrue;

import java.util.Locale;

import org.junit.Test;

import net.osmand.data.LatLon;

public class EastDonParklandBicycleRoutingTest {

	private static final double RADIUS_METERS = 5.0;

	private static final LatLon START = new LatLon(43.79634920, -79.38124364);
	private static final LatLon DESTINATION = new LatLon(43.80545535, -79.37383600);
	private static final LatLon INCLUDED_POINT_1 = new LatLon(43.80146002, -79.37638829);
	private static final LatLon INCLUDED_POINT_2 = new LatLon(43.79896464, -79.38072946);
	private static final LatLon EXCLUDED_POINT_1 = new LatLon(43.79861901, -79.38248019);
	private static final LatLon EXCLUDED_POINT_2 = new LatLon(43.80187524, -79.37708139);

	@Test
	public void testRouteFollowsPavedMultiusePathwayAndAvoidsUnpavedPath() throws Exception {
		RouteTestSupport.RouteResult route = RouteTestSupport.route(
				RouteTestSupport.torontoRoadMap(), "bicycle", START, DESTINATION,
				RouteTestSupport.params(GeneralRouter.USE_HEIGHT_OBSTACLES, "true"));
		String context = String.format(Locale.US, "start %s -> destination %s (ways=%s)",
				START, DESTINATION, route.ways);

		assertTrue(context + " has no elevation data", route.hasElevation);

		RouteTestSupport.assertIncludesLocation(route, INCLUDED_POINT_1, RADIUS_METERS, context);
		RouteTestSupport.assertIncludesLocation(route, INCLUDED_POINT_2, RADIUS_METERS, context);
		RouteTestSupport.assertExcludesLocation(route, EXCLUDED_POINT_1, RADIUS_METERS, context);
		RouteTestSupport.assertExcludesLocation(route, EXCLUDED_POINT_2, RADIUS_METERS, context);
	}
}
