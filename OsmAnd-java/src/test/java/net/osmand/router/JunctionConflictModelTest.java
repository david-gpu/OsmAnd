package net.osmand.router;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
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
		return leg(bearing, incomingLanes, outgoingLanes, turnLanes, protectedApproach, null);
	}

	private static Leg leg(double bearing, int incomingLanes, int outgoingLanes, String turnLanes,
			boolean protectedApproach, String highway) {
		return new Leg(bearing, incomingLanes, outgoingLanes, true, turnLanes, protectedApproach, highway);
	}

	private static Leg nonMotorLeg(double bearing, int incomingLanes, int outgoingLanes,
			boolean protectedApproach) {
		return new Leg(bearing, incomingLanes, outgoingLanes, false, null, protectedApproach);
	}

	private static NodeContext node(boolean leftSide, Leg... legs) {
		return new NodeContext(Arrays.asList(legs), leftSide);
	}

	private static JunctionConflictModel model(double laneConflictTime, double laneMergeTime, Set<String> exempt) {
		return new JunctionConflictModel(new JunctionConflictConfiguration(laneConflictTime, laneMergeTime, exempt));
	}

	private static JunctionConflictModel vulnerableModel() {
		return new JunctionConflictModel(new JunctionConflictConfiguration(30, 20, Collections.emptySet(),
				true, true));
	}

	private static Leg standardLeg(double bearing) {
		return standardLeg(bearing, null);
	}

	private static Leg standardLeg(double bearing, String highway) {
		return leg(bearing, 3, 3, "Left|Through|Right", false, highway);
	}

	private static Leg standardLegProtected(double bearing) {
		return standardLegProtected(bearing, null);
	}

	private static Leg standardLegProtected(double bearing, String highway) {
		return leg(bearing, 3, 3, "Left|Through|Right", true, highway);
	}

	private static Leg standardLegNoTurnLanes(double bearing) {
		return leg(bearing, 3, 3, null, false);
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
		assertEquals(2, straight.getLaneConflicts());
		assertEquals(0, straight.getLaneMerges());
		assertEquals(60, straight.getTotalSeconds(), DELTA);

		MovementCost innerLeft = model.calculateMovementCost(node, south, west);
		assertEquals(MovementType.INNER_TURN, innerLeft.getMovementType());
		assertEquals(2, innerLeft.getLaneConflicts());
		assertEquals(60, innerLeft.getTotalSeconds(), DELTA);

		MovementCost outerRight = model.calculateMovementCost(node, south, east);
		assertEquals(MovementType.OUTER_TURN, outerRight.getMovementType());
		assertEquals(1, outerRight.getLaneConflicts());
		assertEquals(30, outerRight.getTotalSeconds(), DELTA);

		MovementCost uTurn = model.calculateMovementCost(node, south, south);
		assertEquals(MovementType.UTURN, uTurn.getMovementType());
		assertEquals(4, uTurn.getLaneConflicts());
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
		assertEquals(2, innerRight.getLaneConflicts());

		MovementCost outerLeft = model.calculateMovementCost(node, south, west);
		assertEquals(MovementType.OUTER_TURN, outerLeft.getMovementType());
		assertEquals(1, outerLeft.getLaneConflicts());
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
		assertEquals(0, straight.getLaneConflicts());

		MovementCost outer = model.calculateMovementCost(node, south, east);
		assertEquals(0, outer.getLaneConflicts());

		MovementCost inner = model.calculateMovementCost(node, south, west);
		assertEquals(2, inner.getLaneConflicts());
		assertEquals(1, inner.getApproachLaneMerges());
		assertEquals(1, inner.getOutgoingLaneMerges());
		assertEquals(100, inner.getTotalSeconds(), DELTA);

		MovementCost uTurn = model.calculateMovementCost(node, south, south);
		assertEquals(2, uTurn.getLaneConflicts());
		assertEquals(60, uTurn.getTotalSeconds(), DELTA);
	}

	@Test
	public void testLaneMergesWithoutTurnLanes() {
		Leg north = leg(NORTH, 3, 3);
		Leg east = leg(EAST, 1, 1);
		Leg south = leg(SOUTH, 3, 3);
		Leg west = leg(WEST, 3, 3);
		NodeContext node = node(false, north, east, south, west);
		JunctionConflictModel model = model(30, 20, Collections.emptySet());

		MovementCost innerLeft = model.calculateMovementCost(node, south, west);
		assertEquals(2, innerLeft.getApproachLaneMerges());
		assertEquals(2, innerLeft.getOutgoingLaneMerges());
		assertEquals(4, innerLeft.getLaneMerges());
		assertEquals(80, innerLeft.getLaneMergeSeconds(), DELTA);

		MovementCost straight = model.calculateMovementCost(node, south, north);
		assertEquals(0, straight.getLaneMerges());

		MovementCost outerRight = model.calculateMovementCost(node, south, east);
		assertEquals(0, outerRight.getLaneMerges());

		MovementCost uTurn = model.calculateMovementCost(node, south, south);
		assertEquals(0, uTurn.getLaneMerges());
	}

	@Test
	public void testTurnLanesChooseLaneClosestToOutermost() {
		Leg north = leg(NORTH, 3, 3);
		Leg east = leg(EAST, 1, 1);
		Leg south = leg(SOUTH, 3, 3, "Left|THROUGH|Right", false);
		Leg west = leg(WEST, 3, 3);
		NodeContext node = node(false, north, east, south, west);
		JunctionConflictModel model = model(30, 20, Collections.emptySet());

		assertEquals(2, model.calculateMovementCost(node, south, west).getApproachLaneMerges());
		assertEquals(1, model.calculateMovementCost(node, south, north).getApproachLaneMerges());
		assertEquals(0, model.calculateMovementCost(node, south, east).getApproachLaneMerges());
	}

	@Test
	public void testCombinedTurnLaneTokensAndLeftSideMirror() {
		Leg north = leg(NORTH, 2, 2);
		Leg east = leg(EAST, 1, 1);
		Leg south = leg(SOUTH, 2, 2, "left|through;right", false);
		Leg west = leg(WEST, 2, 2);
		NodeContext rightHand = node(false, north, east, south, west);
		JunctionConflictModel model = model(30, 20, Collections.emptySet());

		assertEquals(0, model.calculateMovementCost(rightHand, south, north).getApproachLaneMerges());
		assertEquals(0, model.calculateMovementCost(rightHand, south, east).getApproachLaneMerges());
		assertEquals(1, model.calculateMovementCost(rightHand, south, west).getApproachLaneMerges());

		NodeContext leftHand = node(true, north, east, south, west);
		assertEquals(1, model.calculateMovementCost(leftHand, south, east).getApproachLaneMerges());
		assertEquals(0, model.calculateMovementCost(leftHand, south, west).getApproachLaneMerges());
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
		assertEquals(1 + 2 + 3 + 1, cost.getLaneConflicts());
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
		assertEquals(0, protectedInner.getLaneConflicts());

		Leg unprotectedSouth = leg(SOUTH, 1, 1);
		NodeContext tJunctionUnprotected = node(false, east, unprotectedSouth, west);
		MovementCost unprotectedInner = model.calculateMovementCost(tJunctionUnprotected, unprotectedSouth, west);
		assertEquals(1, unprotectedInner.getLaneConflicts());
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
		assertEquals(5, straight.getLaneConflicts());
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
		assertEquals(3, inner.getLaneConflicts());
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
		assertEquals(3, inner.getLaneConflicts());
		assertEquals(90, inner.getTotalSeconds(), DELTA);
	}

	@Test
	public void testMotorToNonMotorOuterTurnHasNoLaneConflicts() {
		Leg north = nonMotorLeg(NORTH, 1, 1, false);
		Leg east = leg(EAST, 2, 2);
		Leg south = nonMotorLeg(SOUTH, 1, 1, false);
		Leg westProtected = leg(WEST, 1, 1, null, true);
		NodeContext protectedNode = node(false, north, east, south, westProtected);
		JunctionConflictModel model = model(30, 20, Collections.emptySet());

		MovementCost outer = model.calculateMovementCost(protectedNode, westProtected, south);
		assertEquals(MovementType.OUTER_TURN, outer.getMovementType());
		assertEquals(0, outer.getLaneConflicts());
		assertEquals(0, outer.getTotalSeconds(), DELTA);

		Leg westUnprotected = leg(WEST, 1, 1);
		NodeContext unprotectedNode = node(false, north, east, south, westUnprotected);
		MovementCost unprotectedOuter = model.calculateMovementCost(unprotectedNode, westUnprotected, south);
		assertEquals(MovementType.OUTER_TURN, unprotectedOuter.getMovementType());
		assertEquals(0, unprotectedOuter.getLaneConflicts());
		assertEquals(0, unprotectedOuter.getTotalSeconds(), DELTA);
	}

	@Test
	public void testProtectedTrailCrossingChargesRightOnRedConflicts() {
		Leg north = motorLeg(NORTH, 0, 1, null, false, false);
		Leg east = nonMotorLeg(EAST, 1, 1, false, false);
		Leg south = motorLeg(SOUTH, 1, 0, null, false, false);
		Leg west = nonMotorLeg(WEST, 1, 1, false, true);
		NodeContext node = node(false, north, east, south, west);
		JunctionConflictModel model = vulnerableModel();

		MovementCost straight = model.calculateMovementCost(node, west, east);
		assertEquals(MovementType.STRAIGHT, straight.getMovementType());
		assertEquals(1, straight.getLaneConflicts());
		assertEquals(1.0, straight.getEffectiveLaneConflicts(), DELTA);
		assertEquals(0, straight.getLaneMerges());
		assertEquals(30, straight.getTotalSeconds(), DELTA);
	}

	@Test
	public void testProtectedNonMotorStraightCrossingCountsBothRightOnRedDirections() {
		Leg north = motorLeg(NORTH, 3, 3, "Left|Through|Right", false, false);
		Leg east = nonMotorLeg(EAST, 1, 1, false, false);
		Leg south = motorLeg(SOUTH, 3, 3, "Left|Through|Right", false, false);
		Leg west = nonMotorLeg(WEST, 1, 1, false, true);
		JunctionConflictModel model = vulnerableModel();

		MovementCost protectedStraight = model.calculateMovementCost(
				node(false, north, east, south, west), west, east);
		assertEquals(MovementType.STRAIGHT, protectedStraight.getMovementType());
		assertEquals(2, protectedStraight.getLaneConflicts());
		assertEquals(2.0, protectedStraight.getEffectiveLaneConflicts(), DELTA);
		assertEquals(0, protectedStraight.getLaneMerges());
		assertEquals(60, protectedStraight.getTotalSeconds(), DELTA);

		Leg westUnprotected = nonMotorLeg(WEST, 1, 1, false, false);
		MovementCost unprotectedStraight = model.calculateMovementCost(
				node(false, north, east, south, westUnprotected), westUnprotected, east);
		assertEquals(2, unprotectedStraight.getLaneConflicts());
		assertEquals(2.0, unprotectedStraight.getEffectiveLaneConflicts(), DELTA);
		assertEquals(60, unprotectedStraight.getTotalSeconds(), DELTA);
	}

	@Test
	public void testProtectedNonMotorStraightCrossingLeftHandMirrorsRelativeDirections() {
		Leg north = motorLeg(NORTH, 3, 3, "Left|Through|Right", false, false);
		Leg east = nonMotorLeg(EAST, 1, 1, false, false);
		Leg south = motorLeg(SOUTH, 3, 3, "Left|Through|Right", false, false);
		Leg west = nonMotorLeg(WEST, 1, 1, false, true);
		JunctionConflictModel model = vulnerableModel();

		MovementCost protectedStraight = model.calculateMovementCost(
				node(true, north, east, south, west), west, east);
		assertEquals(MovementType.STRAIGHT, protectedStraight.getMovementType());
		assertEquals(2, protectedStraight.getLaneConflicts());
		assertEquals(2.0, protectedStraight.getEffectiveLaneConflicts(), DELTA);
		assertEquals(60, protectedStraight.getTotalSeconds(), DELTA);
	}

	@Test
	public void testUnsignalizedTrailCrossingChargesFullCrossedMotorLanes() {
		Leg north = motorLeg(NORTH, 0, 1, null, false, false);
		Leg east = nonMotorLeg(EAST, 1, 1, false, false);
		Leg south = motorLeg(SOUTH, 1, 0, null, false, false);
		Leg west = nonMotorLeg(WEST, 1, 1, false, false);
		NodeContext node = node(false, north, east, south, west);
		JunctionConflictModel model = vulnerableModel();

		MovementCost straight = model.calculateMovementCost(node, west, east);
		assertEquals(1, straight.getLaneConflicts());
		assertEquals(1.0, straight.getEffectiveLaneConflicts(), DELTA);
		assertEquals(30, straight.getTotalSeconds(), DELTA);
	}

	@Test
	public void testProtectedTrailToRoadInnerTurnIsForbidden() {
		Leg north = motorLeg(NORTH, 1, 0, null, false, false);
		Leg east = nonMotorLeg(EAST, 1, 1, false, true);
		Leg south = motorLeg(SOUTH, 0, 2, null, false, false);
		Leg west = nonMotorLeg(WEST, 1, 1, false, false);
		NodeContext node = node(false, north, east, south, west);
		JunctionConflictModel model = vulnerableModel();

		MovementCost inner = model.calculateMovementCost(node, east, south);
		assertEquals(MovementType.INNER_TURN, inner.getMovementType());
		assertTrue(Double.isInfinite(inner.getTotalSeconds()));
		assertEquals(0, inner.getLaneConflicts());
		assertEquals(0, inner.getLaneMerges());
	}

	@Test
	public void testVulnerableProtectedStraightIsNonzeroButCheaperThanUnprotected() {
		Leg north = motorLeg(NORTH, 1, 1, null, false, false);
		Leg east = motorLeg(EAST, 1, 1, null, false, false);
		Leg southProtected = motorLeg(SOUTH, 1, 1, null, true, false);
		Leg west = motorLeg(WEST, 1, 1, null, false, false);
		JunctionConflictModel model = vulnerableModel();

		MovementCost protectedStraight = model.calculateMovementCost(
				node(false, north, east, southProtected, west), southProtected, north);
		assertEquals(2, protectedStraight.getLaneConflicts());
		assertEquals(2.0, protectedStraight.getEffectiveLaneConflicts(), DELTA);
		assertEquals(1, protectedStraight.getLaneMerges());
		assertEquals(80, protectedStraight.getTotalSeconds(), DELTA);

		Leg southUnprotected = motorLeg(SOUTH, 1, 1, null, false, false);
		MovementCost unprotectedStraight = model.calculateMovementCost(
				node(false, north, east, southUnprotected, west), southUnprotected, north);
		assertEquals(5, unprotectedStraight.getLaneConflicts());
		assertEquals(5.0, unprotectedStraight.getEffectiveLaneConflicts(), DELTA);
		assertEquals(1, unprotectedStraight.getLaneMerges());
		assertEquals(170, unprotectedStraight.getTotalSeconds(), DELTA);
	}

	@Test
	public void testVulnerableProtectedLeftTurnRemainsExpensiveAcrossLanes() {
		Leg north = motorLeg(NORTH, 4, 4, null, false, false);
		Leg east = motorLeg(EAST, 1, 1, null, false, false);
		Leg south = motorLeg(SOUTH, 4, 4, null, true, false);
		Leg west = motorLeg(WEST, 2, 2, null, false, false);
		JunctionConflictModel model = vulnerableModel();

		MovementCost inner = model.calculateMovementCost(node(false, north, east, south, west), south, west);
		assertEquals(MovementType.INNER_TURN, inner.getMovementType());
		assertEquals(2, inner.getLaneConflicts());
		assertEquals(2.0, inner.getEffectiveLaneConflicts(), DELTA);
		assertEquals(4, inner.getApproachLaneMerges());
		assertEquals(1, inner.getOutgoingLaneMerges());
		assertEquals(5, inner.getLaneMerges());
		assertEquals(60, inner.getLaneConflictSeconds(), DELTA);
		assertEquals(100, inner.getLaneMergeSeconds(), DELTA);
		assertEquals(160, inner.getTotalSeconds(), DELTA);
		assertTrue(inner.getTotalSeconds() > 100);
	}

	@Test
	public void testTurnLanesAndStraightOuterMergeBehavior() {
		Leg north = motorLeg(NORTH, 3, 3, null, false, false);
		Leg east = motorLeg(EAST, 1, 1, null, false, false);
		Leg south = motorLeg(SOUTH, 3, 3, "Left|THROUGH|Right", false, false);
		Leg west = motorLeg(WEST, 3, 3, null, false, false);
		NodeContext node = node(false, north, east, south, west);
		JunctionConflictModel model = vulnerableModel();

		MovementCost straight = model.calculateMovementCost(node, south, north);
		assertEquals(2, straight.getApproachLaneMerges());
		assertEquals(1, straight.getOutgoingLaneMerges());
		MovementCost outer = model.calculateMovementCost(node, south, east);
		assertEquals(1, outer.getApproachLaneMerges());
		assertEquals(0, outer.getOutgoingLaneMerges());
		MovementCost inner = model.calculateMovementCost(node, south, west);
		assertEquals(3, inner.getApproachLaneMerges());
		assertEquals(2, inner.getOutgoingLaneMerges());
		assertEquals(5, inner.getLaneMerges());
	}

	@Test
	public void testUTurnMergesBothWays() {
		Leg south = motorLeg(SOUTH, 2, 2, null, true, false);
		Leg north = motorLeg(NORTH, 2, 2, null, false, false);
		Leg east = motorLeg(EAST, 1, 1, null, false, false);
		Leg west = motorLeg(WEST, 1, 1, null, false, false);
		NodeContext node = node(false, north, east, south, west);
		JunctionConflictModel model = vulnerableModel();

		MovementCost uTurn = model.calculateMovementCost(node, south, south);
		assertEquals(MovementType.UTURN, uTurn.getMovementType());
		assertEquals(2, uTurn.getApproachLaneMerges());
		assertEquals(1, uTurn.getOutgoingLaneMerges());
		assertEquals(3, uTurn.getLaneMerges());
	}

	@Test
	public void testVulnerableModelUsesFullLaneCosts() {
		Leg north = standardLeg(NORTH);
		Leg east = standardLeg(EAST);
		Leg south = standardLegProtected(SOUTH);
		Leg west = standardLeg(WEST);
		NodeContext node = node(false, north, east, south, west);

		assertEquals(120.0, vulnerableModel().calculateMovementCost(node, south, north).getTotalSeconds(), DELTA);
		JunctionConflictModel disabledModel = new JunctionConflictModel(
				new JunctionConflictConfiguration(0, 0, Collections.emptySet(), true, true));
		assertEquals(0.0, disabledModel.calculateMovementCost(node, south, north).getTotalSeconds(), DELTA);
	}

	@Test
	public void testLeftHandTrafficMirrorsLaneDistances() {
		Leg north = motorLeg(NORTH, 3, 3, null, false, false);
		Leg east = motorLeg(EAST, 3, 3, null, false, false);
		Leg south = motorLeg(SOUTH, 3, 3, "Left|THROUGH|Right", false, false);
		Leg west = motorLeg(WEST, 1, 1, null, false, false);
		NodeContext node = node(true, north, east, south, west);
		JunctionConflictModel model = vulnerableModel();

		assertEquals(2, model.calculateMovementCost(node, south, north).getApproachLaneMerges());
		MovementCost outer = model.calculateMovementCost(node, south, west);
		assertEquals(1, outer.getApproachLaneMerges());
		assertEquals(1, outer.getLaneConflicts());
		MovementCost inner = model.calculateMovementCost(node, south, east);
		assertEquals(3, inner.getApproachLaneMerges());
		assertEquals(2, inner.getOutgoingLaneMerges());
		assertEquals(5, inner.getLaneMerges());
	}

	@Test
	public void testStandardThreeLaneQueryCountsAndMerges() {
		Leg north = standardLeg(NORTH);
		Leg east = standardLeg(EAST);
		Leg south = standardLeg(SOUTH);
		Leg west = standardLeg(WEST);
		JunctionConflictModel model = vulnerableModel();
		NodeContext unprotected = node(false, north, east, south, west);

		MovementCost straight = model.calculateMovementCost(unprotected, south, north);
		assertEquals(MovementType.STRAIGHT, straight.getMovementType());
		assertEquals(5, straight.getLaneConflicts());
		assertEquals(2, straight.getApproachLaneMerges());
		assertEquals(1, straight.getOutgoingLaneMerges());
		assertEquals(3, straight.getLaneMerges());
		assertEquals(210, straight.getTotalSeconds(), DELTA);

		MovementCost inner = model.calculateMovementCost(unprotected, south, west);
		assertEquals(MovementType.INNER_TURN, inner.getMovementType());
		assertEquals(3, inner.getLaneConflicts());
		assertEquals(3, inner.getApproachLaneMerges());
		assertEquals(2, inner.getOutgoingLaneMerges());
		assertEquals(5, inner.getLaneMerges());
		assertEquals(190, inner.getTotalSeconds(), DELTA);

		MovementCost outer = model.calculateMovementCost(unprotected, south, east);
		assertEquals(MovementType.OUTER_TURN, outer.getMovementType());
		assertEquals(1, outer.getLaneConflicts());
		assertEquals(1, outer.getApproachLaneMerges());
		assertEquals(0, outer.getOutgoingLaneMerges());
		assertEquals(1, outer.getLaneMerges());
		assertEquals(50, outer.getTotalSeconds(), DELTA);

		MovementCost uTurn = model.calculateMovementCost(unprotected, south, south);
		assertEquals(MovementType.UTURN, uTurn.getMovementType());
		assertEquals(3, uTurn.getLaneConflicts());
		assertEquals(3, uTurn.getApproachLaneMerges());
		assertEquals(2, uTurn.getOutgoingLaneMerges());
		assertEquals(5, uTurn.getLaneMerges());
		assertEquals(190, uTurn.getTotalSeconds(), DELTA);

		Leg southProtected = standardLegProtected(SOUTH);
		NodeContext protectedNode = node(false, north, east, southProtected, west);
		MovementCost straightProtected = model.calculateMovementCost(protectedNode, southProtected, north);
		assertEquals(2, straightProtected.getLaneConflicts());
		assertEquals(3, straightProtected.getLaneMerges());
		assertEquals(120, straightProtected.getTotalSeconds(), DELTA);

		MovementCost innerProtected = model.calculateMovementCost(protectedNode, southProtected, west);
		assertEquals(1, innerProtected.getLaneConflicts());
		assertEquals(5, innerProtected.getLaneMerges());
		assertEquals(130, innerProtected.getTotalSeconds(), DELTA);

		MovementCost outerProtected = model.calculateMovementCost(protectedNode, southProtected, east);
		assertEquals(0, outerProtected.getLaneConflicts());
		assertEquals(1, outerProtected.getApproachLaneMerges());
		assertEquals(0, outerProtected.getOutgoingLaneMerges());
		assertEquals(1, outerProtected.getLaneMerges());
		assertEquals(20, outerProtected.getTotalSeconds(), DELTA);

		MovementCost uTurnProtected = model.calculateMovementCost(protectedNode, southProtected, southProtected);
		assertEquals(2, uTurnProtected.getLaneConflicts());
		assertEquals(5, uTurnProtected.getLaneMerges());
		assertEquals(160, uTurnProtected.getTotalSeconds(), DELTA);
	}

	@Test
	public void testOuterTurnConflictCountsOnePerMotorInnerLeg() {
		Leg north = standardLeg(NORTH);
		Leg east = standardLeg(EAST);
		Leg south = standardLeg(SOUTH);
		Leg west = standardLeg(WEST);
		Leg westSplit = standardLeg(WEST);
		JunctionConflictModel model = vulnerableModel();
		NodeContext node = node(false, north, east, south, west, westSplit);

		MovementCost outer = model.calculateMovementCost(node, south, east);
		assertEquals(MovementType.OUTER_TURN, outer.getMovementType());
		assertEquals(2, outer.getLaneConflicts());
		assertEquals(1, outer.getApproachLaneMerges());
		assertEquals(0, outer.getOutgoingLaneMerges());
		assertEquals(80, outer.getTotalSeconds(), DELTA);

		Leg southProtected = standardLegProtected(SOUTH);
		NodeContext protectedNode = node(false, north, east, southProtected, west, westSplit);
		MovementCost protectedOuter = model.calculateMovementCost(protectedNode, southProtected, east);
		assertEquals(0, protectedOuter.getLaneConflicts());
		assertEquals(1, protectedOuter.getApproachLaneMerges());
		assertEquals(20, protectedOuter.getTotalSeconds(), DELTA);
	}

	@Test
	public void testOuterTurnIgnoresNonMotorInnerLeg() {
		Leg north = standardLeg(NORTH);
		Leg east = standardLeg(EAST);
		Leg south = standardLeg(SOUTH);
		Leg west = nonMotorLeg(WEST, 3, 3, false);
		JunctionConflictModel model = vulnerableModel();
		NodeContext node = node(false, north, east, south, west);

		MovementCost outer = model.calculateMovementCost(node, south, east);
		assertEquals(MovementType.OUTER_TURN, outer.getMovementType());
		assertEquals(0, outer.getLaneConflicts());
		assertEquals(1, outer.getApproachLaneMerges());
		assertEquals(0, outer.getOutgoingLaneMerges());
		assertEquals(20, outer.getTotalSeconds(), DELTA);
	}

	@Test
	public void testOuterTurnIntoNonMotorDestinationHasNoConflict() {
		Leg north = standardLeg(NORTH);
		Leg east = nonMotorLeg(EAST, 3, 3, false);
		Leg south = standardLeg(SOUTH);
		Leg west = standardLeg(WEST);
		JunctionConflictModel model = vulnerableModel();
		NodeContext node = node(false, north, east, south, west);

		MovementCost outer = model.calculateMovementCost(node, south, east);
		assertEquals(MovementType.OUTER_TURN, outer.getMovementType());
		assertEquals(0, outer.getLaneConflicts());
		assertEquals(1, outer.getApproachLaneMerges());
		assertEquals(0, outer.getOutgoingLaneMerges());
		assertEquals(20, outer.getTotalSeconds(), DELTA);
	}

	@Test
	public void testNonMotorIncomingTurnsAreForbiddenUnlessLowStressRoad() {
		Leg north = standardLeg(NORTH);
		Leg east = standardLeg(EAST);
		Leg south = nonMotorLeg(SOUTH, 3, 3, false);
		Leg west = standardLeg(WEST);
		JunctionConflictModel model = vulnerableModel();
		NodeContext node = node(false, north, east, south, west);

		MovementCost outer = model.calculateMovementCost(node, south, east);
		assertEquals(MovementType.OUTER_TURN, outer.getMovementType());
		assertTrue(Double.isInfinite(outer.getTotalSeconds()));
		assertEquals(0, outer.getLaneConflicts());
		assertEquals(0, outer.getLaneMerges());

		MovementCost inner = model.calculateMovementCost(node, south, west);
		assertEquals(MovementType.INNER_TURN, inner.getMovementType());
		assertTrue(Double.isInfinite(inner.getTotalSeconds()));

		Leg southProtected = nonMotorLeg(SOUTH, 3, 3, true);
		NodeContext protectedNode = node(false, north, east, southProtected, west);
		assertTrue(Double.isInfinite(model.calculateMovementCost(protectedNode, southProtected, east)
				.getTotalSeconds()));
		assertTrue(Double.isInfinite(model.calculateMovementCost(protectedNode, southProtected, west)
				.getTotalSeconds()));
	}

	@Test
	public void testUnprotectedCrossingTurnAllowedOnlyOnResidentialServiceLivingStreet() {
		JunctionConflictModel model = vulnerableModel();
		for (String highway : new String[] { "residential", "service", "living_street", " RESIDENTIAL " }) {
			Leg north = nonMotorLeg(NORTH, 1, 1, false);
			Leg east = standardLeg(EAST, highway);
			Leg south = nonMotorLeg(SOUTH, 1, 1, false);
			Leg west = standardLeg(WEST, highway);
			NodeContext node = node(false, north, east, south, west);

			MovementCost outer = model.calculateMovementCost(node, south, east);
			assertEquals(MovementType.OUTER_TURN, outer.getMovementType());
			assertFalse(Double.isInfinite(outer.getTotalSeconds()));
			assertEquals(0, outer.getApproachLaneMerges());
			assertEquals(0, outer.getOutgoingLaneMerges());

			MovementCost inner = model.calculateMovementCost(node, south, west);
			assertEquals(MovementType.INNER_TURN, inner.getMovementType());
			assertFalse(Double.isInfinite(inner.getTotalSeconds()));

			Leg southProtected = nonMotorLeg(SOUTH, 1, 1, true);
			NodeContext protectedNode = node(false, north, east, southProtected, west);
			assertTrue(Double.isInfinite(model.calculateMovementCost(protectedNode, southProtected, east)
					.getTotalSeconds()));
			assertTrue(Double.isInfinite(model.calculateMovementCost(protectedNode, southProtected, west)
					.getTotalSeconds()));
		}
		for (String highway : new String[] { "tertiary", "primary", "unclassified", "track", null }) {
			Leg north = nonMotorLeg(NORTH, 1, 1, false);
			Leg east = standardLeg(EAST, highway);
			Leg south = nonMotorLeg(SOUTH, 1, 1, false);
			Leg west = standardLeg(WEST, highway);
			NodeContext node = node(false, north, east, south, west);

			assertTrue(Double.isInfinite(model.calculateMovementCost(node, south, east).getTotalSeconds()));
			assertTrue(Double.isInfinite(model.calculateMovementCost(node, south, west).getTotalSeconds()));
		}
	}

	@Test
	public void testTJunctionMissingFrontLeg() {
		Leg east = standardLeg(EAST);
		Leg south = standardLeg(SOUTH);
		Leg west = standardLeg(WEST);
		JunctionConflictModel model = vulnerableModel();
		NodeContext node = node(false, east, south, west);

		MovementCost inner = model.calculateMovementCost(node, south, west);
		assertEquals(MovementType.INNER_TURN, inner.getMovementType());
		assertEquals(1, inner.getLaneConflicts());
		assertEquals(5, inner.getLaneMerges());
		assertEquals(130, inner.getTotalSeconds(), DELTA);

		Leg southProtected = standardLegProtected(SOUTH);
		NodeContext protectedNode = node(false, east, southProtected, west);
		MovementCost protectedInner = model.calculateMovementCost(protectedNode, southProtected, west);
		assertEquals(0, protectedInner.getLaneConflicts());
		assertEquals(5, protectedInner.getLaneMerges());
		assertEquals(100, protectedInner.getTotalSeconds(), DELTA);
	}

	@Test
	public void testOneWayOutgoingSplitLegContributesNoIncomingLanes() {
		Leg north = standardLeg(NORTH);
		Leg east = leg(EAST, 0, 3, "Left|Through|Right", false);
		Leg south = standardLeg(SOUTH);
		Leg west = standardLeg(WEST);
		JunctionConflictModel model = vulnerableModel();
		NodeContext node = node(false, north, east, south, west);

		MovementCost straight = model.calculateMovementCost(node, south, north);
		assertEquals(2, straight.getLaneConflicts());
		assertEquals(3, straight.getLaneMerges());
		assertEquals(120, straight.getTotalSeconds(), DELTA);
	}

	@Test
	public void testNonMotorBackLegUTurnHasNoConflictsOrMerges() {
		Leg north = standardLeg(NORTH);
		Leg east = standardLeg(EAST);
		Leg south = nonMotorLeg(SOUTH, 1, 1, false);
		Leg west = standardLeg(WEST);
		JunctionConflictModel model = vulnerableModel();
		NodeContext node = node(false, north, east, south, west);

		MovementCost uTurn = model.calculateMovementCost(node, south, south);
		assertEquals(MovementType.UTURN, uTurn.getMovementType());
		assertEquals(0, uTurn.getLaneConflicts());
		assertEquals(0, uTurn.getLaneMerges());
		assertEquals(0, uTurn.getTotalSeconds(), DELTA);
	}

	@Test
	public void testMultipleLegsInOneSectorAreSummed() {
		Leg north = standardLeg(NORTH);
		Leg east = standardLeg(EAST);
		Leg south = standardLeg(SOUTH);
		Leg west = standardLeg(WEST);
		Leg westSplit = standardLeg(WEST);
		JunctionConflictModel model = vulnerableModel();
		NodeContext node = node(false, north, east, south, west, westSplit);

		MovementCost straight = model.calculateMovementCost(node, south, north);
		assertEquals(6, straight.getLaneConflicts());
		assertEquals(3, straight.getLaneMerges());
		assertEquals(240, straight.getTotalSeconds(), DELTA);
	}

	@Test
	public void testMissingTurnLanesUsePositionalDefaults() {
		Leg north = standardLegNoTurnLanes(NORTH);
		Leg east = standardLegNoTurnLanes(EAST);
		Leg south = standardLegNoTurnLanes(SOUTH);
		Leg west = standardLegNoTurnLanes(WEST);
		JunctionConflictModel model = vulnerableModel();
		NodeContext node = node(false, north, east, south, west);

		MovementCost straight = model.calculateMovementCost(node, south, north);
		assertEquals(5, straight.getLaneConflicts());
		assertEquals(3, straight.getLaneMerges());
		assertEquals(210, straight.getTotalSeconds(), DELTA);

		MovementCost inner = model.calculateMovementCost(node, south, west);
		assertEquals(3, inner.getLaneConflicts());
		assertEquals(5, inner.getLaneMerges());
		assertEquals(190, inner.getTotalSeconds(), DELTA);
	}

	@Test
	public void testMultiLaneStraightPrefersOutermostStraightLane() {
		Leg north = leg(NORTH, 4, 4, "Left|Through|Through|Right", false);
		Leg east = leg(EAST, 4, 4, "Left|Through|Through|Right", false);
		Leg south = leg(SOUTH, 4, 4, "Left|Through|Through|Right", true);
		Leg west = leg(WEST, 4, 4, "Left|Through|Through|Right", false);
		JunctionConflictModel model = vulnerableModel();
		NodeContext node = node(false, north, east, south, west);

		MovementCost straight = model.calculateMovementCost(node, south, north);
		assertEquals(2, straight.getApproachLaneMerges());
		assertEquals(1, straight.getOutgoingLaneMerges());
		assertEquals(3, straight.getLaneMerges());
		assertEquals(2, straight.getLaneConflicts());
		assertEquals(120, straight.getTotalSeconds(), DELTA);
	}

	@Test
	public void testOneLaneInnerTurnHasZeroOutgoingMerges() {
		Leg north = leg(NORTH, 1, 1);
		Leg east = leg(EAST, 1, 1);
		Leg south = leg(SOUTH, 1, 1, null, true);
		Leg west = leg(WEST, 1, 1);
		JunctionConflictModel model = vulnerableModel();
		NodeContext node = node(false, north, east, south, west);

		MovementCost inner = model.calculateMovementCost(node, south, west);
		assertEquals(MovementType.INNER_TURN, inner.getMovementType());
		assertEquals(1, inner.getLaneConflicts());
		assertEquals(1, inner.getApproachLaneMerges());
		assertEquals(0, inner.getOutgoingLaneMerges());
		assertEquals(1, inner.getLaneMerges());
		assertEquals(50, inner.getTotalSeconds(), DELTA);
	}

	@Test
	public void testLeftHandTrafficMirrorsConflictQueryTurns() {
		Leg north = leg(NORTH, 3, 3, "Left|Right|Right", false);
		Leg east = standardLeg(EAST);
		Leg south = standardLegProtected(SOUTH);
		Leg west = leg(WEST, 3, 3, "Left|Left|Right", false);
		JunctionConflictModel model = vulnerableModel();
		NodeContext node = node(true, north, east, south, west);

		MovementCost straight = model.calculateMovementCost(node, south, north);
		assertEquals(MovementType.STRAIGHT, straight.getMovementType());
		assertEquals(4, straight.getLaneConflicts());
		assertEquals(3, straight.getLaneMerges());
		assertEquals(180, straight.getTotalSeconds(), DELTA);
	}

	@Test
	public void testNonMotorLegsContributeNoMotorLanesOrDestinations() {
		Leg north = standardLeg(NORTH);
		Leg east = standardLeg(EAST);
		Leg south = standardLeg(SOUTH);
		Leg west = nonMotorLeg(WEST, 3, 3, false);
		JunctionConflictModel model = vulnerableModel();
		NodeContext node = node(false, north, east, south, west);

		MovementCost straight = model.calculateMovementCost(node, south, north);
		assertEquals(3, straight.getLaneConflicts());
		assertEquals(3, straight.getLaneMerges());
		assertEquals(150, straight.getTotalSeconds(), DELTA);
	}

	@Test
	public void testSectorWithMotorAndNonMotorLegsCountsOnlyMotorLeg() {
		Leg north = standardLeg(NORTH);
		Leg east = standardLeg(EAST);
		Leg south = standardLeg(SOUTH);
		Leg west = standardLeg(WEST);
		Leg westFootway = nonMotorLeg(WEST, 3, 3, false);
		JunctionConflictModel model = vulnerableModel();
		NodeContext node = node(false, north, east, south, west, westFootway);

		MovementCost straight = model.calculateMovementCost(node, south, north);
		assertEquals(5, straight.getLaneConflicts());
		assertEquals(3, straight.getLaneMerges());
		assertEquals(210, straight.getTotalSeconds(), DELTA);
	}

	@Test
	public void testNonMotorIncomingWithMotorOutgoingChargesOutgoingMergesOnly() {
		Leg north = standardLeg(NORTH);
		Leg east = standardLeg(EAST);
		Leg south = nonMotorLeg(SOUTH, 1, 1, true);
		Leg west = standardLeg(WEST);
		JunctionConflictModel model = vulnerableModel();
		NodeContext node = node(false, north, east, south, west);

		MovementCost straight = model.calculateMovementCost(node, south, north);
		assertEquals(2, straight.getLaneConflicts());
		assertEquals(0, straight.getApproachLaneMerges());
		assertEquals(1, straight.getOutgoingLaneMerges());
		assertEquals(1, straight.getLaneMerges());
		assertEquals(80, straight.getTotalSeconds(), DELTA);
	}

	@Test
	public void testMotorIncomingWithNonMotorOutgoingChargesIncomingMergesOnly() {
		Leg north = nonMotorLeg(NORTH, 1, 1, false);
		Leg east = standardLeg(EAST);
		Leg south = standardLeg(SOUTH);
		Leg west = standardLeg(WEST);
		JunctionConflictModel model = vulnerableModel();
		NodeContext node = node(false, north, east, south, west);

		MovementCost straight = model.calculateMovementCost(node, south, north);
		assertEquals(3, straight.getLaneConflicts());
		assertEquals(2, straight.getApproachLaneMerges());
		assertEquals(0, straight.getOutgoingLaneMerges());
		assertEquals(2, straight.getLaneMerges());
		assertEquals(130, straight.getTotalSeconds(), DELTA);
	}

	@Test
	public void testPedestrianProfileUsesSameQueryModelAndVirtualOuterLane() {
		Leg north = standardLeg(NORTH);
		Leg east = standardLeg(EAST);
		Leg south = standardLegProtected(SOUTH);
		Leg west = standardLeg(WEST);
		NodeContext node = node(false, north, east, south, west);
		JunctionConflictModel bicycle = vulnerableModel();
		JunctionConflictModel pedestrian = new JunctionConflictModel(
				new JunctionConflictConfiguration(30, 20, Collections.emptySet(), true, false));

		MovementCost bicycleCost = bicycle.calculateMovementCost(node, south, north);
		MovementCost pedestrianCost = pedestrian.calculateMovementCost(node, south, north);
		assertEquals(bicycleCost.getLaneConflicts(), pedestrianCost.getLaneConflicts());
		assertEquals(bicycleCost.getApproachLaneMerges(), pedestrianCost.getApproachLaneMerges());
		assertEquals(bicycleCost.getOutgoingLaneMerges(), pedestrianCost.getOutgoingLaneMerges());
		assertEquals(bicycleCost.getTotalSeconds(), pedestrianCost.getTotalSeconds(), DELTA);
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

	@Test
	public void testInnerProtectedConflictsWithOncomingStraightNotWesternLeft() {
		JunctionConflictModel model = vulnerableModel();
		Leg south = leg(SOUTH, 3, 3, "Left|Through|Right", true);
		Leg east = leg(EAST, 3, 3, "Left|Through|Right", false);

		Leg northNoStraight = leg(NORTH, 3, 3, "Left|Left|Right", false);
		Leg westWithLeft = leg(WEST, 3, 3, "Left|Through|Right", false);
		NodeContext nodeNoStraight = node(false, northNoStraight, east, south, westWithLeft);
		MovementCost innerNoStraight = model.calculateMovementCost(nodeNoStraight, south, westWithLeft);
		assertEquals(MovementType.INNER_TURN, innerNoStraight.getMovementType());
		assertEquals(0, innerNoStraight.getLaneConflicts());

		Leg northWithStraight = leg(NORTH, 3, 3, "Left|Through|Right", false);
		Leg westNoLeft = leg(WEST, 3, 3, "Through|Through|Right", false);
		NodeContext nodeWithStraight = node(false, northWithStraight, east, south, westNoLeft);
		MovementCost innerWithStraight = model.calculateMovementCost(nodeWithStraight, south, westNoLeft);
		assertEquals(MovementType.INNER_TURN, innerWithStraight.getMovementType());
		assertEquals(1, innerWithStraight.getLaneConflicts());
	}

	@Test
	public void testInnerUnprotectedAddsNorthernRightAndEasternStraight() {
		JunctionConflictModel model = vulnerableModel();
		Leg south = standardLeg(SOUTH);
		Leg north = standardLeg(NORTH);
		Leg east = standardLeg(EAST);
		Leg west = standardLeg(WEST);
		NodeContext standard = node(false, north, east, south, west);
		MovementCost inner = model.calculateMovementCost(standard, south, west);
		assertEquals(MovementType.INNER_TURN, inner.getMovementType());
		assertEquals(3, inner.getLaneConflicts());

		Leg northNoStraightOrRight = leg(NORTH, 3, 3, "Left|Left|Left", false);
		Leg eastNoStraight = leg(EAST, 3, 3, "Left|Left|Left", false);
		Leg westLeftTurner = leg(WEST, 3, 3, "Left|Through|Right", false);
		NodeContext onlyWesternLeft = node(false, northNoStraightOrRight, eastNoStraight, south,
				westLeftTurner);
		MovementCost innerOnlyWesternLeft = model.calculateMovementCost(onlyWesternLeft, south,
				westLeftTurner);
		assertEquals(MovementType.INNER_TURN, innerOnlyWesternLeft.getMovementType());
		assertEquals(0, innerOnlyWesternLeft.getLaneConflicts());
	}

	@Test
	public void testStraightUnprotectedIncludesEasternRightTurn() {
		JunctionConflictModel model = vulnerableModel();
		Leg south = standardLeg(SOUTH);
		Leg north = leg(NORTH, 3, 3, "Through|Through|Through", false);
		Leg east = leg(EAST, 3, 3, "Right|Right|Right", false);
		Leg west = leg(WEST, 3, 3, "Left|Left|Left", false);
		NodeContext node = node(false, north, east, south, west);
		MovementCost straight = model.calculateMovementCost(node, south, north);
		assertEquals(MovementType.STRAIGHT, straight.getMovementType());
		assertEquals(3, straight.getLaneConflicts());

		Leg southProtected = standardLegProtected(SOUTH);
		NodeContext protectedNode = node(false, north, east, southProtected, west);
		MovementCost protectedStraight = model.calculateMovementCost(protectedNode, southProtected, north);
		assertEquals(3, protectedStraight.getLaneConflicts());
		assertTrue(straight.getLaneConflicts() >= protectedStraight.getLaneConflicts());
	}

	@Test
	public void testUTurnUnprotectedAddsInnerStraightConflict() {
		JunctionConflictModel model = vulnerableModel();
		Leg north = standardLeg(NORTH);
		Leg east = standardLeg(EAST);
		Leg south = standardLeg(SOUTH);
		Leg west = standardLeg(WEST);
		NodeContext unprotected = node(false, north, east, south, west);
		MovementCost uTurn = model.calculateMovementCost(unprotected, south, south);
		assertEquals(MovementType.UTURN, uTurn.getMovementType());
		assertEquals(3, uTurn.getLaneConflicts());

		Leg southProtected = standardLegProtected(SOUTH);
		NodeContext protectedNode = node(false, north, east, southProtected, west);
		MovementCost protectedUTurn = model.calculateMovementCost(protectedNode, southProtected,
				southProtected);
		assertEquals(MovementType.UTURN, protectedUTurn.getMovementType());
		assertEquals(2, protectedUTurn.getLaneConflicts());
	}

	@Test
	public void testHighwayMultipliersApplyToConflictsAndMerges() {
		String[] highways = { null, "residential", "tertiary", "tertiary_link", "secondary",
				"secondary_link", "primary", "primary_link", "trunk", "trunk_link", "motorway",
				"motorway_link" };
		double[] multipliers = { 1.0, 1.0, 5.0, 5.0, 20.0, 20.0, 50.0, 50.0, 50.0, 50.0, 50.0, 50.0 };
		JunctionConflictModel model = vulnerableModel();
		for (int i = 0; i < highways.length; i++) {
			double multiplier = multipliers[i];
			Leg north = standardLeg(NORTH, highways[i]);
			Leg east = standardLeg(EAST, highways[i]);
			Leg south = standardLegProtected(SOUTH, highways[i]);
			Leg west = standardLeg(WEST, highways[i]);
			NodeContext node = node(false, north, east, south, west);
			MovementCost straight = model.calculateMovementCost(node, south, north);
			assertEquals(MovementType.STRAIGHT, straight.getMovementType());
			assertEquals(2, straight.getLaneConflicts());
			assertEquals(2.0 * multiplier, straight.getEffectiveLaneConflicts(), DELTA);
			assertEquals(3, straight.getLaneMerges());
			assertEquals(60.0 * multiplier, straight.getLaneConflictSeconds(), DELTA);
			assertEquals(60.0 * multiplier, straight.getLaneMergeSeconds(), DELTA);
			assertEquals(120.0 * multiplier, straight.getTotalSeconds(), DELTA);
		}
	}

	@Test
	public void testProtectedBikeLaneAddsBonusToHighwayMultiplier() {
		JunctionConflictModel model = vulnerableModel();
		Leg north = new Leg(NORTH, 3, 3, true, "Left|Through|Right", false, "tertiary", true);
		Leg east = new Leg(EAST, 3, 3, true, "Left|Through|Right", false, "tertiary", true);
		Leg south = new Leg(SOUTH, 3, 3, true, "Left|Through|Right", true, "tertiary", true);
		Leg west = new Leg(WEST, 3, 3, true, "Left|Through|Right", false, "tertiary", true);
		NodeContext node = node(false, north, east, south, west);
		MovementCost straight = model.calculateMovementCost(node, south, north);
		assertEquals(MovementType.STRAIGHT, straight.getMovementType());
		assertEquals(2, straight.getLaneConflicts());
		assertEquals(2.0 * 15.0, straight.getEffectiveLaneConflicts(), DELTA);
		assertEquals(900.0, straight.getLaneConflictSeconds(), DELTA);
		assertEquals(900.0, straight.getLaneMergeSeconds(), DELTA);
		assertEquals(1800.0, straight.getTotalSeconds(), DELTA);
	}

	@Test
	public void testProtectedBikeLaneDetection() {
		JunctionConflictConfiguration config = new JunctionConflictConfiguration(30, 20, Collections.emptySet());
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

	@Test
	public void testMixedHighwayConflictUsesGeometricMeanOfSourceAndDestination() {
		Leg north = standardLeg(NORTH, "tertiary");
		Leg east = standardLeg(EAST, "secondary");
		Leg south = standardLeg(SOUTH, "residential");
		Leg west = standardLeg(WEST, "primary");
		NodeContext node = node(false, north, east, south, west);
		JunctionConflictModel model = vulnerableModel();

		MovementCost straight = model.calculateMovementCost(node, south, north);
		assertEquals(MovementType.STRAIGHT, straight.getMovementType());
		assertEquals(5, straight.getLaneConflicts());
		assertEquals(87.71768915836716, straight.getEffectiveLaneConflicts(), DELTA);
		assertEquals(2631.530674751015, straight.getLaneConflictSeconds(), DELTA);
		assertEquals(2, straight.getApproachLaneMerges());
		assertEquals(1, straight.getOutgoingLaneMerges());
		assertEquals(3, straight.getLaneMerges());
		assertEquals(140, straight.getLaneMergeSeconds(), DELTA);
		assertEquals(2771.530674751015, straight.getTotalSeconds(), DELTA);
	}

	@Test
	public void testConflictUsesMaxMotorDestinationMultiplier() {
		Leg north = standardLeg(NORTH, "tertiary");
		Leg east = standardLeg(EAST, "residential");
		Leg southLow = standardLegProtected(SOUTH, "residential");
		Leg southHigh = standardLeg(SOUTH, "primary");
		Leg west = standardLeg(WEST, "residential");
		NodeContext node = node(false, north, east, southLow, southHigh, west);
		JunctionConflictModel model = vulnerableModel();

		MovementCost inner = model.calculateMovementCost(node, southLow, west);
		assertEquals(MovementType.INNER_TURN, inner.getMovementType());
		assertEquals(1, inner.getLaneConflicts());
		assertEquals(15.811388300841896, inner.getEffectiveLaneConflicts(), DELTA);
		assertEquals(474.3416490252569, inner.getLaneConflictSeconds(), DELTA);
	}

	@Test
	public void testMixedHighwayMergesUseIncomingAndOutgoingMultipliers() {
		Leg north = standardLeg(NORTH, "residential");
		Leg east = standardLeg(EAST, "residential");
		Leg south = standardLegProtected(SOUTH, "primary");
		Leg west = standardLeg(WEST, "secondary");
		NodeContext node = node(false, north, east, south, west);
		JunctionConflictModel model = vulnerableModel();

		MovementCost inner = model.calculateMovementCost(node, south, west);
		assertEquals(MovementType.INNER_TURN, inner.getMovementType());
		assertEquals(1, inner.getLaneConflicts());
		assertEquals(7.0710678118654755, inner.getEffectiveLaneConflicts(), DELTA);
		assertEquals(212.13203435596427, inner.getLaneConflictSeconds(), DELTA);
		assertEquals(3, inner.getApproachLaneMerges());
		assertEquals(2, inner.getOutgoingLaneMerges());
		assertEquals(5, inner.getLaneMerges());
		assertEquals(3800, inner.getLaneMergeSeconds(), DELTA);
		assertEquals(4012.132034355964, inner.getTotalSeconds(), DELTA);
	}

	@Test
	public void testOuterTurnConflictUsesGeometricMeanOfInnerAndDestination() {
		Leg north = standardLeg(NORTH, "residential");
		Leg east = standardLeg(EAST, "residential");
		Leg south = standardLeg(SOUTH, "residential");
		Leg west = standardLeg(WEST, "primary");
		JunctionConflictModel model = vulnerableModel();

		MovementCost outer = model.calculateMovementCost(node(false, north, east, south, west), south, east);
		assertEquals(MovementType.OUTER_TURN, outer.getMovementType());
		assertEquals(1, outer.getLaneConflicts());
		assertEquals(7.0710678118654755, outer.getEffectiveLaneConflicts(), DELTA);
		assertEquals(212.13203435596427, outer.getLaneConflictSeconds(), DELTA);
		assertEquals(1, outer.getLaneMerges());
		assertEquals(20, outer.getLaneMergeSeconds(), DELTA);
		assertEquals(232.13203435596427, outer.getTotalSeconds(), DELTA);

		Leg westSplit = standardLeg(WEST, "secondary");
		MovementCost splitOuter = model.calculateMovementCost(
				node(false, north, east, south, west, westSplit), south, east);
		assertEquals(2, splitOuter.getLaneConflicts());
		assertEquals(11.543203766865055, splitOuter.getEffectiveLaneConflicts(), DELTA);
		assertEquals(346.29611300595167, splitOuter.getLaneConflictSeconds(), DELTA);
		assertEquals(366.29611300595167, splitOuter.getTotalSeconds(), DELTA);
	}

	@Test
	public void testUTurnConflictsUseBackDestinationHighwayMultiplier() {
		Leg north = standardLeg(NORTH, "residential");
		Leg east = standardLeg(EAST, "residential");
		Leg south = standardLeg(SOUTH, "primary");
		Leg west = standardLeg(WEST, "residential");
		NodeContext node = node(false, north, east, south, west);
		JunctionConflictModel model = vulnerableModel();

		MovementCost uTurn = model.calculateMovementCost(node, south, south);
		assertEquals(MovementType.UTURN, uTurn.getMovementType());
		assertEquals(3, uTurn.getLaneConflicts());
		assertEquals(15.142135623730951, uTurn.getEffectiveLaneConflicts(), DELTA);
		assertEquals(454.26406871192853, uTurn.getLaneConflictSeconds(), DELTA);
		assertEquals(3, uTurn.getApproachLaneMerges());
		assertEquals(2, uTurn.getOutgoingLaneMerges());
		assertEquals(5, uTurn.getLaneMerges());
		assertEquals(5000, uTurn.getLaneMergeSeconds(), DELTA);
		assertEquals(5454.264068711928, uTurn.getTotalSeconds(), DELTA);
	}

	@Test
	public void testHighwayOverridesChangeWeightedCostsButNotRawCounts() {
		Map<String, Double> overrides = new HashMap<>();
		overrides.put("tertiary", 100.0);
		overrides.put("residential", 7.0);
		JunctionConflictModel defaults = vulnerableModel();
		JunctionConflictModel overridden = new JunctionConflictModel(
				new JunctionConflictConfiguration(30, 20, Collections.emptySet(), true, true,
						overrides, 3.0, 20.0));
		Leg north = new Leg(NORTH, 3, 3, true, "Left|Through|Right", false, "tertiary", true);
		Leg east = new Leg(EAST, 3, 3, true, "Left|Through|Right", false, "residential", false);
		Leg south = new Leg(SOUTH, 3, 3, true, "Left|Through|Right", true, "residential", false);
		Leg west = new Leg(WEST, 3, 3, true, "Left|Through|Right", false, "residential", false);
		NodeContext node = node(false, north, east, south, west);

		MovementCost base = defaults.calculateMovementCost(node, south, north);
		MovementCost custom = overridden.calculateMovementCost(node, south, north);
		assertEquals(base.getLaneConflicts(), custom.getLaneConflicts());
		assertEquals(base.getLaneMerges(), custom.getLaneMerges());
		assertEquals(2, custom.getLaneConflicts());
		assertEquals(3, custom.getLaneMerges());
		assertEquals(120.0,
				overridden.getConfiguration().getHighwayCostMultiplier("tertiary", true), DELTA);
		assertEquals(7.0,
				overridden.getConfiguration().getHighwayCostMultiplier("residential", false), DELTA);
		assertTrue(custom.getEffectiveLaneConflicts() > base.getEffectiveLaneConflicts());
		assertEquals(2.0 * Math.sqrt(120.0 * 7.0), custom.getEffectiveLaneConflicts(), DELTA);
		assertEquals(2680.0, custom.getLaneMergeSeconds(), DELTA);
		assertEquals(custom.getEffectiveLaneConflicts() * 30.0 + 2680.0,
				custom.getTotalSeconds(), DELTA);
	}

	@Test
	public void testLegacyMotorCostsIgnoreHighwayMultipliers() {
		JunctionConflictModel model = model(30, 20, Collections.emptySet());
		Leg northPrimary = standardLeg(NORTH, "primary");
		Leg eastPrimary = standardLeg(EAST, "primary");
		Leg southPrimary = standardLeg(SOUTH, "primary");
		Leg westPrimary = standardLeg(WEST, "primary");
		MovementCost primary = model.calculateMovementCost(
				node(false, northPrimary, eastPrimary, southPrimary, westPrimary), southPrimary, northPrimary);
		assertEquals(6, primary.getLaneConflicts());
		assertEquals(6.0, primary.getEffectiveLaneConflicts(), DELTA);
		assertEquals(180, primary.getLaneConflictSeconds(), DELTA);
		assertEquals(1, primary.getLaneMerges());
		assertEquals(20, primary.getLaneMergeSeconds(), DELTA);
		assertEquals(200, primary.getTotalSeconds(), DELTA);

		Leg northResidential = standardLeg(NORTH, "residential");
		Leg eastResidential = standardLeg(EAST, "residential");
		Leg southResidential = standardLeg(SOUTH, "residential");
		Leg westResidential = standardLeg(WEST, "residential");
		MovementCost residential = model.calculateMovementCost(
				node(false, northResidential, eastResidential, southResidential, westResidential),
				southResidential, northResidential);
		assertEquals(primary.getLaneConflicts(), residential.getLaneConflicts());
		assertEquals(primary.getEffectiveLaneConflicts(), residential.getEffectiveLaneConflicts(), DELTA);
		assertEquals(primary.getTotalSeconds(), residential.getTotalSeconds(), DELTA);
	}

	private static Leg copyLegWithProtection(Leg source, boolean protectedApproach) {
		return new Leg(source.getRoadId(), source.getNodePointIndex(), source.getOtherPointIndex(),
				source.getBearing(), source.getIncomingLanes(), source.getOutgoingLanes(), source.isMotor(),
				source.getIncomingTurnLanes(), protectedApproach, source.getHighway());
	}

	private static MovementCost calculateWithIncomingProtection(JunctionConflictModel model, boolean leftSide,
			Leg[] template, int incomingIndex, int outgoingIndex, boolean protectedApproach) {
		Leg[] legs = new Leg[template.length];
		for (int i = 0; i < template.length; i++) {
			legs[i] = i == incomingIndex ? copyLegWithProtection(template[i], protectedApproach)
					: template[i];
		}
		NodeContext node = node(leftSide, legs);
		return model.calculateMovementCost(node, legs[incomingIndex], legs[outgoingIndex]);
	}

	private static void assertUnprotectedSuperset(JunctionConflictModel model, String label,
			boolean leftSide, Leg[] legs, int incomingIndex, int straightOut, int innerOut, int outerOut,
			int uturnOut) {
		int[] outIndices = { straightOut, innerOut, outerOut, uturnOut };
		String[] names = { "straight", "inner", "outer", "uturn" };
		for (int i = 0; i < outIndices.length; i++) {
			if (outIndices[i] < 0) {
				continue;
			}
			MovementCost unprotected = calculateWithIncomingProtection(model, leftSide, legs, incomingIndex,
					outIndices[i], false);
			MovementCost protectedCost = calculateWithIncomingProtection(model, leftSide, legs,
					incomingIndex, outIndices[i], true);
			assertTrue(label + " " + names[i] + " unprotected conflicts should be >= protected",
					unprotected.getLaneConflicts() >= protectedCost.getLaneConflicts());
		}
	}

	@Test
	public void testUnprotectedConflictsAreSupersetOfProtected() {
		JunctionConflictModel model = vulnerableModel();
		Leg[] standard = { standardLeg(NORTH), standardLeg(EAST), standardLeg(SOUTH),
				standardLeg(WEST) };
		assertUnprotectedSuperset(model, "standard", false, standard, 2, 0, 3, 1, 2);
		assertUnprotectedSuperset(model, "standard left-hand", true, standard, 2, 0, 1, 3, 2);

		Leg[] tJunction = { standardLeg(EAST), standardLeg(SOUTH), standardLeg(WEST) };
		assertUnprotectedSuperset(model, "T-junction", false, tJunction, 1, -1, 2, 0, 1);

		Leg[] split = {
				standardLeg(NORTH),
				leg(EAST, 0, 3, "Left|Through|Right", false),
				standardLeg(SOUTH),
				standardLeg(WEST) };
		assertUnprotectedSuperset(model, "one-way split", false, split, 2, 0, 3, 1, 2);

		Leg[] nonMotorSides = {
				standardLeg(NORTH),
				nonMotorLeg(EAST, 3, 3, false),
				standardLeg(SOUTH),
				nonMotorLeg(WEST, 3, 3, false) };
		assertUnprotectedSuperset(model, "non-motor sides", false, nonMotorSides, 2, 0, 3, 1, 2);

		Leg[] nonMotorBack = {
				standardLeg(NORTH),
				standardLeg(EAST),
				nonMotorLeg(SOUTH, 1, 1, false),
				standardLeg(WEST) };
		assertUnprotectedSuperset(model, "non-motor back", false, nonMotorBack, 2, 0, 3, 1, 2);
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
