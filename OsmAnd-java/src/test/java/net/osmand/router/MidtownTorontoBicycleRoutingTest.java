package net.osmand.router;

import static org.junit.Assert.assertTrue;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.junit.runners.Parameterized;

import net.osmand.data.LatLon;

@RunWith(Parameterized.class)
public class MidtownTorontoBicycleRoutingTest {

	private static final String MAP = "src/test/resources/routing/midtown_toronto_bicycle_test.obf";
	private static final double TOLERANCE_METERS = 10.0;
	private static final double EXCLUDED_TOLERANCE_METERS = 20.0;

	private static final LatLon[] STARTS = {
			new LatLon(43.78586869, -79.40101252),
			new LatLon(43.78500800, -79.40069648)
	};

	private static final LatLon[] DESTINATIONS = {
			new LatLon(43.78959335, -79.39496200),
			new LatLon(43.78875598, -79.39351209)
	};

	private static final LatLon INCLUDED_INTERSECTION = new LatLon(43.78915287, -79.39697269);

	private static final LatLon[] EXCLUDED_NODES = {
			new LatLon(43.78712082, -79.39788326),
			new LatLon(43.78717699, -79.39749690),
			new LatLon(43.78824335, -79.39548420),
			new LatLon(43.78804826, -79.39701354)
	};

	private final int startIndex;
	private final int destinationIndex;

	public MidtownTorontoBicycleRoutingTest(int startIndex, int destinationIndex) {
		this.startIndex = startIndex;
		this.destinationIndex = destinationIndex;
	}

	@Parameterized.Parameters(name = "start {0} -> destination {1}")
	public static Iterable<Object[]> data() {
		List<Object[]> cases = new ArrayList<>();
		for (int start = 0; start < STARTS.length; start++) {
			for (int destination = 0; destination < DESTINATIONS.length; destination++) {
				cases.add(new Object[] { start, destination });
			}
		}
		return cases;
	}

	@Test
	public void testRouteIncludesIntersectionAndExcludesNodes() throws Exception {
		LatLon start = STARTS[startIndex];
		LatLon end = DESTINATIONS[destinationIndex];
		RouteTestSupport.RouteResult route = RouteTestSupport.route(
				MAP, "bicycle", start, end,
				RouteTestSupport.params(GeneralRouter.USE_HEIGHT_OBSTACLES, "true"));
		String context = String.format(Locale.US, "start %s -> destination %s (ways=%s)", start, end, route.ways);

		assertTrue(context + " has no elevation data", route.hasElevation);

		RouteTestSupport.assertIncludesLocation(route, INCLUDED_INTERSECTION, TOLERANCE_METERS, context);

		for (LatLon excluded : EXCLUDED_NODES) {
			RouteTestSupport.assertExcludesLocation(route, excluded, EXCLUDED_TOLERANCE_METERS, context);
		}
	}
}
