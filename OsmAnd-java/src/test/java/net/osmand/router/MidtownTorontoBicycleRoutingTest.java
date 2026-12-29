package net.osmand.router;

import static org.junit.Assert.assertTrue;

import java.io.File;
import java.io.RandomAccessFile;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.junit.runners.Parameterized;

import net.osmand.binary.BinaryMapIndexReader;
import net.osmand.binary.ObfConstants;
import net.osmand.binary.RouteDataObject;
import net.osmand.data.LatLon;
import net.osmand.router.RoutingConfiguration.RoutingMemoryLimits;
import net.osmand.util.MapUtils;

@RunWith(Parameterized.class)
public class MidtownTorontoBicycleRoutingTest {

	private static final String MAP = "src/test/resources/routing/midtown_toronto_bicycle_test.obf";
	private static final RoutingMemoryLimits MEMORY_LIMITS = new RoutingMemoryLimits(64, 64);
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

	private static class RouteResult {
		final List<LatLon> points = new ArrayList<>();
		final List<Long> ways = new ArrayList<>();
		boolean hasElevation;
	}

	private RouteResult route(LatLon start, LatLon end) throws Exception {
		File mapFile = new File(MAP);
		RandomAccessFile raf = new RandomAccessFile(mapFile, "r");
		try {
			BinaryMapIndexReader[] maps = new BinaryMapIndexReader[] {
					new BinaryMapIndexReader(raf, mapFile)
			};
			Map<String, String> params = new HashMap<>();
			params.put(GeneralRouter.USE_HEIGHT_OBSTACLES, "true");
			RoutingConfiguration config = RoutingConfiguration.getDefault().build("bicycle", MEMORY_LIMITS, params);
			RoutePlannerFrontEnd fe = new RoutePlannerFrontEnd();
			fe.CALCULATE_MISSING_MAPS = false;
			RoutingContext ctx = fe.buildRoutingContext(config, null, maps,
					RoutePlannerFrontEnd.RouteCalculationMode.NORMAL);
			ctx.leftSideNavigation = false;
			List<RouteSegmentResult> segments = fe.searchRoute(ctx, start, end, Collections.emptyList()).detailed;
			RouteResult result = new RouteResult();
			for (RouteSegmentResult seg : segments) {
				RouteDataObject road = seg.getObject();
				result.ways.add(ObfConstants.getOsmObjectId(road));
				if (road.calculateHeightArray().length > 0) {
					result.hasElevation = true;
				}
				int point = seg.getStartPointIndex();
				int endPoint = seg.getEndPointIndex();
				int step = point <= endPoint ? 1 : -1;
				while (true) {
					result.points.add(new LatLon(MapUtils.get31LatitudeY(road.getPoint31YTile(point)),
							MapUtils.get31LongitudeX(road.getPoint31XTile(point))));
					if (point == endPoint) {
						break;
					}
					point += step;
				}
			}
			return result;
		} finally {
			raf.close();
		}
	}

	private static double distanceToPolyline(LatLon target, List<LatLon> points) {
		double min = Double.MAX_VALUE;
		if (points.size() == 1) {
			return MapUtils.getDistance(target, points.get(0));
		}
		for (int i = 1; i < points.size(); i++) {
			LatLon from = points.get(i - 1);
			LatLon to = points.get(i);
			double distance = MapUtils.getOrthogonalDistance(target.getLatitude(), target.getLongitude(),
					from.getLatitude(), from.getLongitude(), to.getLatitude(), to.getLongitude());
			min = Math.min(min, distance);
		}
		return min;
	}

	@Test
	public void testRouteIncludesIntersectionAndExcludesNodes() throws Exception {
		LatLon start = STARTS[startIndex];
		LatLon end = DESTINATIONS[destinationIndex];
		RouteResult route = route(start, end);
		String context = String.format(Locale.US, "start %s -> destination %s (ways=%s)", start, end, route.ways);

		assertTrue(context + " has no elevation data", route.hasElevation);

		double includedDistance = distanceToPolyline(INCLUDED_INTERSECTION, route.points);
		assertTrue(String.format(Locale.US, "%s must include intersection %s: distance %.1f m exceeds %.1f m",
				context, INCLUDED_INTERSECTION, includedDistance, TOLERANCE_METERS),
				includedDistance <= TOLERANCE_METERS);

		for (LatLon excluded : EXCLUDED_NODES) {
			double excludedDistance = distanceToPolyline(excluded, route.points);
			assertTrue(String.format(Locale.US, "%s must exclude node %s: distance %.1f m is within %.1f m",
					context, excluded, excludedDistance, EXCLUDED_TOLERANCE_METERS),
					excludedDistance > EXCLUDED_TOLERANCE_METERS);
		}
	}
}
