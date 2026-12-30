package net.osmand.router;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.RandomAccessFile;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Duration;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

import net.osmand.binary.BinaryMapIndexReader;
import net.osmand.binary.ObfConstants;
import net.osmand.binary.RouteDataObject;
import net.osmand.data.LatLon;
import net.osmand.router.RoutingConfiguration.RoutingMemoryLimits;
import net.osmand.util.MapUtils;

final class RouteTestSupport {

	static final class RouteResult {
		final Set<Long> ways = new LinkedHashSet<>();
		final Set<String> points = new LinkedHashSet<>();
		final List<LatLon> geometry = new ArrayList<>();
		boolean hasElevation;
	}

	private static final RoutingMemoryLimits MEMORY_LIMITS = new RoutingMemoryLimits(64, 64);
	private static final String TORONTO_ROAD_MAP_NAME = "Canada_ontario_toronto_northamerica_2.road.obf";
	private static final String TORONTO_ROAD_MAP_URL = "https://download.osmand.net/download.php?road=yes&file=Canada_ontario_toronto_northamerica_2.road.obf.zip";
	private static final String MAPS_DIR = System.getProperty("osmand.maps.dir",
			System.getProperty("user.home") + "/osmand/maps");

	private RouteTestSupport() {
	}

	static File torontoRoadMap() throws IOException {
		File dir = new File(MAPS_DIR);
		File mapFile = new File(dir, TORONTO_ROAD_MAP_NAME);
		File cacheMarker = new File(dir, TORONTO_ROAD_MAP_NAME + ".cache");
		synchronized (RouteTestSupport.class) {
			boolean hasMap = mapFile.isFile() && mapFile.length() > 0;
			if (hasMap && isCacheFresh(readCacheTimestamp(cacheMarker))) {
				return mapFile;
			}
			try {
				downloadTorontoRoadMap(dir, mapFile, cacheMarker);
				return mapFile;
			} catch (IOException e) {
				if (hasMap) {
					System.err.println("Warning: failed to refresh cached Toronto road map from "
							+ TORONTO_ROAD_MAP_URL + "; using " + mapFile.getAbsolutePath());
					return mapFile;
				}
				throw new IOException("Unable to download Toronto road map from " + TORONTO_ROAD_MAP_URL
						+ " to " + mapFile.getAbsolutePath(), e);
			}
		}
	}

	private static long readCacheTimestamp(File marker) {
		if (!marker.isFile()) {
			return 0L;
		}
		try {
			return Long.parseLong(Files.readString(marker.toPath()).trim());
		} catch (IOException | NumberFormatException e) {
			return 0L;
		}
	}

	private static boolean isCacheFresh(long timestamp) {
		if (timestamp <= 0L) {
			return false;
		}
		long cutoff = LocalDate.now().minusMonths(12).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli();
		return timestamp >= cutoff;
	}

	private static void downloadTorontoRoadMap(File dir, File mapFile, File cacheMarker) throws IOException {
		if (!dir.isDirectory() && !dir.mkdirs()) {
			throw new IOException("Cannot create map directory " + dir.getAbsolutePath());
		}
		Path tmpZip = Files.createTempFile(dir.toPath(), "toronto-road-", ".zip");
		Path tmpObf = Files.createTempFile(dir.toPath(), "toronto-road-", ".obf");
		try {
			HttpClient client = HttpClient.newBuilder()
					.followRedirects(HttpClient.Redirect.NORMAL)
					.connectTimeout(Duration.ofSeconds(30))
					.build();
			HttpRequest request = HttpRequest.newBuilder(URI.create(TORONTO_ROAD_MAP_URL))
					.timeout(Duration.ofMinutes(10))
					.header("User-Agent", "OsmAnd routing tests")
					.GET()
					.build();
			HttpResponse<Path> response;
			try {
				response = client.send(request, HttpResponse.BodyHandlers.ofFile(tmpZip));
			} catch (InterruptedException e) {
				Thread.currentThread().interrupt();
				throw new IOException("Interrupted while downloading " + TORONTO_ROAD_MAP_URL, e);
			}
			if (response.statusCode() < 200 || response.statusCode() >= 300) {
				throw new IOException("HTTP " + response.statusCode() + " downloading " + TORONTO_ROAD_MAP_URL);
			}
			unzipTorontoRoadMap(tmpZip, tmpObf);
			if (Files.size(tmpObf) == 0) {
				throw new IOException("Downloaded Toronto road map is empty");
			}
			try {
				Files.move(tmpObf, mapFile.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
			} catch (AtomicMoveNotSupportedException e) {
				Files.move(tmpObf, mapFile.toPath(), StandardCopyOption.REPLACE_EXISTING);
			}
			Files.writeString(cacheMarker.toPath(), Long.toString(System.currentTimeMillis()));
		} finally {
			Files.deleteIfExists(tmpZip);
			Files.deleteIfExists(tmpObf);
		}
	}

	private static void unzipTorontoRoadMap(Path zipPath, Path target) throws IOException {
		try (InputStream in = Files.newInputStream(zipPath); ZipInputStream zip = new ZipInputStream(in)) {
			ZipEntry entry;
			while ((entry = zip.getNextEntry()) != null) {
				if (!entry.isDirectory() && entry.getName().endsWith(TORONTO_ROAD_MAP_NAME)) {
					Files.copy(zip, target, StandardCopyOption.REPLACE_EXISTING);
					return;
				}
			}
		}
		throw new IOException("Archive " + zipPath + " does not contain " + TORONTO_ROAD_MAP_NAME);
	}

	static Map<String, String> params(String... keyValues) {
		Map<String, String> params = new HashMap<>();
		for (int i = 0; i + 1 < keyValues.length; i += 2) {
			params.put(keyValues[i], keyValues[i + 1]);
		}
		return params;
	}

	static RouteResult route(File map, String profile, LatLon start, LatLon end,
			Map<String, String> params) throws Exception {
		return route(map.getPath(), profile, start, end, params);
	}

	static RouteResult route(File map, String profile, LatLon start, LatLon end,
			List<LatLon> intermediates, Map<String, String> params) throws Exception {
		return route(map.getPath(), profile, start, end, intermediates, params);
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
				RouteDataObject road = seg.getObject();
				long id = ObfConstants.getOsmObjectId(road);
				result.ways.add(id);
				if (road.calculateHeightArray().length > 0) {
					result.hasElevation = true;
				}
				int from = Math.min(seg.getStartPointIndex(), seg.getEndPointIndex());
				int to = Math.max(seg.getStartPointIndex(), seg.getEndPointIndex());
				for (int point = from; point <= to; point++) {
					result.points.add(id + ":" + point);
				}
				int point = seg.getStartPointIndex();
				int endPoint = seg.getEndPointIndex();
				int step = point <= endPoint ? 1 : -1;
				while (true) {
					result.geometry.add(new LatLon(MapUtils.get31LatitudeY(road.getPoint31YTile(point)),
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

	static double distanceToPolyline(LatLon target, List<LatLon> points) {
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

	static void assertIncludesLocation(RouteResult result, LatLon target, double maxMeters, String context) {
		double distance = distanceToPolyline(target, result.geometry);
		assertTrue(String.format(Locale.US, "%s must include location %s: distance %.1f m exceeds %.1f m",
				context, target, distance, maxMeters), distance <= maxMeters);
	}

	static void assertExcludesLocation(RouteResult result, LatLon target, double minMeters, String context) {
		double distance = distanceToPolyline(target, result.geometry);
		assertTrue(String.format(Locale.US, "%s must exclude location %s: distance %.1f m is within %.1f m",
				context, target, distance, minMeters), distance > minMeters);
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
