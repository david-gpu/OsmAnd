package net.osmand.router;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;

import org.junit.Test;

import net.osmand.binary.BinaryMapRouteReaderAdapter.RouteRegion;
import net.osmand.binary.RouteDataObject;

public class JunctionConflictModelTest {

	@Test
	public void testLegExemptionsAndMissingTags() {
		JunctionConflictConfiguration config = new JunctionConflictConfiguration(1, 1,
				new HashSet<>(Arrays.asList("cycleway", "footway")));
		assertFalse(JunctionConflictModel.isMotorRoad(roadWithTags("highway", "cycleway"), config));
		assertFalse(JunctionConflictModel.isMotorRoad(roadWithTags("highway", "footway"), config));
		assertFalse(JunctionConflictModel.isMotorRoad(roadWithTags("highway", "residential", "motor_vehicle", "no"), config));
		assertFalse(JunctionConflictModel.isMotorRoad(roadWithTags("highway", "residential", "access", "no"), config));
		assertTrue(JunctionConflictModel.isMotorRoad(roadWithTags("highway", "residential"), config));
		assertTrue(JunctionConflictModel.isMotorRoad(roadWithTags(), config));
		assertTrue(JunctionConflictModel.isMotorRoad(roadWithTags("highway", "cycleway"),
				new JunctionConflictConfiguration(1, 1, Collections.emptySet())));
	}

	@Test
	public void testDirectionalLaneCountsAndOneway() {
		assertEquals("[2, 2]", Arrays.toString(JunctionConflictModel.getDirectionalLaneCounts(
				roadWithTags("highway", "residential", "lanes", "4"), 0)));
		assertEquals("[2, 1]", Arrays.toString(JunctionConflictModel.getDirectionalLaneCounts(
				roadWithTags("highway", "residential", "lanes", "3"), 0)));
		assertEquals("[2, 0]", Arrays.toString(JunctionConflictModel.getDirectionalLaneCounts(
				roadWithTags("highway", "residential", "lanes", "2", "oneway", "yes"), 1)));
		assertEquals("[0, 2]", Arrays.toString(JunctionConflictModel.getDirectionalLaneCounts(
				roadWithTags("highway", "residential", "lanes", "2", "oneway", "-1"), -1)));
		assertEquals("[3, 1]", Arrays.toString(JunctionConflictModel.getDirectionalLaneCounts(
				roadWithTags("highway", "residential", "lanes", "4", "lanes:forward", "3",
						"lanes:backward", "1"), 0)));
		assertEquals("[1, 1]", Arrays.toString(JunctionConflictModel.getDirectionalLaneCounts(
				roadWithTags("highway", "residential"), 0)));
		assertEquals("[1, 1]", Arrays.toString(JunctionConflictModel.getDirectionalLaneCounts(
				roadWithTags("highway", "residential", "lanes", "1"), 0)));
	}

	@Test
	public void testDirectionalTurnLanesSelection() {
		RouteDataObject road = roadWithTags("highway", "residential",
				"turn:lanes", "through",
				"turn:lanes:forward", "left|through",
				"turn:lanes:backward", "right|through");
		assertEquals("left|through", JunctionConflictModel.getTurnLanesForDirection(road, 0, true));
		assertEquals("right|through", JunctionConflictModel.getTurnLanesForDirection(road, 0, false));
		RouteDataObject onewayRoad = roadWithTags("highway", "residential",
				"turn:lanes", "left|right",
				"turn:lanes:forward", "through|through");
		assertEquals("left|right", JunctionConflictModel.getTurnLanesForDirection(onewayRoad, 1, true));
	}

	@Test
	public void testDirectionSpecificTrafficSignalProtection() {
		RouteRegion region = new RouteRegion();
		int highway = addRule(region, "highway", "traffic_signals");
		int signalForward = addRule(region, "traffic_signals:direction", "forward");
		RouteDataObject road = new RouteDataObject(region);
		road.types = new int[] { addRule(region, "highway", "residential") };
		road.pointTypes = new int[2][];
		road.pointTypes[1] = new int[] { highway, signalForward };
		assertTrue(JunctionConflictModel.isTrafficSignalApplicable(road, 1, true));
		assertFalse(JunctionConflictModel.isTrafficSignalApplicable(road, 1, false));

		RouteDataObject crossedRoadOnly = roadWithTags("highway", "residential");
		crossedRoadOnly.pointTypes = new int[2][];
		assertFalse(JunctionConflictModel.isTrafficSignalApplicable(crossedRoadOnly, 1, true));
		assertNotNull(crossedRoadOnly.region);
	}

	@Test
	public void testProtectedBikeLaneDetection() {
		JunctionConflictConfiguration config = new JunctionConflictConfiguration(1, 1, Collections.emptySet());
		assertTrue(JunctionConflictModel.hasProtectedBikeLane(
				roadWithTags("highway", "tertiary", "cycleway", "track")));
		assertTrue(JunctionConflictModel.hasProtectedBikeLane(
				roadWithTags("highway", "tertiary", "cycleway:right", "opposite_track")));
		assertTrue(JunctionConflictModel.hasProtectedBikeLane(
				roadWithTags("highway", "tertiary", "cycleway:both", "TRACK")));
		assertFalse(JunctionConflictModel.hasProtectedBikeLane(
				roadWithTags("highway", "tertiary", "cycleway", "lane")));
		assertFalse(JunctionConflictModel.hasProtectedBikeLane(
				roadWithTags("highway", "tertiary")));
		assertTrue(JunctionConflictModel.isMotorRoad(
				roadWithTags("highway", "tertiary", "cycleway", "track"), config));
	}

	private static RouteDataObject roadWithTags(String... tags) {
		RouteRegion region = new RouteRegion();
		int[] types = new int[tags.length / 2];
		for (int i = 0; i < types.length; i++) {
			types[i] = addRule(region, tags[i * 2], tags[i * 2 + 1]);
		}
		RouteDataObject road = new RouteDataObject(region);
		road.types = types;
		road.pointsX = new int[] { 0, 1000 };
		road.pointsY = new int[] { 0, 0 };
		return road;
	}

	private static int addRule(RouteRegion region, String tag, String value) {
		int id = region.routeEncodingRules.size();
		region.initRouteEncodingRule(id, tag, value);
		return id;
	}
}
