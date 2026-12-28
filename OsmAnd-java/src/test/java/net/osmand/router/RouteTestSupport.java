package net.osmand.router;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.io.File;
import java.io.RandomAccessFile;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import net.osmand.binary.BinaryMapIndexReader;
import net.osmand.binary.ObfConstants;
import net.osmand.data.LatLon;
import net.osmand.router.RoutingConfiguration.RoutingMemoryLimits;

final class RouteTestSupport {

	static final class RouteResult {
		final Set<Long> ways = new LinkedHashSet<>();
		final Set<String> points = new LinkedHashSet<>();
	}

	private static final RoutingMemoryLimits MEMORY_LIMITS = new RoutingMemoryLimits(64, 64);

	private RouteTestSupport() {
	}

	static Map<String, String> params(String... keyValues) {
		Map<String, String> params = new HashMap<>();
		for (int i = 0; i + 1 < keyValues.length; i += 2) {
			params.put(keyValues[i], keyValues[i + 1]);
		}
		return params;
	}

	static RouteResult route(String map, String profile, LatLon start, LatLon end,
			Map<String, String> params) throws Exception {
		return route(map, profile, start, end, Collections.emptyList(), params, 0, false);
	}

	static RouteResult route(String map, String profile, LatLon start, LatLon end,
			List<LatLon> intermediates, Map<String, String> params) throws Exception {
		return route(map, profile, start, end, intermediates, params, 0, false);
	}

	static RouteResult route(String map, String profile, LatLon start, LatLon end,
			Map<String, String> params, int planRoadDirection) throws Exception {
		return route(map, profile, start, end, Collections.emptyList(), params, planRoadDirection, false);
	}

	static RouteResult route(String map, String profile, LatLon start, LatLon end,
			Map<String, String> params, boolean hhOnly) throws Exception {
		return route(map, profile, start, end, Collections.emptyList(), params, 0, hhOnly);
	}

	static RouteResult route(String map, String profile, LatLon start, LatLon end,
			List<LatLon> intermediates, Map<String, String> params, int planRoadDirection,
			boolean hhOnly) throws Exception {
		File mapFile = new File(map);
		RandomAccessFile raf = new RandomAccessFile(mapFile, "r");
		try {
			BinaryMapIndexReader[] maps = new BinaryMapIndexReader[] {
					new BinaryMapIndexReader(raf, mapFile)
			};
			RoutingConfiguration config = RoutingConfiguration.getDefault().build(profile, MEMORY_LIMITS, params);
			config.planRoadDirection = planRoadDirection;
			RoutePlannerFrontEnd fe = new RoutePlannerFrontEnd();
			fe.CALCULATE_MISSING_MAPS = false;
			if (hhOnly) {
				fe.setDefaultHHRoutingConfig();
				fe.setUseOnlyHHRouting(true);
			}
			RoutingContext ctx = fe.buildRoutingContext(config, null, maps,
					RoutePlannerFrontEnd.RouteCalculationMode.NORMAL);
			ctx.leftSideNavigation = false;
			List<RouteSegmentResult> segments = fe.searchRoute(ctx, start, end, intermediates).detailed;
			RouteResult result = new RouteResult();
			for (RouteSegmentResult seg : segments) {
				long id = ObfConstants.getOsmObjectId(seg.getObject());
				result.ways.add(id);
				int from = Math.min(seg.getStartPointIndex(), seg.getEndPointIndex());
				int to = Math.max(seg.getStartPointIndex(), seg.getEndPointIndex());
				for (int point = from; point <= to; point++) {
					result.points.add(id + ":" + point);
				}
			}
			return result;
		} finally {
			raf.close();
		}
	}

	static void assertIncludesWay(RouteResult result, long way) {
		assertTrue("Expected route to include way " + way + " but got ways " + result.ways,
				result.ways.contains(way));
	}

	static void assertExcludesWay(RouteResult result, long way) {
		assertFalse("Expected route to exclude way " + way + " but got ways " + result.ways,
				result.ways.contains(way));
	}

	static void assertIncludesPoint(RouteResult result, long way, int point) {
		String key = way + ":" + point;
		assertTrue("Expected route to include point " + key + " but got points " + result.points,
				result.points.contains(key));
	}

	static void assertExcludesPoint(RouteResult result, long way, int point) {
		String key = way + ":" + point;
		assertFalse("Expected route to exclude point " + key + " but got points " + result.points,
				result.points.contains(key));
	}

	static void assertSameRoute(RouteResult expected, RouteResult actual) {
		assertTrue("Expected same included ways " + expected.ways + " but got " + actual.ways,
				expected.ways.equals(actual.ways));
		assertTrue("Expected same included points " + expected.points + " but got " + actual.points,
				expected.points.equals(actual.points));
	}
}
