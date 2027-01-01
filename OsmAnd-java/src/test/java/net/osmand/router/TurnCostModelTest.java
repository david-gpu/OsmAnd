package net.osmand.router;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;

import org.junit.Test;

import net.osmand.binary.BinaryMapRouteReaderAdapter.RouteRegion;
import net.osmand.binary.RouteDataObject;
import net.osmand.router.BinaryRoutePlanner.RouteSegment;
import net.osmand.router.RoutingConfiguration.RoutingMemoryLimits;

public class TurnCostModelTest {

	private static final RoutingMemoryLimits MEMORY_LIMITS = new RoutingMemoryLimits(64, 64);
	private static final int NORTH = 1;
	private static final int EAST = 2;
	private static final int SOUTH = 3;
	private static final int WEST = 4;

	private static final int[] VECTORS = new int[5 * 2];
	private static long nextRoadId = 1;

	static {
		VECTORS[NORTH * 2] = 0;
		VECTORS[NORTH * 2 + 1] = -100;
		VECTORS[EAST * 2] = 100;
		VECTORS[EAST * 2 + 1] = 0;
		VECTORS[SOUTH * 2] = 0;
		VECTORS[SOUTH * 2 + 1] = 100;
		VECTORS[WEST * 2] = -100;
		VECTORS[WEST * 2 + 1] = 0;
	}

	@Test
	public void testProtectedRightTurnOnlyUsesBackSector() throws Exception {
		RouteRegion region = new RouteRegion();
		RouteDataObject incoming = road(region, "residential", SOUTH, true, true);
		RouteDataObject outgoing = road(region, "residential", EAST, false);
		RouteDataObject innerSide = road(region, "secondary", WEST, false);
		RouteSegment incomingSeg = new RouteSegment(incoming, 0, 1);
		RouteSegment outgoingSeg = new RouteSegment(outgoing, 0, 1);
		TurnCostModel.NodeContext ctx = context(region, incoming, outgoing, innerSide);
		TurnCostModel model = new TurnCostModel(testRouter());

		assertEquals(5.0, model.calculateTurnCost(incomingSeg, outgoingSeg, false, false, ctx), 0.001);
	}

	@Test
	public void testUnprotectedRightTurnUsesInnerSector() throws Exception {
		RouteRegion region = new RouteRegion();
		RouteDataObject incoming = road(region, "residential", SOUTH, false, true);
		RouteDataObject outgoing = road(region, "residential", EAST, false);
		RouteDataObject innerSide = road(region, "secondary", WEST, false);
		RouteSegment incomingSeg = new RouteSegment(incoming, 0, 1);
		RouteSegment outgoingSeg = new RouteSegment(outgoing, 0, 1);
		TurnCostModel.NodeContext ctx = context(region, incoming, outgoing, innerSide);
		TurnCostModel model = new TurnCostModel(testRouter());

		assertEquals(Double.POSITIVE_INFINITY,
				model.calculateTurnCost(incomingSeg, outgoingSeg, false, false, ctx), 0.001);
	}

	@Test
	public void testUnprotectedStraightCrossingUsesSideSector() throws Exception {
		RouteRegion region = new RouteRegion();
		RouteDataObject incoming = road(region, "residential", SOUTH, false, true);
		RouteDataObject outgoing = road(region, "residential", NORTH, false);
		RouteDataObject outerSide = road(region, "secondary", EAST, false);
		RouteSegment incomingSeg = new RouteSegment(incoming, 0, 1);
		RouteSegment outgoingSeg = new RouteSegment(outgoing, 0, 1);
		TurnCostModel.NodeContext ctx = context(region, incoming, outgoing, outerSide);
		TurnCostModel model = new TurnCostModel(testRouter());

		assertEquals(Double.POSITIVE_INFINITY,
				model.calculateTurnCost(incomingSeg, outgoingSeg, false, false, ctx), 0.001);
	}

	@Test
	public void testSameWayIdStraightCrossingUsesSideSector() throws Exception {
		RouteRegion region = new RouteRegion();
		RouteDataObject sameRoad = new RouteDataObject(region);
		sameRoad.id = nextRoadId++;
		sameRoad.types = new int[] { addRule(region, "highway", "residential") };
		sameRoad.pointsX = new int[] { 0, 0, 0 };
		sameRoad.pointsY = new int[] { 100, 0, -100 };
		RouteDataObject outerSide = road(region, "secondary", EAST, false);
		RouteSegment incomingSeg = new RouteSegment(sameRoad, 0, 1);
		RouteSegment outgoingSeg = new RouteSegment(sameRoad, 1, 2);
		RouteSegment head = new RouteSegment(sameRoad, 1, 0);
		head.next = new RouteSegment(sameRoad, 1, 2);
		head.next.next = new RouteSegment(outerSide, 0, 1);
		TurnCostModel model = new TurnCostModel(testRouter());
		TurnCostModel.NodeContext ctx = model.buildNodeContext(incomingSeg, head, 0, 0);

		assertTrue(ctx.isConflictNode());
		assertEquals(Double.POSITIVE_INFINITY,
				model.calculateTurnCost(incomingSeg, outgoingSeg, false, false, ctx), 0.001);
	}

	@Test
	public void testSameWayIdStraightWithoutConflictIsFree() throws Exception {
		RouteRegion region = new RouteRegion();
		RouteDataObject sameRoad = new RouteDataObject(region);
		sameRoad.id = nextRoadId++;
		sameRoad.types = new int[] { addRule(region, "highway", "residential") };
		sameRoad.pointsX = new int[] { 0, 0, 0 };
		sameRoad.pointsY = new int[] { 100, 0, -100 };
		RouteSegment incomingSeg = new RouteSegment(sameRoad, 0, 1);
		RouteSegment outgoingSeg = new RouteSegment(sameRoad, 1, 2);
		RouteSegment head = new RouteSegment(sameRoad, 1, 0);
		head.next = new RouteSegment(sameRoad, 1, 2);
		TurnCostModel model = new TurnCostModel(testRouter());
		TurnCostModel.NodeContext ctx = model.buildNodeContext(incomingSeg, head, 0, 0);

		assertFalse(ctx.isConflictNode());
		assertEquals(0.0, model.calculateTurnCost(incomingSeg, outgoingSeg, false, false, ctx), 0.001);
	}

	@Test
	public void testNameMatchSelectsSingleFrontLeg() throws Exception {
		RouteRegion region = new RouteRegion();
		RouteDataObject incoming = namedRoad(region, "residential", "Main", 0, 100, true, true);
		RouteDataObject namedFront = namedRoad(region, "residential", "Main", 17, -98, false, false);
		RouteDataObject innerSide = namedRoad(region, "secondary", null, -9, -100, false, false);
		TurnCostModel model = new TurnCostModel(testRouter());
		TurnCostModel.NodeContext ctx = contextWithLegs(region, incoming, namedFront, innerSide);

		assertEquals(5.0, model.calculateTurnCost(
				new RouteSegment(incoming, 0, 1), new RouteSegment(namedFront, 0, 1),
				false, false, ctx), 0.001);
	}

	@Test
	public void testNoNameMatchFallsBackToClosestBearing() throws Exception {
		RouteRegion region = new RouteRegion();
		RouteDataObject incoming = namedRoad(region, "residential", "Main", 0, 100, true, true);
		RouteDataObject otherName = namedRoad(region, "secondary", "Other", -34, -94, false, false);
		RouteDataObject closest = namedRoad(region, "residential", null, 0, -100, false, false);
		TurnCostModel model = new TurnCostModel(testRouter());
		TurnCostModel.NodeContext ctx = contextWithLegs(region, incoming, otherName, closest);

		assertEquals(5.0, model.calculateTurnCost(
				new RouteSegment(incoming, 0, 1), new RouteSegment(closest, 0, 1),
				false, false, ctx), 0.001);
	}

	@Test
	public void testMultipleNameMatchesUseClosestBearing() throws Exception {
		RouteRegion region = new RouteRegion();
		RouteDataObject incoming = namedRoad(region, "residential", "Main", 0, 100, true, true);
		RouteDataObject leftMatch = namedRoad(region, "secondary", "Main", -34, -94, false, false);
		RouteDataObject closestMatch = namedRoad(region, "residential", "Main", 0, -100, false, false);
		TurnCostModel model = new TurnCostModel(testRouter());
		TurnCostModel.NodeContext ctx = contextWithLegs(region, incoming, leftMatch, closestMatch);

		assertEquals(5.0, model.calculateTurnCost(
				new RouteSegment(incoming, 0, 1), new RouteSegment(closestMatch, 0, 1),
				false, false, ctx), 0.001);
	}

	@Test
	public void testLosingNearAheadLeftLegBecomesInner() throws Exception {
		RouteRegion region = new RouteRegion();
		RouteDataObject incoming = namedRoad(region, "residential", "Main", 0, 100, true, true);
		RouteDataObject front = namedRoad(region, "residential", "Main", 0, -100, false, false);
		RouteDataObject leftLoser = namedRoad(region, "secondary", null, -9, -100, false, false);
		TurnCostModel model = new TurnCostModel(testRouter());
		TurnCostModel.NodeContext ctx = contextWithLegs(region, incoming, front, leftLoser);

		assertEquals(5.0, model.calculateTurnCost(
				new RouteSegment(incoming, 0, 1), new RouteSegment(front, 0, 1),
				false, false, ctx), 0.001);
	}

	@Test
	public void testLosingNearAheadRightLegBecomesOuter() throws Exception {
		RouteRegion region = new RouteRegion();
		RouteDataObject incoming = namedRoad(region, "residential", "Main", 0, 100, true, true);
		RouteDataObject front = namedRoad(region, "residential", "Main", 0, -100, false, false);
		RouteDataObject rightLoser = namedRoad(region, "secondary", null, 9, -100, false, false);
		TurnCostModel model = new TurnCostModel(testRouter());
		TurnCostModel.NodeContext ctx = contextWithLegs(region, incoming, front, rightLoser);

		assertEquals(Double.POSITIVE_INFINITY, model.calculateTurnCost(
				new RouteSegment(incoming, 0, 1), new RouteSegment(front, 0, 1),
				false, false, ctx), 0.001);
	}

	@Test
	public void testNoFrontLegWhenNoCandidateWithinStraightAngle() throws Exception {
		RouteRegion region = new RouteRegion();
		RouteDataObject incoming = namedRoad(region, "residential", "Main", 0, 100, false, true);
		RouteDataObject outgoing = namedRoad(region, "secondary", null, 71, -71, false, false);
		TurnCostModel model = new TurnCostModel(testRouter());
		TurnCostModel.NodeContext ctx = contextWithLegs(region, incoming, outgoing);

		assertEquals(5.0, model.calculateTurnCost(
				new RouteSegment(incoming, 0, 1), new RouteSegment(outgoing, 0, 1),
				false, false, ctx), 0.001);
	}

	@Test
	public void testMovementOntoLosingNearAheadLegUsesItsSector() throws Exception {
		RouteRegion region = new RouteRegion();
		RouteDataObject incoming = namedRoad(region, "residential", "Main", 0, 100, true, true);
		RouteDataObject front = namedRoad(region, "residential", "Main", 0, -100, false, false);
		RouteDataObject leftLoser = namedRoad(region, "secondary", null, -9, -100, false, false);
		TurnCostModel model = new TurnCostModel(testRouter());
		TurnCostModel.NodeContext ctx = contextWithLegs(region, incoming, front, leftLoser);

		assertEquals(Double.POSITIVE_INFINITY, model.calculateTurnCost(
				new RouteSegment(incoming, 0, 1), new RouteSegment(leftLoser, 0, 1),
				false, false, ctx), 0.001);
	}

	@Test
	public void testSameNameStraightCrossingStillUsesSideSector() throws Exception {
		RouteRegion region = new RouteRegion();
		RouteDataObject incoming = namedRoad(region, "residential", "Main", 0, 100, false, true);
		RouteDataObject outgoing = namedRoad(region, "residential", "Main", 0, -100, false, false);
		RouteDataObject side = namedRoad(region, "secondary", null, 100, 0, false, false);
		TurnCostModel model = new TurnCostModel(testRouter());
		TurnCostModel.NodeContext ctx = contextWithLegs(region, incoming, outgoing, side);

		assertEquals(Double.POSITIVE_INFINITY, model.calculateTurnCost(
				new RouteSegment(incoming, 0, 1), new RouteSegment(outgoing, 0, 1),
				false, false, ctx), 0.001);
	}

	@Test
	public void testReverseSearchUsesSameNameSelectedFrontLeg() throws Exception {
		RouteRegion region = new RouteRegion();
		RouteDataObject incoming = namedRoad(region, "residential", "Main", 0, 100, true, true);
		RouteDataObject namedFront = namedRoad(region, "residential", "Main", 17, -98, false, false);
		RouteDataObject innerSide = namedRoad(region, "secondary", null, -9, -100, false, false);
		TurnCostModel model = new TurnCostModel(testRouter());
		TurnCostModel.NodeContext ctx = contextWithLegs(region, incoming, namedFront, innerSide);
		double forward = model.calculateTurnCost(
				new RouteSegment(incoming, 0, 1), new RouteSegment(namedFront, 0, 1),
				false, false, ctx);
		double reverse = model.calculateTurnCost(
				new RouteSegment(namedFront, 1, 0), new RouteSegment(incoming, 1, 0),
				true, false, ctx);

		assertEquals(5.0, forward, 0.001);
		assertEquals(forward, reverse, 0.001);
	}

	@Test
	public void testLeftSideNavigationMirrorsSingleFrontSectors() throws Exception {
		RouteRegion region = new RouteRegion();
		RouteDataObject incoming = namedRoad(region, "residential", "Main", 0, 100, true, true);
		RouteDataObject front = namedRoad(region, "residential", "Main", 0, -100, false, false);
		RouteDataObject leftLoser = namedRoad(region, "secondary", null, -9, -100, false, false);
		TurnCostModel model = new TurnCostModel(testRouter());
		TurnCostModel.NodeContext ctx = contextWithLegs(region, incoming, front, leftLoser);
		RouteSegment incomingSeg = new RouteSegment(incoming, 0, 1);
		RouteSegment frontSeg = new RouteSegment(front, 0, 1);

		assertEquals(5.0, model.calculateTurnCost(incomingSeg, frontSeg, false, false, ctx), 0.001);
		assertEquals(Double.POSITIVE_INFINITY,
				model.calculateTurnCost(incomingSeg, frontSeg, false, true, ctx), 0.001);
	}

	@Test
	public void testProtectedLeftTurnIncludesOutgoingInnerSector() throws Exception {
		RouteRegion region = new RouteRegion();
		RouteDataObject incoming = road(region, "residential", SOUTH, true, true);
		RouteDataObject outgoing = road(region, "secondary", WEST, false);
		RouteSegment incomingSeg = new RouteSegment(incoming, 0, 1);
		RouteSegment outgoingSeg = new RouteSegment(outgoing, 0, 1);
		TurnCostModel.NodeContext ctx = context(region, incoming, outgoing, null);
		TurnCostModel model = new TurnCostModel(testRouter());

		assertEquals(Double.POSITIVE_INFINITY,
				model.calculateTurnCost(incomingSeg, outgoingSeg, false, false, ctx), 0.001);
	}

	@Test
	public void testReverseSearchUsesSameMovementCost() throws Exception {
		RouteRegion region = new RouteRegion();
		RouteDataObject incoming = road(region, "residential", SOUTH, false, true);
		RouteDataObject outgoing = road(region, "residential", NORTH, false);
		RouteDataObject side = road(region, "secondary", EAST, false);
		TurnCostModel model = new TurnCostModel(testRouter());
		TurnCostModel.NodeContext ctx = context(region, incoming, outgoing, side);
		double forward = model.calculateTurnCost(
				new RouteSegment(incoming, 0, 1), new RouteSegment(outgoing, 0, 1),
				false, false, ctx);
		double reverse = model.calculateTurnCost(
				new RouteSegment(outgoing, 1, 0), new RouteSegment(incoming, 1, 0),
				true, false, ctx);
		assertEquals(forward, reverse, 0.001);
	}

	@Test
	public void testReverseRightTurnUsesSameInnerSector() throws Exception {
		RouteRegion region = new RouteRegion();
		RouteDataObject incoming = road(region, "residential", SOUTH, false, true);
		RouteDataObject outgoing = road(region, "residential", EAST, false);
		RouteDataObject side = road(region, "secondary", WEST, false);
		TurnCostModel model = new TurnCostModel(testRouter());
		TurnCostModel.NodeContext ctx = context(region, incoming, outgoing, side);
		double forward = model.calculateTurnCost(
				new RouteSegment(incoming, 0, 1), new RouteSegment(outgoing, 0, 1),
				false, false, ctx);
		double reverse = model.calculateTurnCost(
				new RouteSegment(outgoing, 1, 0), new RouteSegment(incoming, 1, 0),
				true, false, ctx);
		assertEquals(Double.POSITIVE_INFINITY, forward, 0.001);
		assertEquals(forward, reverse, 0.001);
	}

	@Test
	public void testReverseSearchDoesNotSwapLeftAndRight() throws Exception {
		String xml = "<osmand_routing_config defaultProfile=\"test\">"
				+ "<routingProfile name=\"test\" baseProfile=\"car\" minSpeed=\"5\" defaultSpeed=\"10\" maxSpeed=\"20\">"
				+ "<way attribute=\"unprotectedLeftTurnCost\">"
				+ "<select value=\"inf\" t=\"highway\" v=\"secondary\"/>"
				+ "<select value=\"0\"/>"
				+ "</way>"
				+ "</routingProfile>"
				+ "</osmand_routing_config>";
		GeneralRouter router = RoutingConfiguration.parseFromInputStream(
				new ByteArrayInputStream(xml.getBytes(StandardCharsets.UTF_8)))
				.build("test", MEMORY_LIMITS, new HashMap<>()).router;
		RouteRegion region = new RouteRegion();
		RouteDataObject incoming = road(region, "residential", SOUTH, false, true);
		RouteDataObject outgoing = road(region, "secondary", WEST, false);
		TurnCostModel model = new TurnCostModel(router);
		TurnCostModel.NodeContext ctx = context(region, incoming, outgoing, null);
		double forward = model.calculateTurnCost(
				new RouteSegment(incoming, 0, 1), new RouteSegment(outgoing, 0, 1),
				false, false, ctx);
		double reverse = model.calculateTurnCost(
				new RouteSegment(outgoing, 1, 0), new RouteSegment(incoming, 1, 0),
				true, false, ctx);
		assertEquals(Double.POSITIVE_INFINITY, forward, 0.001);
		assertEquals(Double.POSITIVE_INFINITY, reverse, 0.001);
	}

	@Test
	public void testProfileWithoutTurnCostTablesHasNoCost() {
		RouteRegion region = new RouteRegion();
		RouteDataObject incoming = road(region, "residential", SOUTH, false, true);
		RouteDataObject outgoing = road(region, "secondary", WEST, false);
		RouteSegment incomingSeg = new RouteSegment(incoming, 0, 1);
		RouteSegment outgoingSeg = new RouteSegment(outgoing, 0, 1);
		TurnCostModel.NodeContext ctx = context(region, incoming, outgoing, null);
		GeneralRouter car = router("car");
		TurnCostModel model = new TurnCostModel(car);

		assertFalse(car.hasTurnCosts());
		assertEquals(0.0, model.calculateTurnCost(incomingSeg, outgoingSeg, false, false, ctx), 0.001);
	}

	@Test
	public void testXmlAcceptsInfinityAndRejectsNegativeTurnCosts() throws Exception {
		String valid = "<osmand_routing_config defaultProfile=\"test\">"
				+ "<routingProfile name=\"test\" baseProfile=\"car\" minSpeed=\"5\" defaultSpeed=\"10\" maxSpeed=\"20\">"
				+ "<way attribute=\"unprotectedLeftTurnCost\">"
				+ "<select value=\"inf\" t=\"highway\" v=\"secondary\"/>"
				+ "<select value=\"0\"/>"
				+ "</way>"
				+ "</routingProfile>"
				+ "</osmand_routing_config>";
		RoutingConfiguration config = RoutingConfiguration.parseFromInputStream(
				new ByteArrayInputStream(valid.getBytes(StandardCharsets.UTF_8)))
				.build("test", MEMORY_LIMITS, new HashMap<>());
		GeneralRouter router = config.router;
		assertTrue(router.hasTurnCosts());
		RouteRegion region = new RouteRegion();
		assertEquals(Double.POSITIVE_INFINITY, router.evaluateTurnCost(
				road(region, "secondary", NORTH, false),
				GeneralRouter.RouteDataObjectAttribute.UNPROTECTED_LEFT_TURN_COST), 0.001);
		assertEquals(0.0, router.evaluateTurnCost(
				road(region, "residential", NORTH, false),
				GeneralRouter.RouteDataObjectAttribute.UNPROTECTED_LEFT_TURN_COST), 0.001);

		String invalid = valid.replace("value=\"inf\"", "value=\"-1\"");
		try {
			RoutingConfiguration.parseFromInputStream(
					new ByteArrayInputStream(invalid.getBytes(StandardCharsets.UTF_8)))
					.build("test", MEMORY_LIMITS, new HashMap<>());
			throw new AssertionError("Negative turn cost must be rejected");
		} catch (IllegalArgumentException expected) {
			// expected
		}
	}

	@Test
	public void testTurnCostsAreMonotonicWithRoadDanger() throws Exception {
		GeneralRouter router = router("bicycle");
		String[] leastToMostDangerous = {
				"residential", "unclassified", "tertiary_link", "tertiary",
				"secondary_link", "secondary", "primary_link", "primary",
				"trunk_link", "trunk", "motorway_link", "motorway"
		};
		GeneralRouter.RouteDataObjectAttribute[] attributes = {
				GeneralRouter.RouteDataObjectAttribute.UNPROTECTED_LEFT_TURN_COST,
				GeneralRouter.RouteDataObjectAttribute.PROTECTED_LEFT_TURN_COST,
				GeneralRouter.RouteDataObjectAttribute.UNPROTECTED_RIGHT_TURN_COST,
				GeneralRouter.RouteDataObjectAttribute.PROTECTED_RIGHT_TURN_COST,
				GeneralRouter.RouteDataObjectAttribute.UNPROTECTED_STRAIGHT_COST,
				GeneralRouter.RouteDataObjectAttribute.PROTECTED_STRAIGHT_COST,
				GeneralRouter.RouteDataObjectAttribute.UNPROTECTED_UTURN_COST,
				GeneralRouter.RouteDataObjectAttribute.PROTECTED_UTURN_COST
		};
		RouteRegion region = new RouteRegion();
		for (GeneralRouter.RouteDataObjectAttribute attribute : attributes) {
			double previous = 0;
			String previousRoad = null;
			for (String highway : leastToMostDangerous) {
				double cost = router.evaluateTurnCost(road(region, highway, NORTH, false), attribute);
				assertTrue("Turn cost for " + highway + " (" + cost + ") must be >= " + previousRoad + " ("
						+ previous + ") for " + attribute, cost >= previous);
				previous = cost;
				previousRoad = highway;
			}
		}
	}

	private static GeneralRouter testRouter() throws Exception {
		String[] attributes = {
				"unprotectedLeftTurnCost", "protectedLeftTurnCost",
				"unprotectedRightTurnCost", "protectedRightTurnCost",
				"unprotectedStraightCost", "protectedStraightCost",
				"unprotectedUTurnCost", "protectedUTurnCost"
		};
		StringBuilder sections = new StringBuilder();
		for (String attribute : attributes) {
			sections.append("<way attribute=\"").append(attribute).append("\">")
					.append("<select value=\"inf\" t=\"highway\" v=\"secondary\"/>")
					.append("<select value=\"5\" t=\"highway\" v=\"residential\"/>")
					.append("<select value=\"0\"/>")
					.append("</way>");
		}
		String xml = "<osmand_routing_config defaultProfile=\"test\">"
				+ "<routingProfile name=\"test\" baseProfile=\"car\" minSpeed=\"5\" defaultSpeed=\"10\" maxSpeed=\"20\">"
				+ sections
				+ "</routingProfile>"
				+ "</osmand_routing_config>";
		return RoutingConfiguration.parseFromInputStream(
				new ByteArrayInputStream(xml.getBytes(StandardCharsets.UTF_8)))
				.build("test", MEMORY_LIMITS, new HashMap<>()).router;
	}

	private static GeneralRouter router(String profile) {
		return RoutingConfiguration.getDefault().build(profile, MEMORY_LIMITS, new HashMap<>()).router;
	}

	private static RouteDataObject road(RouteRegion region, String highway, int direction,
			boolean trafficSignal) {
		return road(region, highway, direction, trafficSignal, false);
	}

	private static RouteDataObject road(RouteRegion region, String highway, int direction,
			boolean trafficSignal, boolean nodeAtEnd) {
		return namedRoad(region, highway, null, VECTORS[direction * 2], VECTORS[direction * 2 + 1],
				trafficSignal, nodeAtEnd);
	}

	private static RouteDataObject namedRoad(RouteRegion region, String highway, String name,
			int dx, int dy, boolean trafficSignal, boolean nodeAtEnd) {
		RouteDataObject road = name == null ? new RouteDataObject(region)
				: new RouteDataObject(region, new int[] { addRule(region, "name", null) },
						new String[] { name });
		road.id = nextRoadId++;
		road.types = new int[] { addRule(region, "highway", highway) };
		if (nodeAtEnd) {
			road.pointsX = new int[] { dx, 0 };
			road.pointsY = new int[] { dy, 0 };
		} else {
			road.pointsX = new int[] { 0, dx };
			road.pointsY = new int[] { 0, dy };
		}
		if (trafficSignal) {
			road.pointTypes = new int[2][];
			road.pointTypes[nodeAtEnd ? 1 : 0] =
					new int[] { addRule(region, "highway", "traffic_signals") };
		}
		return road;
	}

	private static TurnCostModel.NodeContext context(RouteRegion region, RouteDataObject incoming,
			RouteDataObject outgoing, RouteDataObject side) {
		TurnCostModel model = new TurnCostModel(router("bicycle"));
		RouteSegment incomingRay = new RouteSegment(incoming, 1, 0);
		RouteSegment outgoingRay = new RouteSegment(outgoing, 0, 1);
		RouteSegment sideRay = side == null ? null : new RouteSegment(side, 0, 1);
		RouteSegment head = incomingRay;
		incomingRay.next = outgoingRay;
		outgoingRay.next = sideRay;
		return model.buildNodeContext(new RouteSegment(incoming, 0, 1), head, 0, 0);
	}

	private static TurnCostModel.NodeContext contextWithLegs(RouteRegion region,
			RouteDataObject incoming, RouteDataObject... outgoing) {
		TurnCostModel model = new TurnCostModel(router("bicycle"));
		RouteSegment head = new RouteSegment(incoming, 1, 0);
		RouteSegment tail = head;
		for (RouteDataObject road : outgoing) {
			RouteSegment leg = new RouteSegment(road, 0, 1);
			tail.next = leg;
			tail = leg;
		}
		return model.buildNodeContext(new RouteSegment(incoming, 0, 1), head, 0, 0);
	}

	private static int addRule(RouteRegion region, String tag, String value) {
		int id = region.routeEncodingRules.size();
		region.initRouteEncodingRule(id, tag, value);
		return id;
	}
}
