package net.osmand.router;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;

import org.junit.Test;

import net.osmand.binary.BinaryMapRouteReaderAdapter.RouteRegion;
import net.osmand.binary.RouteDataObject;
import net.osmand.router.JunctionConflictModel.Leg;
import net.osmand.router.JunctionConflictModel.MovementCost;
import net.osmand.router.JunctionConflictModel.MovementType;
import net.osmand.router.JunctionConflictModel.NodeContext;

public class JunctionConflictModelTest {

	private static final double NORTH = 0;
	private static final double EAST = Math.PI / 2;
	private static final double SOUTH = Math.PI;
	private static final double WEST = -Math.PI / 2;
	private static final double DELTA = 1e-6;

	private static Leg leg(double bearing, int incomingLanes, int outgoingLanes) {
		return leg(bearing, incomingLanes, outgoingLanes, null, false);
	}

	private static Leg leg(double bearing, int incomingLanes, int outgoingLanes, String turnLanes,
			boolean protectedApproach) {
		return new Leg(bearing, incomingLanes, outgoingLanes, true, turnLanes, protectedApproach);
	}

	private static Leg nonMotorLeg(double bearing, int incomingLanes, int outgoingLanes,
			boolean protectedApproach) {
		return new Leg(bearing, incomingLanes, outgoingLanes, false, null, protectedApproach);
	}

	private static NodeContext node(boolean leftSide, Leg... legs) {
		return new NodeContext(Arrays.asList(legs), leftSide);
	}

	private static JunctionConflictModel model(double laneTime, double laneChangeTime, Set<String> exempt) {
		return new JunctionConflictModel(new JunctionConflictConfiguration(laneTime, laneChangeTime, exempt));
	}

	private static JunctionConflictModel vulnerableModel(double tolerance) {
		return new JunctionConflictModel(new JunctionConflictConfiguration(30, 20, Collections.emptySet(),
				true, true, tolerance));
	}

	private static Leg motorLeg(double bearing, int incomingLanes, int outgoingLanes, String turnLanes,
			boolean vehicleSignal, boolean crossingSignal) {
		return new Leg(bearing, incomingLanes, outgoingLanes, true, turnLanes, vehicleSignal, crossingSignal);
	}

	private static Leg nonMotorLeg(double bearing, int incomingLanes, int outgoingLanes,
			boolean vehicleSignal, boolean crossingSignal) {
		return new Leg(bearing, incomingLanes, outgoingLanes, false, null, vehicleSignal, crossingSignal);
	}

	@Test
	public void testFourWayRightHandMovements() {
		Leg north = leg(NORTH, 1, 1);
		Leg east = leg(EAST, 1, 1);
		Leg south = leg(SOUTH, 1, 1);
		Leg west = leg(WEST, 1, 1);
		NodeContext node = node(false, north, east, south, west);
		JunctionConflictModel model = model(30, 20, Collections.emptySet());

		MovementCost straight = model.calculateMovementCost(node, south, north);
		assertEquals(MovementType.STRAIGHT, straight.getMovementType());
		assertEquals(2, straight.getConflictLanes());
		assertEquals(0, straight.getLaneChanges());
		assertEquals(60, straight.getTotalSeconds(), DELTA);

		MovementCost innerLeft = model.calculateMovementCost(node, south, west);
		assertEquals(MovementType.INNER_TURN, innerLeft.getMovementType());
		assertEquals(2, innerLeft.getConflictLanes());
		assertEquals(60, innerLeft.getTotalSeconds(), DELTA);

		MovementCost outerRight = model.calculateMovementCost(node, south, east);
		assertEquals(MovementType.OUTER_TURN, outerRight.getMovementType());
		assertEquals(1, outerRight.getConflictLanes());
		assertEquals(30, outerRight.getTotalSeconds(), DELTA);

		MovementCost uTurn = model.calculateMovementCost(node, south, south);
		assertEquals(MovementType.UTURN, uTurn.getMovementType());
		assertEquals(4, uTurn.getConflictLanes());
		assertEquals(120, uTurn.getTotalSeconds(), DELTA);
	}

	@Test
	public void testFourWayLeftHandMirrorsInnerOuter() {
		Leg north = leg(NORTH, 1, 1);
		Leg east = leg(EAST, 1, 1);
		Leg south = leg(SOUTH, 1, 1);
		Leg west = leg(WEST, 1, 1);
		NodeContext node = node(true, north, east, south, west);
		JunctionConflictModel model = model(30, 20, Collections.emptySet());

		MovementCost innerRight = model.calculateMovementCost(node, south, east);
		assertEquals(MovementType.INNER_TURN, innerRight.getMovementType());
		assertEquals(2, innerRight.getConflictLanes());

		MovementCost outerLeft = model.calculateMovementCost(node, south, west);
		assertEquals(MovementType.OUTER_TURN, outerLeft.getMovementType());
		assertEquals(1, outerLeft.getConflictLanes());
	}

	@Test
	public void testSignalProtectionRemovesCrossLegConflictsOnly() {
		Leg north = leg(NORTH, 2, 2);
		Leg east = leg(EAST, 2, 2);
		Leg south = leg(SOUTH, 2, 2, null, true);
		Leg west = leg(WEST, 2, 2);
		NodeContext node = node(false, north, east, south, west);
		JunctionConflictModel model = model(30, 20, Collections.emptySet());

		MovementCost straight = model.calculateMovementCost(node, south, north);
		assertEquals(0, straight.getConflictLanes());

		MovementCost outer = model.calculateMovementCost(node, south, east);
		assertEquals(0, outer.getConflictLanes());

		MovementCost inner = model.calculateMovementCost(node, south, west);
		assertEquals(2, inner.getConflictLanes());
		assertEquals(1, inner.getApproachLaneChanges());
		assertEquals(1, inner.getOutgoingLaneChanges());
		assertEquals(100, inner.getTotalSeconds(), DELTA);

		MovementCost uTurn = model.calculateMovementCost(node, south, south);
		assertEquals(2, uTurn.getConflictLanes());
		assertEquals(60, uTurn.getTotalSeconds(), DELTA);
	}

	@Test
	public void testLaneChangesWithoutTurnLanes() {
		Leg north = leg(NORTH, 3, 3);
		Leg east = leg(EAST, 1, 1);
		Leg south = leg(SOUTH, 3, 3);
		Leg west = leg(WEST, 3, 3);
		NodeContext node = node(false, north, east, south, west);
		JunctionConflictModel model = model(30, 20, Collections.emptySet());

		MovementCost innerLeft = model.calculateMovementCost(node, south, west);
		assertEquals(2, innerLeft.getApproachLaneChanges());
		assertEquals(2, innerLeft.getOutgoingLaneChanges());
		assertEquals(4, innerLeft.getLaneChanges());
		assertEquals(80, innerLeft.getLaneChangeSeconds(), DELTA);

		MovementCost straight = model.calculateMovementCost(node, south, north);
		assertEquals(0, straight.getLaneChanges());

		MovementCost outerRight = model.calculateMovementCost(node, south, east);
		assertEquals(0, outerRight.getLaneChanges());

		MovementCost uTurn = model.calculateMovementCost(node, south, south);
		assertEquals(0, uTurn.getLaneChanges());
	}

	@Test
	public void testTurnLanesChooseLaneClosestToOutermost() {
		Leg north = leg(NORTH, 3, 3);
		Leg east = leg(EAST, 1, 1);
		Leg south = leg(SOUTH, 3, 3, "Left|THROUGH|Right", false);
		Leg west = leg(WEST, 3, 3);
		NodeContext node = node(false, north, east, south, west);
		JunctionConflictModel model = model(30, 20, Collections.emptySet());

		assertEquals(2, model.calculateMovementCost(node, south, west).getApproachLaneChanges());
		assertEquals(1, model.calculateMovementCost(node, south, north).getApproachLaneChanges());
		assertEquals(0, model.calculateMovementCost(node, south, east).getApproachLaneChanges());
	}

	@Test
	public void testCombinedTurnLaneTokensAndLeftSideMirror() {
		Leg north = leg(NORTH, 2, 2);
		Leg east = leg(EAST, 1, 1);
		Leg south = leg(SOUTH, 2, 2, "left|through;right", false);
		Leg west = leg(WEST, 2, 2);
		NodeContext rightHand = node(false, north, east, south, west);
		JunctionConflictModel model = model(30, 20, Collections.emptySet());

		assertEquals(0, model.calculateMovementCost(rightHand, south, north).getApproachLaneChanges());
		assertEquals(0, model.calculateMovementCost(rightHand, south, east).getApproachLaneChanges());
		assertEquals(1, model.calculateMovementCost(rightHand, south, west).getApproachLaneChanges());

		NodeContext leftHand = node(true, north, east, south, west);
		assertEquals(1, model.calculateMovementCost(leftHand, south, east).getApproachLaneChanges());
		assertEquals(0, model.calculateMovementCost(leftHand, south, west).getApproachLaneChanges());
	}

	@Test
	public void testObliqueFiveWaySectorAndAmbiguousAhead() {
		Leg ahead = leg(0, 1, 1);
		Leg aheadLeft = leg(Math.toRadians(-10), 2, 1);
		Leg inside = leg(Math.toRadians(-45), 3, 1);
		Leg outside = leg(Math.toRadians(45), 5, 1);
		Leg outgoing = leg(Math.toRadians(-90), 1, 1);
		Leg incoming = leg(SOUTH, 1, 1);
		NodeContext node = node(false, ahead, aheadLeft, inside, outside, outgoing, incoming);
		JunctionConflictModel model = model(30, 20, Collections.emptySet());

		MovementCost cost = model.calculateMovementCost(node, incoming, outgoing);
		assertEquals(MovementType.INNER_TURN, cost.getMovementType());
		assertEquals(1 + 2 + 3 + 1, cost.getConflictLanes());
	}

	@Test
	public void testTJunctionDoesNotInventMissingStreams() {
		Leg east = leg(EAST, 1, 1);
		Leg south = leg(SOUTH, 1, 1, null, true);
		Leg west = leg(WEST, 1, 1);
		NodeContext tJunction = node(false, east, south, west);
		JunctionConflictModel model = model(30, 20, Collections.emptySet());

		MovementCost protectedInner = model.calculateMovementCost(tJunction, south, west);
		assertEquals(MovementType.INNER_TURN, protectedInner.getMovementType());
		assertEquals(0, protectedInner.getConflictLanes());

		Leg unprotectedSouth = leg(SOUTH, 1, 1);
		NodeContext tJunctionUnprotected = node(false, east, unprotectedSouth, west);
		MovementCost unprotectedInner = model.calculateMovementCost(tJunctionUnprotected, unprotectedSouth, west);
		assertEquals(1, unprotectedInner.getConflictLanes());
	}

	@Test
	public void testProtectedStraightNonMotorMovementChargesAllIncomingMotorLanes() {
		Leg north = leg(NORTH, 2, 2);
		Leg east = nonMotorLeg(EAST, 1, 1, false);
		Leg south = leg(SOUTH, 3, 3);
		Leg west = nonMotorLeg(WEST, 1, 1, true);
		NodeContext node = node(false, north, east, south, west);
		JunctionConflictModel model = model(30, 20, Collections.emptySet());

		MovementCost straight = model.calculateMovementCost(node, west, east);
		assertEquals(MovementType.STRAIGHT, straight.getMovementType());
		assertEquals(5, straight.getConflictLanes());
		assertEquals(150, straight.getTotalSeconds(), DELTA);
	}

	@Test
	public void testProtectedInnerTurnFromNonMotorLegChargesAllIncomingMotorLanes() {
		Leg north = leg(NORTH, 1, 1);
		Leg east = nonMotorLeg(EAST, 1, 1, false);
		Leg south = leg(SOUTH, 2, 2);
		Leg west = nonMotorLeg(WEST, 1, 1, true);
		NodeContext node = node(false, north, east, south, west);
		JunctionConflictModel model = model(30, 20, Collections.emptySet());

		MovementCost inner = model.calculateMovementCost(node, west, north);
		assertEquals(MovementType.INNER_TURN, inner.getMovementType());
		assertEquals(3, inner.getConflictLanes());
		assertEquals(90, inner.getTotalSeconds(), DELTA);
	}

	@Test
	public void testProtectedInnerTurnFromMotorLegOntoNonMotorLegChargesAllIncomingMotorLanes() {
		Leg north = nonMotorLeg(NORTH, 1, 1, false);
		Leg east = leg(EAST, 2, 2);
		Leg south = nonMotorLeg(SOUTH, 1, 1, false);
		Leg west = leg(WEST, 1, 1, null, true);
		NodeContext node = node(false, north, east, south, west);
		JunctionConflictModel model = model(30, 20, Collections.emptySet());

		MovementCost inner = model.calculateMovementCost(node, west, north);
		assertEquals(MovementType.INNER_TURN, inner.getMovementType());
		assertEquals(3, inner.getConflictLanes());
		assertEquals(90, inner.getTotalSeconds(), DELTA);
	}

	@Test
	public void testMotorToNonMotorOuterTurnHasNoConflictLanes() {
		Leg north = nonMotorLeg(NORTH, 1, 1, false);
		Leg east = leg(EAST, 2, 2);
		Leg south = nonMotorLeg(SOUTH, 1, 1, false);
		Leg westProtected = leg(WEST, 1, 1, null, true);
		NodeContext protectedNode = node(false, north, east, south, westProtected);
		JunctionConflictModel model = model(30, 20, Collections.emptySet());

		MovementCost outer = model.calculateMovementCost(protectedNode, westProtected, south);
		assertEquals(MovementType.OUTER_TURN, outer.getMovementType());
		assertEquals(0, outer.getConflictLanes());
		assertEquals(0, outer.getTotalSeconds(), DELTA);

		Leg westUnprotected = leg(WEST, 1, 1);
		NodeContext unprotectedNode = node(false, north, east, south, westUnprotected);
		MovementCost unprotectedOuter = model.calculateMovementCost(unprotectedNode, westUnprotected, south);
		assertEquals(MovementType.OUTER_TURN, unprotectedOuter.getMovementType());
		assertEquals(0, unprotectedOuter.getConflictLanes());
		assertEquals(0, unprotectedOuter.getTotalSeconds(), DELTA);
	}

	@Test
	public void testSignalizedTrailCrossingChargesDiscountedCrossingAndPermissiveTurn() {
		Leg north = motorLeg(NORTH, 0, 1, null, false, false);
		Leg east = nonMotorLeg(EAST, 1, 1, false, false);
		Leg south = motorLeg(SOUTH, 1, 0, null, false, false);
		Leg west = nonMotorLeg(WEST, 1, 1, false, true);
		NodeContext node = node(false, north, east, south, west);
		JunctionConflictModel model = vulnerableModel(50);

		MovementCost straight = model.calculateMovementCost(node, west, east);
		assertEquals(MovementType.STRAIGHT, straight.getMovementType());
		assertEquals(2, straight.getConflictLanes());
		assertEquals(1.15, straight.getEffectiveConflictLanes(), DELTA);
		assertEquals(34.5, straight.getConflictSeconds(), DELTA);
		assertEquals(0, straight.getLaneChanges());
		assertEquals(34.5, straight.getTotalSeconds(), DELTA);
	}

	@Test
	public void testUnsignalizedTrailCrossingChargesFullCrossedMotorLanes() {
		Leg north = motorLeg(NORTH, 0, 1, null, false, false);
		Leg east = nonMotorLeg(EAST, 1, 1, false, false);
		Leg south = motorLeg(SOUTH, 1, 0, null, false, false);
		Leg west = nonMotorLeg(WEST, 1, 1, false, false);
		NodeContext node = node(false, north, east, south, west);
		JunctionConflictModel model = vulnerableModel(50);

		MovementCost straight = model.calculateMovementCost(node, west, east);
		assertEquals(1, straight.getConflictLanes());
		assertEquals(1.0, straight.getEffectiveConflictLanes(), DELTA);
		assertEquals(30, straight.getTotalSeconds(), DELTA);
	}

	@Test
	public void testTrailToRoadMergeChargesMergeLanesAndImplicitBikeLaneExit() {
		Leg north = motorLeg(NORTH, 1, 0, null, false, false);
		Leg east = nonMotorLeg(EAST, 1, 1, false, true);
		Leg south = motorLeg(SOUTH, 0, 2, null, false, false);
		Leg west = nonMotorLeg(WEST, 1, 1, false, false);
		NodeContext node = node(false, north, east, south, west);
		JunctionConflictModel model = vulnerableModel(50);

		MovementCost inner = model.calculateMovementCost(node, east, south);
		assertEquals(MovementType.INNER_TURN, inner.getMovementType());
		assertEquals(3, inner.getConflictLanes());
		assertEquals(2.25, inner.getEffectiveConflictLanes(), DELTA);
		assertEquals(0, inner.getApproachLaneChanges());
		assertEquals(2, inner.getOutgoingLaneChanges());
		assertEquals(67.5, inner.getConflictSeconds(), DELTA);
		assertEquals(40, inner.getLaneChangeSeconds(), DELTA);
		assertEquals(107.5, inner.getTotalSeconds(), DELTA);
	}

	@Test
	public void testVulnerableProtectedStraightIsNonzeroButCheaperThanUnprotected() {
		Leg north = motorLeg(NORTH, 1, 1, null, false, false);
		Leg east = motorLeg(EAST, 1, 1, null, false, false);
		Leg southProtected = motorLeg(SOUTH, 1, 1, null, true, false);
		Leg west = motorLeg(WEST, 1, 1, null, false, false);
		JunctionConflictModel model = vulnerableModel(50);

		MovementCost protectedStraight = model.calculateMovementCost(
				node(false, north, east, southProtected, west), southProtected, north);
		assertEquals(1, protectedStraight.getConflictLanes());
		assertEquals(0.75, protectedStraight.getEffectiveConflictLanes(), DELTA);
		assertEquals(22.5, protectedStraight.getTotalSeconds(), DELTA);

		Leg southUnprotected = motorLeg(SOUTH, 1, 1, null, false, false);
		MovementCost unprotectedStraight = model.calculateMovementCost(
				node(false, north, east, southUnprotected, west), southUnprotected, north);
		assertEquals(2, unprotectedStraight.getConflictLanes());
		assertEquals(2.0, unprotectedStraight.getEffectiveConflictLanes(), DELTA);
		assertEquals(60, unprotectedStraight.getTotalSeconds(), DELTA);
	}

	@Test
	public void testVulnerableProtectedLeftTurnRemainsExpensiveAcrossLanes() {
		Leg north = motorLeg(NORTH, 4, 4, null, false, false);
		Leg east = motorLeg(EAST, 1, 1, null, false, false);
		Leg south = motorLeg(SOUTH, 4, 4, null, true, false);
		Leg west = motorLeg(WEST, 2, 2, null, false, false);
		JunctionConflictModel model = vulnerableModel(50);

		MovementCost inner = model.calculateMovementCost(node(false, north, east, south, west), south, west);
		assertEquals(MovementType.INNER_TURN, inner.getMovementType());
		assertEquals(5, inner.getConflictLanes());
		assertEquals(4.75, inner.getEffectiveConflictLanes(), DELTA);
		assertEquals(4, inner.getApproachLaneChanges());
		assertEquals(2, inner.getOutgoingLaneChanges());
		assertEquals(6, inner.getLaneChanges());
		assertEquals(142.5, inner.getConflictSeconds(), DELTA);
		assertEquals(120, inner.getLaneChangeSeconds(), DELTA);
		assertEquals(262.5, inner.getTotalSeconds(), DELTA);
		assertTrue(inner.getTotalSeconds() > 200);
	}

	@Test
	public void testImplicitBicycleLaneTurnLanesAndStraightOuterBehavior() {
		Leg north = motorLeg(NORTH, 3, 3, null, false, false);
		Leg east = motorLeg(EAST, 1, 1, null, false, false);
		Leg south = motorLeg(SOUTH, 3, 3, "Left|THROUGH|Right", false, false);
		Leg west = motorLeg(WEST, 3, 3, null, false, false);
		NodeContext node = node(false, north, east, south, west);
		JunctionConflictModel model = vulnerableModel(50);

		assertEquals(0, model.calculateMovementCost(node, south, north).getApproachLaneChanges());
		assertEquals(0, model.calculateMovementCost(node, south, east).getApproachLaneChanges());
		MovementCost inner = model.calculateMovementCost(node, south, west);
		assertEquals(3, inner.getApproachLaneChanges());
		assertEquals(3, inner.getOutgoingLaneChanges());
		assertEquals(6, inner.getLaneChanges());
	}

	@Test
	public void testImplicitBicycleLaneUTurnMergesBothWays() {
		Leg south = motorLeg(SOUTH, 2, 2, null, true, false);
		Leg north = motorLeg(NORTH, 2, 2, null, false, false);
		Leg east = motorLeg(EAST, 1, 1, null, false, false);
		Leg west = motorLeg(WEST, 1, 1, null, false, false);
		NodeContext node = node(false, north, east, south, west);
		JunctionConflictModel model = vulnerableModel(50);

		MovementCost uTurn = model.calculateMovementCost(node, south, south);
		assertEquals(MovementType.UTURN, uTurn.getMovementType());
		assertEquals(2, uTurn.getApproachLaneChanges());
		assertEquals(2, uTurn.getOutgoingLaneChanges());
		assertEquals(4, uTurn.getLaneChanges());
	}

	@Test
	public void testTrafficStressToleranceScalesTotalDangerCost() {
		Leg north = motorLeg(NORTH, 0, 1, null, false, false);
		Leg east = nonMotorLeg(EAST, 1, 1, false, false);
		Leg south = motorLeg(SOUTH, 1, 0, null, false, false);
		Leg west = nonMotorLeg(WEST, 1, 1, false, true);
		NodeContext node = node(false, north, east, south, west);

		assertEquals(69.0, vulnerableModel(0).calculateMovementCost(node, west, east).getTotalSeconds(), DELTA);
		assertEquals(34.5, vulnerableModel(50).calculateMovementCost(node, west, east).getTotalSeconds(), DELTA);
		assertEquals(17.25, vulnerableModel(100).calculateMovementCost(node, west, east).getTotalSeconds(), DELTA);
	}

	@Test
	public void testLeftHandTrafficImplicitBicycleLaneMirrorsLaneDistances() {
		Leg north = motorLeg(NORTH, 3, 3, null, false, false);
		Leg east = motorLeg(EAST, 3, 3, null, false, false);
		Leg south = motorLeg(SOUTH, 3, 3, "Left|THROUGH|Right", false, false);
		Leg west = motorLeg(WEST, 1, 1, null, false, false);
		NodeContext node = node(true, north, east, south, west);
		JunctionConflictModel model = vulnerableModel(50);

		assertEquals(0, model.calculateMovementCost(node, south, north).getApproachLaneChanges());
		assertEquals(0, model.calculateMovementCost(node, south, west).getApproachLaneChanges());
		MovementCost inner = model.calculateMovementCost(node, south, east);
		assertEquals(3, inner.getApproachLaneChanges());
		assertEquals(3, inner.getOutgoingLaneChanges());
	}

	@Test
	public void testLegExemptionsAndMissingTags() {
		JunctionConflictConfiguration config = new JunctionConflictConfiguration(30, 20,
				new HashSet<>(Arrays.asList("cycleway", "footway")));
		assertFalse(JunctionConflictModel.isMotorRoad(roadWithTags("highway", "cycleway"), config));
		assertFalse(JunctionConflictModel.isMotorRoad(roadWithTags("highway", "footway"), config));
		assertFalse(JunctionConflictModel.isMotorRoad(roadWithTags("highway", "residential", "motor_vehicle", "no"), config));
		assertFalse(JunctionConflictModel.isMotorRoad(roadWithTags("highway", "residential", "access", "no"), config));
		assertTrue(JunctionConflictModel.isMotorRoad(roadWithTags("highway", "residential"), config));
		assertTrue(JunctionConflictModel.isMotorRoad(roadWithTags(), config));
		assertTrue(JunctionConflictModel.isMotorRoad(roadWithTags("highway", "cycleway"),
				new JunctionConflictConfiguration(30, 20, Collections.emptySet())));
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
