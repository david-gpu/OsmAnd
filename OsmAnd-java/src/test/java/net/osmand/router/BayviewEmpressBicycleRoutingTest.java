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

import net.osmand.binary.BinaryMapIndexReader;
import net.osmand.binary.ObfConstants;
import net.osmand.binary.RouteDataObject;
import net.osmand.data.LatLon;
import net.osmand.router.RoutingConfiguration.RoutingMemoryLimits;
import net.osmand.util.MapUtils;

public class BayviewEmpressBicycleRoutingTest {

	private static final String MAP = "src/test/resources/routing/bayview_empress_bicycle_test.obf";
	private static final RoutingMemoryLimits MEMORY_LIMITS = new RoutingMemoryLimits(64, 64);
	private static final double INCLUDED_RADIUS_METERS = 3.0;
	private static final double EXCLUDED_RADIUS_METERS = 20.0;

	private static final LatLon START = new LatLon(43.77444110, -79.39368736);
	private static final LatLon DESTINATION = new LatLon(43.77537037, -79.38797306);
	private static final LatLon INCLUDED_INTERSECTION = new LatLon(43.77431820, -79.38976310);
	private static final LatLon EXCLUDED_CROSSING = new LatLon(43.77525390, -79.38997780);

	private static class RouteResult {
		final List<LatLon> points = new ArrayList<>();
		final List<Long> ways = new ArrayList<>();
	}

	private RouteResult route(LatLon start, LatLon end) throws Exception {
		File mapFile = new File(MAP);
		RandomAccessFile raf = new RandomAccessFile(mapFile, "r");
		try {
			BinaryMapIndexReader[] maps = new BinaryMapIndexReader[] {
					new BinaryMapIndexReader(raf, mapFile)
			};
			Map<String, String> params = new HashMap<>();
			params.put(GeneralRouter.LOW_TRAFFIC_STRESS_TOLERANCE, "true");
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
	public void testRouteIncludesSignalizedIntersectionAndExcludesUncontrolledCrossing() throws Exception {
		RouteResult route = route(START, DESTINATION);
		String context = String.format(Locale.US, "start %s -> destination %s (ways=%s)",
				START, DESTINATION, route.ways);

		double includedDistance = distanceToPolyline(INCLUDED_INTERSECTION, route.points);
		assertTrue(String.format(Locale.US, "%s must include intersection %s: distance %.1f m exceeds %.1f m",
				context, INCLUDED_INTERSECTION, includedDistance, INCLUDED_RADIUS_METERS),
				includedDistance <= INCLUDED_RADIUS_METERS);

		double excludedDistance = distanceToPolyline(EXCLUDED_CROSSING, route.points);
		assertTrue(String.format(Locale.US, "%s must exclude crossing %s: distance %.1f m is within %.1f m",
				context, EXCLUDED_CROSSING, excludedDistance, EXCLUDED_RADIUS_METERS),
				excludedDistance > EXCLUDED_RADIUS_METERS);
	}
}
