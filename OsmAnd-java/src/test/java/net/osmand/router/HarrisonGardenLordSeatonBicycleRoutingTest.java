package net.osmand.router;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.junit.runners.Parameterized;

import net.osmand.data.LatLon;

@RunWith(Parameterized.class)
public class HarrisonGardenLordSeatonBicycleRoutingTest {

	private static final double INCLUDED_RADIUS_METERS = 3.0;

	private static final LatLon HARRISON_GARDEN = new LatLon(43.75637728, -79.40711114);
	private static final LatLon LORD_SEATON = new LatLon(43.75302845, -79.40284842);
	private static final LatLon INCLUDED_POINT_1 = new LatLon(43.75590235, -79.40799502);
	private static final LatLon INCLUDED_POINT_2 = new LatLon(43.75316926, -79.40626646);

	private final LatLon start;
	private final LatLon destination;

	public HarrisonGardenLordSeatonBicycleRoutingTest(LatLon start, LatLon destination) {
		this.start = start;
		this.destination = destination;
	}

	@Parameterized.Parameters(name = "start {0} -> destination {1}")
	public static Iterable<Object[]> data() {
		List<Object[]> cases = new ArrayList<>();
		cases.add(new Object[] { HARRISON_GARDEN, LORD_SEATON });
		cases.add(new Object[] { LORD_SEATON, HARRISON_GARDEN });
		return cases;
	}

	@Test
	public void testRouteIncludesSlipLaneCrossingsInBothDirections() throws Exception {
		RouteTestSupport.RouteResult route = RouteTestSupport.route(
				RouteTestSupport.torontoRoadMap(), "bicycle", start, destination,
				RouteTestSupport.params());
		String context = String.format(Locale.US, "start %s -> destination %s (ways=%s)",
				start, destination, route.ways);

		RouteTestSupport.assertIncludesLocation(route, INCLUDED_POINT_1, INCLUDED_RADIUS_METERS, context);
		RouteTestSupport.assertIncludesLocation(route, INCLUDED_POINT_2, INCLUDED_RADIUS_METERS, context);
	}
}
