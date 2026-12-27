package net.osmand.shared.compat;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.junit.Test;

import net.osmand.router.JunctionConflictModel.MovementCost;
import net.osmand.router.JunctionConflictModel.NodeContext;

public class JunctionConflictModelCompatTest {

	private static final double NORTH = 0;
	private static final double EAST = Math.PI / 2;
	private static final double SOUTH = Math.PI;
	private static final double WEST = -Math.PI / 2;
	private static final double DELTA = 1e-6;

	private static net.osmand.router.JunctionConflictModel javaModel() {
		return new net.osmand.router.JunctionConflictModel(
				new net.osmand.router.JunctionConflictConfiguration(30, 20, Collections.emptySet()));
	}

	private static net.osmand.shared.routing.JunctionConflictModel sharedModel() {
		return new net.osmand.shared.routing.JunctionConflictModel(
				new net.osmand.shared.routing.JunctionConflictConfiguration(30.0, 20.0, Collections.emptySet()));
	}

	private static net.osmand.router.JunctionConflictModel.Leg javaLeg(double bearing, int incoming, int outgoing,
			boolean motor, boolean protectedApproach) {
		return new net.osmand.router.JunctionConflictModel.Leg(bearing, incoming, outgoing, motor, null,
				protectedApproach);
	}

	private static net.osmand.shared.routing.JunctionConflictModel.Leg sharedLeg(double bearing, int incoming,
			int outgoing, boolean motor, boolean protectedApproach) {
		return new net.osmand.shared.routing.JunctionConflictModel.Leg(bearing, incoming, outgoing, motor, null,
				protectedApproach);
	}

	private void assertSameCost(String label, List<double[]> legSpecs, int incomingIndex, int outgoingIndex) {
		net.osmand.router.JunctionConflictModel.Leg[] javaLegs = new net.osmand.router.JunctionConflictModel.Leg[legSpecs
				.size()];
		net.osmand.shared.routing.JunctionConflictModel.Leg[] sharedLegs = new net.osmand.shared.routing.JunctionConflictModel.Leg[legSpecs
				.size()];
		for (int i = 0; i < legSpecs.size(); i++) {
			double[] spec = legSpecs.get(i);
			boolean motor = spec[3] != 0;
			boolean protectedApproach = spec[4] != 0;
			javaLegs[i] = javaLeg(spec[0], (int) spec[1], (int) spec[2], motor, protectedApproach);
			sharedLegs[i] = sharedLeg(spec[0], (int) spec[1], (int) spec[2], motor, protectedApproach);
		}
		NodeContext javaNode = new NodeContext(Arrays.asList(javaLegs), false);
		MovementCost javaCost = javaModel().calculateMovementCost(javaNode, javaLegs[incomingIndex],
				javaLegs[outgoingIndex]);
		net.osmand.shared.routing.JunctionConflictModel.NodeContext sharedNode =
				new net.osmand.shared.routing.JunctionConflictModel.NodeContext(Arrays.asList(sharedLegs), false);
		net.osmand.shared.routing.JunctionConflictModel.MovementCost sharedCost = sharedModel()
				.calculateMovementCost(sharedNode, sharedLegs[incomingIndex], sharedLegs[outgoingIndex]);

		assertEquals(label + " laneConflicts", javaCost.getLaneConflicts(), sharedCost.getLaneConflicts());
		assertEquals(label + " laneMerges", javaCost.getLaneMerges(), sharedCost.getLaneMerges());
		assertEquals(label + " totalSeconds", javaCost.getTotalSeconds(), sharedCost.getTotalSeconds(), DELTA);
	}

	private static double[] spec(double bearing, int incoming, int outgoing, boolean motor, boolean protectedApproach) {
		return new double[] { bearing, incoming, outgoing, motor ? 1 : 0, protectedApproach ? 1 : 0 };
	}

	private MovementCost assertSameVulnerableCost(String label, List<double[]> legSpecs, int incomingIndex,
			int outgoingIndex) {
		net.osmand.router.JunctionConflictModel.Leg[] javaLegs = new net.osmand.router.JunctionConflictModel.Leg[legSpecs
				.size()];
		net.osmand.shared.routing.JunctionConflictModel.Leg[] sharedLegs = new net.osmand.shared.routing.JunctionConflictModel.Leg[legSpecs
				.size()];
		for (int i = 0; i < legSpecs.size(); i++) {
			double[] spec = legSpecs.get(i);
			boolean motor = spec[3] != 0;
			boolean vehicleSignal = spec[4] != 0;
			boolean crossingSignal = spec[5] != 0;
			javaLegs[i] = new net.osmand.router.JunctionConflictModel.Leg(spec[0], (int) spec[1], (int) spec[2],
					motor, null, vehicleSignal, crossingSignal);
			sharedLegs[i] = new net.osmand.shared.routing.JunctionConflictModel.Leg(spec[0], (int) spec[1],
					(int) spec[2], motor, null, vehicleSignal, crossingSignal);
		}
		net.osmand.router.JunctionConflictModel javaModel = new net.osmand.router.JunctionConflictModel(
				new net.osmand.router.JunctionConflictConfiguration(30, 20, Collections.emptySet(), true, true));
		net.osmand.shared.routing.JunctionConflictModel sharedModel =
				new net.osmand.shared.routing.JunctionConflictModel(
						new net.osmand.shared.routing.JunctionConflictConfiguration(30.0, 20.0,
								Collections.emptySet(), true, true));
		NodeContext javaNode = new NodeContext(Arrays.asList(javaLegs), false);
		MovementCost javaCost = javaModel.calculateMovementCost(javaNode, javaLegs[incomingIndex],
				javaLegs[outgoingIndex]);
		net.osmand.shared.routing.JunctionConflictModel.NodeContext sharedNode =
				new net.osmand.shared.routing.JunctionConflictModel.NodeContext(Arrays.asList(sharedLegs), false);
		net.osmand.shared.routing.JunctionConflictModel.MovementCost sharedCost = sharedModel
				.calculateMovementCost(sharedNode, sharedLegs[incomingIndex], sharedLegs[outgoingIndex]);

		assertEquals(label + " laneConflicts", javaCost.getLaneConflicts(), sharedCost.getLaneConflicts());
		assertEquals(label + " effectiveLaneConflicts", javaCost.getEffectiveLaneConflicts(),
				sharedCost.getEffectiveLaneConflicts(), DELTA);
		assertEquals(label + " laneMerges", javaCost.getLaneMerges(), sharedCost.getLaneMerges());
		assertEquals(label + " totalSeconds", javaCost.getTotalSeconds(), sharedCost.getTotalSeconds(), DELTA);
		return javaCost;
	}

	private static double[] vulnerableSpec(double bearing, int incoming, int outgoing, boolean motor,
			boolean vehicleSignal, boolean crossingSignal) {
		return new double[] { bearing, incoming, outgoing, motor ? 1 : 0, vehicleSignal ? 1 : 0,
				crossingSignal ? 1 : 0 };
	}

	@Test
	public void testVulnerableMovementCostsMatchBetweenJavaAndShared() {
		assertSameVulnerableCost("signalized crossing", Arrays.asList(
				vulnerableSpec(NORTH, 0, 1, true, false, false),
				vulnerableSpec(EAST, 1, 1, false, false, false),
				vulnerableSpec(SOUTH, 1, 0, true, false, false),
				vulnerableSpec(WEST, 1, 1, false, false, true)), 3, 1);

		MovementCost forbiddenTrailTurn = assertSameVulnerableCost("protected trail to road inner turn forbidden",
				Arrays.asList(
						vulnerableSpec(NORTH, 1, 0, true, false, false),
						vulnerableSpec(EAST, 1, 1, false, false, true),
						vulnerableSpec(SOUTH, 0, 2, true, false, false),
						vulnerableSpec(WEST, 1, 1, false, false, false)), 1, 2);
		assertTrue(Double.isInfinite(forbiddenTrailTurn.getTotalSeconds()));

		MovementCost protectedCrossing = assertSameVulnerableCost("protected non-motor straight crossing",
				Arrays.asList(
						vulnerableSpec(NORTH, 3, 3, true, false, false),
						vulnerableSpec(EAST, 1, 1, false, false, false),
						vulnerableSpec(SOUTH, 3, 3, true, false, false),
						vulnerableSpec(WEST, 1, 1, false, false, true)), 3, 1);
		assertEquals(2, protectedCrossing.getLaneConflicts());
		assertEquals(2.0, protectedCrossing.getEffectiveLaneConflicts(), DELTA);
		assertEquals(60, protectedCrossing.getTotalSeconds(), DELTA);

		String[] crossingTurnLanes = { "Left|Through|Right", "Left|Through|Right", "Left|Through|Right",
				"Left|Through|Right" };
		List<double[]> crossingTurnSpecs = Arrays.asList(
				vulnerableSpec(NORTH, 1, 1, false, false, false),
				vulnerableSpec(EAST, 3, 3, true, false, false),
				vulnerableSpec(SOUTH, 1, 1, false, false, false),
				vulnerableSpec(WEST, 3, 3, true, false, false));
		String[] residentialHighways = { null, "residential", null, "residential" };
		assertEquals(1.0, assertSameVulnerableCostWithTurnLanesAndHighways(
				"unprotected residential crossing outer turn", false, crossingTurnLanes, residentialHighways,
				crossingTurnSpecs, 2, 1), DELTA);
		String[] tertiaryHighways = { null, "tertiary", null, "tertiary" };
		assertEquals(0.0, assertSameVulnerableCostWithTurnLanesAndHighways(
				"unprotected tertiary crossing outer turn forbidden", false, crossingTurnLanes, tertiaryHighways,
				crossingTurnSpecs, 2, 1), DELTA);
		List<double[]> protectedCrossingTurnSpecs = Arrays.asList(
				vulnerableSpec(NORTH, 1, 1, false, false, false),
				vulnerableSpec(EAST, 3, 3, true, false, false),
				vulnerableSpec(SOUTH, 1, 1, false, false, true),
				vulnerableSpec(WEST, 3, 3, true, false, false));
		assertEquals(0.0, assertSameVulnerableCostWithTurnLanesAndHighways(
				"protected residential crossing outer turn forbidden", false, crossingTurnLanes,
				residentialHighways, protectedCrossingTurnSpecs, 2, 1), DELTA);

		assertSameVulnerableCost("protected left on multi-lane road", Arrays.asList(
				vulnerableSpec(NORTH, 3, 3, true, false, false),
				vulnerableSpec(EAST, 1, 1, true, false, false),
				vulnerableSpec(SOUTH, 3, 3, true, true, false),
				vulnerableSpec(WEST, 2, 2, true, false, false)), 2, 3);
	}

	private int assertSameVulnerableCostWithTurnLanes(String label, boolean leftSide, String[] turnLanes,
			List<double[]> legSpecs, int incomingIndex, int outgoingIndex) {
		net.osmand.router.JunctionConflictModel.Leg[] javaLegs = new net.osmand.router.JunctionConflictModel.Leg[legSpecs
				.size()];
		net.osmand.shared.routing.JunctionConflictModel.Leg[] sharedLegs = new net.osmand.shared.routing.JunctionConflictModel.Leg[legSpecs
				.size()];
		for (int i = 0; i < legSpecs.size(); i++) {
			double[] spec = legSpecs.get(i);
			boolean motor = spec[3] != 0;
			boolean vehicleSignal = spec[4] != 0;
			boolean crossingSignal = spec[5] != 0;
			javaLegs[i] = new net.osmand.router.JunctionConflictModel.Leg(spec[0], (int) spec[1], (int) spec[2],
					motor, turnLanes[i], vehicleSignal, crossingSignal);
			sharedLegs[i] = new net.osmand.shared.routing.JunctionConflictModel.Leg(spec[0], (int) spec[1],
					(int) spec[2], motor, turnLanes[i], vehicleSignal, crossingSignal);
		}
		net.osmand.router.JunctionConflictModel javaModel = new net.osmand.router.JunctionConflictModel(
				new net.osmand.router.JunctionConflictConfiguration(30, 20, Collections.emptySet(), true, true));
		net.osmand.shared.routing.JunctionConflictModel sharedModel =
				new net.osmand.shared.routing.JunctionConflictModel(
						new net.osmand.shared.routing.JunctionConflictConfiguration(30.0, 20.0,
								Collections.emptySet(), true, true));
		NodeContext javaNode = new NodeContext(Arrays.asList(javaLegs), leftSide);
		MovementCost javaCost = javaModel.calculateMovementCost(javaNode, javaLegs[incomingIndex],
				javaLegs[outgoingIndex]);
		net.osmand.shared.routing.JunctionConflictModel.NodeContext sharedNode =
				new net.osmand.shared.routing.JunctionConflictModel.NodeContext(Arrays.asList(sharedLegs), leftSide);
		net.osmand.shared.routing.JunctionConflictModel.MovementCost sharedCost = sharedModel
				.calculateMovementCost(sharedNode, sharedLegs[incomingIndex], sharedLegs[outgoingIndex]);

		assertEquals(label + " laneConflicts", javaCost.getLaneConflicts(), sharedCost.getLaneConflicts());
		assertEquals(label + " approachLaneMerges", javaCost.getApproachLaneMerges(),
				sharedCost.getApproachLaneMerges());
		assertEquals(label + " outgoingLaneMerges", javaCost.getOutgoingLaneMerges(),
				sharedCost.getOutgoingLaneMerges());
		assertEquals(label + " totalSeconds", javaCost.getTotalSeconds(), sharedCost.getTotalSeconds(), DELTA);
		return javaCost.getLaneConflicts();
	}

	private double assertSameVulnerableCostWithTurnLanesAndHighways(String label, boolean leftSide,
			String[] turnLanes, String[] highways, List<double[]> legSpecs, int incomingIndex,
			int outgoingIndex) {
		net.osmand.router.JunctionConflictModel.Leg[] javaLegs = new net.osmand.router.JunctionConflictModel.Leg[legSpecs
				.size()];
		net.osmand.shared.routing.JunctionConflictModel.Leg[] sharedLegs = new net.osmand.shared.routing.JunctionConflictModel.Leg[legSpecs
				.size()];
		for (int i = 0; i < legSpecs.size(); i++) {
			double[] spec = legSpecs.get(i);
			boolean motor = spec[3] != 0;
			boolean vehicleSignal = spec[4] != 0;
			boolean crossingSignal = spec[5] != 0;
			javaLegs[i] = new net.osmand.router.JunctionConflictModel.Leg(spec[0], (int) spec[1], (int) spec[2],
					motor, turnLanes[i], vehicleSignal, crossingSignal, highways[i]);
			sharedLegs[i] = new net.osmand.shared.routing.JunctionConflictModel.Leg(spec[0], (int) spec[1],
					(int) spec[2], motor, turnLanes[i], vehicleSignal, crossingSignal, highways[i]);
		}
		net.osmand.router.JunctionConflictModel javaModel = new net.osmand.router.JunctionConflictModel(
				new net.osmand.router.JunctionConflictConfiguration(30, 20, Collections.emptySet(), true, true));
		net.osmand.shared.routing.JunctionConflictModel sharedModel =
				new net.osmand.shared.routing.JunctionConflictModel(
						new net.osmand.shared.routing.JunctionConflictConfiguration(30.0, 20.0,
								Collections.emptySet(), true, true));
		NodeContext javaNode = new NodeContext(Arrays.asList(javaLegs), leftSide);
		MovementCost javaCost = javaModel.calculateMovementCost(javaNode, javaLegs[incomingIndex],
				javaLegs[outgoingIndex]);
		net.osmand.shared.routing.JunctionConflictModel.NodeContext sharedNode =
				new net.osmand.shared.routing.JunctionConflictModel.NodeContext(Arrays.asList(sharedLegs), leftSide);
		net.osmand.shared.routing.JunctionConflictModel.MovementCost sharedCost = sharedModel
				.calculateMovementCost(sharedNode, sharedLegs[incomingIndex], sharedLegs[outgoingIndex]);

		assertEquals(label + " laneConflicts", javaCost.getLaneConflicts(), sharedCost.getLaneConflicts());
		assertEquals(label + " effectiveLaneConflicts", javaCost.getEffectiveLaneConflicts(),
				sharedCost.getEffectiveLaneConflicts(), DELTA);
		assertEquals(label + " approachLaneMerges", javaCost.getApproachLaneMerges(),
				sharedCost.getApproachLaneMerges());
		assertEquals(label + " outgoingLaneMerges", javaCost.getOutgoingLaneMerges(),
				sharedCost.getOutgoingLaneMerges());
		assertEquals(label + " laneConflictSeconds", javaCost.getLaneConflictSeconds(),
				sharedCost.getLaneConflictSeconds(), DELTA);
		assertEquals(label + " laneMergeSeconds", javaCost.getLaneMergeSeconds(),
				sharedCost.getLaneMergeSeconds(), DELTA);
		assertEquals(label + " totalSeconds", javaCost.getTotalSeconds(), sharedCost.getTotalSeconds(), DELTA);
		return javaCost.getEffectiveLaneConflicts();
	}

	@Test
	public void testHighwayWeightedCostsMatchBetweenJavaAndShared() {
		String[] turnLanes = { "Left|Through|Right", "Left|Through|Right", "Left|Through|Right",
				"Left|Through|Right" };
		String[] highways = { "tertiary_link", "secondary_link", "residential", "primary_link" };
		List<double[]> protectedSpecs = Arrays.asList(
				vulnerableSpec(NORTH, 3, 3, true, false, false),
				vulnerableSpec(EAST, 3, 3, true, false, false),
				vulnerableSpec(SOUTH, 3, 3, true, true, false),
				vulnerableSpec(WEST, 3, 3, true, false, false));
		List<double[]> unprotectedSpecs = Arrays.asList(
				vulnerableSpec(NORTH, 3, 3, true, false, false),
				vulnerableSpec(EAST, 3, 3, true, false, false),
				vulnerableSpec(SOUTH, 3, 3, true, false, false),
				vulnerableSpec(WEST, 3, 3, true, false, false));

		assertEquals(20.0, assertSameVulnerableCostWithTurnLanesAndHighways("protected straight", false,
				turnLanes, highways, protectedSpecs, 2, 0), DELTA);
		assertEquals(168.49242404917498, assertSameVulnerableCostWithTurnLanesAndHighways("unprotected straight", false,
				turnLanes, highways, unprotectedSpecs, 2, 0), DELTA);
		assertEquals(179.7056274847714, assertSameVulnerableCostWithTurnLanesAndHighways("left-hand unprotected straight",
				true, turnLanes, highways, unprotectedSpecs, 2, 0), DELTA);
		assertEquals(1.4142135623730951, assertSameVulnerableCostWithTurnLanesAndHighways("protected inner", false,
				turnLanes, highways, protectedSpecs, 2, 3), DELTA);
		assertEquals(86.26702730475881, assertSameVulnerableCostWithTurnLanesAndHighways("unprotected inner", false,
				turnLanes, highways, unprotectedSpecs, 2, 3), DELTA);
		assertEquals(0.0, assertSameVulnerableCostWithTurnLanesAndHighways("protected outer", false,
				turnLanes, highways, protectedSpecs, 2, 1), DELTA);
		assertEquals(70.71067811865476, assertSameVulnerableCostWithTurnLanesAndHighways("unprotected outer", false,
				turnLanes, highways, unprotectedSpecs, 2, 1), DELTA);
		assertEquals(8.485281374238571, assertSameVulnerableCostWithTurnLanesAndHighways("protected uturn", false,
				turnLanes, highways, protectedSpecs, 2, 2), DELTA);
		assertEquals(79.19595949289332, assertSameVulnerableCostWithTurnLanesAndHighways("unprotected uturn", false,
				turnLanes, highways, unprotectedSpecs, 2, 2), DELTA);
	}

	private void assertVulnerableSupersetWithTurnLanes(String label, boolean leftSide, String[] turnLanes,
			List<double[]> legSpecs, int incomingIndex, int straightOut, int innerOut, int outerOut,
			int uturnOut) {
		int[] outIndices = { straightOut, innerOut, outerOut, uturnOut };
		String[] names = { "straight", "inner", "outer", "uturn" };
		for (int i = 0; i < outIndices.length; i++) {
			if (outIndices[i] < 0) {
				continue;
			}
			List<double[]> protectedSpecs = new ArrayList<>(legSpecs);
			List<double[]> unprotectedSpecs = new ArrayList<>(legSpecs);
			double[] protectedIncoming = legSpecs.get(incomingIndex).clone();
			protectedIncoming[4] = 1;
			protectedIncoming[5] = 0;
			double[] unprotectedIncoming = legSpecs.get(incomingIndex).clone();
			unprotectedIncoming[4] = 0;
			unprotectedIncoming[5] = 0;
			protectedSpecs.set(incomingIndex, protectedIncoming);
			unprotectedSpecs.set(incomingIndex, unprotectedIncoming);
			int protectedLanes = assertSameVulnerableCostWithTurnLanes(
					label + " " + names[i] + " protected", leftSide, turnLanes, protectedSpecs,
					incomingIndex, outIndices[i]);
			int unprotectedLanes = assertSameVulnerableCostWithTurnLanes(
					label + " " + names[i] + " unprotected", leftSide, turnLanes, unprotectedSpecs,
					incomingIndex, outIndices[i]);
			assertTrue(label + " " + names[i] + " unprotected conflicts should be >= protected",
					unprotectedLanes >= protectedLanes);
		}
	}

	@Test
	public void testUnprotectedConflictSupersetAndParity() {
		String[] fourWayTurnLanes = { "Left|Through|Right", "Left|Through|Right", "Left|Through|Right",
				"Left|Through|Right" };
		List<double[]> fourWaySpecs = Arrays.asList(
				vulnerableSpec(NORTH, 3, 3, true, false, false),
				vulnerableSpec(EAST, 3, 3, true, false, false),
				vulnerableSpec(SOUTH, 3, 3, true, false, false),
				vulnerableSpec(WEST, 3, 3, true, false, false));
		assertVulnerableSupersetWithTurnLanes("four-way", false, fourWayTurnLanes, fourWaySpecs, 2,
				0, 3, 1, 2);
		assertVulnerableSupersetWithTurnLanes("four-way left-hand", true, fourWayTurnLanes, fourWaySpecs,
				2, 0, 1, 3, 2);

		String[] tJunctionTurnLanes = { "Left|Through|Right", "Left|Through|Right", "Left|Through|Right" };
		List<double[]> tJunctionSpecs = Arrays.asList(
				vulnerableSpec(EAST, 3, 3, true, false, false),
				vulnerableSpec(SOUTH, 3, 3, true, false, false),
				vulnerableSpec(WEST, 3, 3, true, false, false));
		assertVulnerableSupersetWithTurnLanes("T-junction", false, tJunctionTurnLanes, tJunctionSpecs, 1,
				-1, 2, 0, 1);

		String[] fourWayNonMotorSides = { "Left|Through|Right", "Left|Through|Right",
				"Left|Through|Right", "Left|Through|Right" };
		List<double[]> nonMotorSidesSpecs = Arrays.asList(
				vulnerableSpec(NORTH, 3, 3, true, false, false),
				vulnerableSpec(EAST, 3, 3, false, false, false),
				vulnerableSpec(SOUTH, 3, 3, true, false, false),
				vulnerableSpec(WEST, 3, 3, false, false, false));
		assertVulnerableSupersetWithTurnLanes("non-motor sides", false, fourWayNonMotorSides,
				nonMotorSidesSpecs, 2, 0, 3, 1, 2);

		String[] splitTurnLanes = { "Left|Through|Right", "Left|Through|Right", "Left|Through|Right",
				"Left|Through|Right" };
		List<double[]> splitSpecs = Arrays.asList(
				vulnerableSpec(NORTH, 3, 3, true, false, false),
				vulnerableSpec(EAST, 0, 3, true, false, false),
				vulnerableSpec(SOUTH, 3, 3, true, false, false),
				vulnerableSpec(WEST, 3, 3, true, false, false));
		assertVulnerableSupersetWithTurnLanes("one-way split", false, splitTurnLanes, splitSpecs, 2,
				0, 3, 1, 2);
	}

	@Test
	public void testStandardThreeLaneAndLeftSideCostsMatchBetweenJavaAndShared() {
		String[] turnLanes = { "Left|Through|Right", "Left|Through|Right", "Left|Through|Right",
				"Left|Through|Right" };
		List<double[]> specs = Arrays.asList(
				vulnerableSpec(NORTH, 3, 3, true, false, false),
				vulnerableSpec(EAST, 3, 3, true, false, false),
				vulnerableSpec(SOUTH, 3, 3, true, true, false),
				vulnerableSpec(WEST, 3, 3, true, false, false));
		assertSameVulnerableCostWithTurnLanes("standard 3-lane protected straight", false, turnLanes, specs, 2, 0);
		assertSameVulnerableCostWithTurnLanes("standard 3-lane protected inner", false, turnLanes, specs, 2, 3);
		assertSameVulnerableCostWithTurnLanes("standard 3-lane protected outer", false, turnLanes, specs, 2, 1);
		assertSameVulnerableCostWithTurnLanes("standard 3-lane left-hand straight", true, turnLanes, specs, 2, 0);

		List<double[]> unprotectedSpecs = Arrays.asList(
				vulnerableSpec(NORTH, 3, 3, true, false, false),
				vulnerableSpec(EAST, 3, 3, true, false, false),
				vulnerableSpec(SOUTH, 3, 3, true, false, false),
				vulnerableSpec(WEST, 3, 3, true, false, false));
		assertSameVulnerableCostWithTurnLanes("standard 3-lane unprotected outer", false, turnLanes,
				unprotectedSpecs, 2, 1);
		assertSameVulnerableCostWithTurnLanes("standard 3-lane left-hand unprotected outer", true, turnLanes,
				unprotectedSpecs, 2, 3);
	}

	@Test
	public void testCrossingMovementCostsMatchBetweenJavaAndShared() {
		assertSameCost("straight non-motor", Arrays.asList(
				spec(NORTH, 2, 2, true, false),
				spec(EAST, 1, 1, false, false),
				spec(SOUTH, 3, 3, true, false),
				spec(WEST, 1, 1, false, true)), 3, 1);

		assertSameCost("inner from non-motor", Arrays.asList(
				spec(NORTH, 1, 1, true, false),
				spec(EAST, 1, 1, false, false),
				spec(SOUTH, 2, 2, true, false),
				spec(WEST, 1, 1, false, true)), 3, 0);

		assertSameCost("inner motor to non-motor", Arrays.asList(
				spec(NORTH, 1, 1, false, false),
				spec(EAST, 2, 2, true, false),
				spec(SOUTH, 1, 1, false, false),
				spec(WEST, 1, 1, true, true)), 3, 0);

		assertSameCost("outer motor to non-motor", Arrays.asList(
				spec(NORTH, 1, 1, false, false),
				spec(EAST, 2, 2, true, false),
				spec(SOUTH, 1, 1, false, false),
				spec(WEST, 1, 1, true, true)), 3, 2);
	}
	@Test
	public void testProtectedBikeLaneCostsMatchBetweenJavaAndShared() {
		String turnLanes = "Left|Through|Right";
		net.osmand.router.JunctionConflictModel.Leg javaNorth = new net.osmand.router.JunctionConflictModel.Leg(
				NORTH, 3, 3, true, turnLanes, false, "tertiary", true);
		net.osmand.router.JunctionConflictModel.Leg javaEast = new net.osmand.router.JunctionConflictModel.Leg(
				EAST, 3, 3, true, turnLanes, false, "residential", false);
		net.osmand.router.JunctionConflictModel.Leg javaSouth = new net.osmand.router.JunctionConflictModel.Leg(
				SOUTH, 3, 3, true, turnLanes, true, "residential", false);
		net.osmand.router.JunctionConflictModel.Leg javaWest = new net.osmand.router.JunctionConflictModel.Leg(
				WEST, 3, 3, true, turnLanes, false, "residential", false);

		net.osmand.shared.routing.JunctionConflictModel.Leg sharedNorth =
				new net.osmand.shared.routing.JunctionConflictModel.Leg(
						NORTH, 3, 3, true, turnLanes, false, "tertiary", true);
		net.osmand.shared.routing.JunctionConflictModel.Leg sharedEast =
				new net.osmand.shared.routing.JunctionConflictModel.Leg(
						EAST, 3, 3, true, turnLanes, false, "residential", false);
		net.osmand.shared.routing.JunctionConflictModel.Leg sharedSouth =
				new net.osmand.shared.routing.JunctionConflictModel.Leg(
						SOUTH, 3, 3, true, turnLanes, true, "residential", false);
		net.osmand.shared.routing.JunctionConflictModel.Leg sharedWest =
				new net.osmand.shared.routing.JunctionConflictModel.Leg(
						WEST, 3, 3, true, turnLanes, false, "residential", false);

		net.osmand.router.JunctionConflictModel.Leg[] javaLegs = { javaNorth, javaEast, javaSouth, javaWest };
		net.osmand.shared.routing.JunctionConflictModel.Leg[] sharedLegs = {
				sharedNorth, sharedEast, sharedSouth, sharedWest };
		net.osmand.router.JunctionConflictModel javaModel = new net.osmand.router.JunctionConflictModel(
				new net.osmand.router.JunctionConflictConfiguration(30, 20, Collections.emptySet(), true, true));
		net.osmand.shared.routing.JunctionConflictModel sharedModel =
				new net.osmand.shared.routing.JunctionConflictModel(
						new net.osmand.shared.routing.JunctionConflictConfiguration(30.0, 20.0,
								Collections.emptySet(), true, true));
		MovementCost javaCost = javaModel.calculateMovementCost(
				new NodeContext(Arrays.asList(javaLegs), false), javaSouth, javaNorth);
		net.osmand.shared.routing.JunctionConflictModel.MovementCost sharedCost = sharedModel.calculateMovementCost(
				new net.osmand.shared.routing.JunctionConflictModel.NodeContext(Arrays.asList(sharedLegs), false),
				sharedSouth, sharedNorth);

		assertEquals(6.928203230275509, javaCost.getEffectiveLaneConflicts(), DELTA);
		assertEquals(javaCost.getEffectiveLaneConflicts(), sharedCost.getEffectiveLaneConflicts(), DELTA);
		assertEquals(javaCost.getLaneConflictSeconds(), sharedCost.getLaneConflictSeconds(), DELTA);
		assertEquals(javaCost.getLaneMergeSeconds(), sharedCost.getLaneMergeSeconds(), DELTA);
		assertEquals(javaCost.getTotalSeconds(), sharedCost.getTotalSeconds(), DELTA);
	}

	@Test
	public void testRouterParameterParsingMatchesBetweenJavaAndShared() {
		Map<String, String> params = new HashMap<>();
		params.put(net.osmand.router.GeneralRouter.LOW_TRAFFIC_STRESS_TOLERANCE, "true");
		params.put(net.osmand.router.GeneralRouter.DEFAULT_LANE_CONFLICT_TIME_PARAM, "12.5");
		params.put(net.osmand.router.GeneralRouter.DEFAULT_LANE_MERGE_TIME_PARAM, "6.5");
		params.put(net.osmand.router.GeneralRouter.PROTECTED_BIKE_LANE_COST_BONUS_PARAM, "2.5");
		params.put("highway_cost_multiplier.tertiary", "100");
		params.put("highway_cost_multiplier.residential", "7");
		params.put("highway_cost_multiplier.default", "3");

		net.osmand.router.RoutingConfiguration javaConfig =
				net.osmand.router.RoutingConfiguration.getDefault().build("bicycle",
						new net.osmand.router.RoutingConfiguration.RoutingMemoryLimits(1, 1),
						new HashMap<>(params));
		net.osmand.shared.routing.RoutingConfiguration sharedConfig =
				net.osmand.shared.routing.RoutingConfiguration.getDefault().build("bicycle",
						new net.osmand.shared.routing.RoutingConfiguration.RoutingMemoryLimits(1, 1),
						new HashMap<>(params));
		net.osmand.router.JunctionConflictConfiguration javaConflict =
				javaConfig.router.getConflictCostConfiguration();
		net.osmand.shared.routing.JunctionConflictConfiguration sharedConflict =
				sharedConfig.router.getConflictCostConfiguration();

		assertEquals(javaConflict.getLaneConflictTimeSeconds(),
				sharedConflict.getLaneConflictTimeSeconds(), DELTA);
		assertEquals(javaConflict.getLaneMergeTimeSeconds(),
				sharedConflict.getLaneMergeTimeSeconds(), DELTA);
		assertEquals(javaConflict.getProtectedBikeLaneCostBonus(),
				sharedConflict.getProtectedBikeLaneCostBonus(), DELTA);
		assertEquals(javaConflict.getDefaultHighwayCostMultiplier(),
				sharedConflict.getDefaultHighwayCostMultiplier(), DELTA);
		String[] highways = { null, "motorway", "motorway_link", "trunk", "trunk_link",
				"primary", "primary_link", "secondary", "secondary_link", "tertiary",
				"tertiary_link", "residential", "service", "living_street", "unknown" };
		for (String highway : highways) {
			assertEquals("multiplier " + highway, javaConflict.getHighwayCostMultiplier(highway),
					sharedConflict.getHighwayCostMultiplier(highway), DELTA);
			assertEquals("protected multiplier " + highway,
					javaConflict.getHighwayCostMultiplier(highway, true),
					sharedConflict.getHighwayCostMultiplier(highway, true), DELTA);
			assertEquals("unprotected crossing allowlist " + highway,
					javaConflict.isAllowedUnprotectedCrossingTurnHighway(highway),
					sharedConflict.isAllowedUnprotectedCrossingTurnHighway(highway));
		}
		assertEquals(102.5, sharedConflict.getHighwayCostMultiplier("tertiary", true), DELTA);
		assertEquals(9.5, sharedConflict.getHighwayCostMultiplier("residential", true), DELTA);
		assertEquals(3.0, sharedConflict.getHighwayCostMultiplier(null), DELTA);
	}

	@Test
	public void testDefaultRouterConflictConfigurationMatchesBetweenJavaAndShared() {
		Map<String, String> params = new HashMap<>();
		params.put(net.osmand.router.GeneralRouter.LOW_TRAFFIC_STRESS_TOLERANCE, "true");
		net.osmand.router.RoutingConfiguration javaConfig =
				net.osmand.router.RoutingConfiguration.getDefault().build("bicycle",
						new net.osmand.router.RoutingConfiguration.RoutingMemoryLimits(1, 1),
						new HashMap<>(params));
		net.osmand.shared.routing.RoutingConfiguration sharedConfig =
				net.osmand.shared.routing.RoutingConfiguration.getDefault().build("bicycle",
						new net.osmand.shared.routing.RoutingConfiguration.RoutingMemoryLimits(1, 1),
						new HashMap<>(params));
		net.osmand.router.JunctionConflictConfiguration javaConflict =
				javaConfig.router.getConflictCostConfiguration();
		net.osmand.shared.routing.JunctionConflictConfiguration sharedConflict =
				sharedConfig.router.getConflictCostConfiguration();
		assertEquals(10.0, javaConflict.getLaneConflictTimeSeconds(), DELTA);
		assertEquals(10.0, sharedConflict.getLaneConflictTimeSeconds(), DELTA);
		assertEquals(15.0, javaConflict.getLaneMergeTimeSeconds(), DELTA);
		assertEquals(15.0, sharedConflict.getLaneMergeTimeSeconds(), DELTA);
		assertEquals(10.0, javaConflict.getProtectedBikeLaneCostBonus(), DELTA);
		assertEquals(10.0, sharedConflict.getProtectedBikeLaneCostBonus(), DELTA);
		String[] highways = { null, "motorway", "trunk", "primary", "secondary", "tertiary",
				"residential", "unknown" };
		for (String highway : highways) {
			assertEquals("multiplier " + highway, javaConflict.getHighwayCostMultiplier(highway),
					sharedConflict.getHighwayCostMultiplier(highway), DELTA);
		}
	}

	@Test
	public void testInvalidRouterParametersThrowInBothRouters() {
		String[][] invalid = {
				{ net.osmand.router.GeneralRouter.DEFAULT_LANE_CONFLICT_TIME_PARAM, "-1" },
				{ net.osmand.router.GeneralRouter.DEFAULT_LANE_MERGE_TIME_PARAM, "NaN" },
				{ net.osmand.router.GeneralRouter.PROTECTED_BIKE_LANE_COST_BONUS_PARAM, "Infinity" },
				{ "highway_cost_multiplier.tertiary", "not-a-number" },
				{ "highway_cost_multiplier.", "5" },
		};
		for (String[] entry : invalid) {
			Map<String, String> params = new HashMap<>();
			params.put(entry[0], entry[1]);
			assertIllegalArgument(() -> net.osmand.router.RoutingConfiguration.getDefault().build("bicycle",
					new net.osmand.router.RoutingConfiguration.RoutingMemoryLimits(1, 1),
					new HashMap<>(params)), entry[0]);
			assertIllegalArgument(() -> net.osmand.shared.routing.RoutingConfiguration.getDefault().build("bicycle",
					new net.osmand.shared.routing.RoutingConfiguration.RoutingMemoryLimits(1, 1),
					new HashMap<>(params)), entry[0]);
		}
	}

	private static void assertIllegalArgument(Runnable action, String expectedMessagePart) {
		try {
			action.run();
			fail("Expected IllegalArgumentException containing " + expectedMessagePart);
		} catch (IllegalArgumentException e) {
			assertTrue("Message should contain " + expectedMessagePart + " but was: " + e.getMessage(),
					e.getMessage() != null && e.getMessage().contains(expectedMessagePart));
		}
	}

}
