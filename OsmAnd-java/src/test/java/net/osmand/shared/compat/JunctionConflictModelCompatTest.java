package net.osmand.shared.compat;

import static org.junit.Assert.assertEquals;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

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

		assertEquals(label + " conflictLanes", javaCost.getConflictLanes(), sharedCost.getConflictLanes());
		assertEquals(label + " laneChanges", javaCost.getLaneChanges(), sharedCost.getLaneChanges());
		assertEquals(label + " totalSeconds", javaCost.getTotalSeconds(), sharedCost.getTotalSeconds(), DELTA);
	}

	private static double[] spec(double bearing, int incoming, int outgoing, boolean motor, boolean protectedApproach) {
		return new double[] { bearing, incoming, outgoing, motor ? 1 : 0, protectedApproach ? 1 : 0 };
	}

	private void assertSameVulnerableCost(String label, List<double[]> legSpecs, int incomingIndex,
			int outgoingIndex, double tolerance) {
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
				new net.osmand.router.JunctionConflictConfiguration(30, 20, Collections.emptySet(), true, true,
						tolerance));
		net.osmand.shared.routing.JunctionConflictModel sharedModel =
				new net.osmand.shared.routing.JunctionConflictModel(
						new net.osmand.shared.routing.JunctionConflictConfiguration(30.0, 20.0,
								Collections.emptySet(), true, true, tolerance));
		NodeContext javaNode = new NodeContext(Arrays.asList(javaLegs), false);
		MovementCost javaCost = javaModel.calculateMovementCost(javaNode, javaLegs[incomingIndex],
				javaLegs[outgoingIndex]);
		net.osmand.shared.routing.JunctionConflictModel.NodeContext sharedNode =
				new net.osmand.shared.routing.JunctionConflictModel.NodeContext(Arrays.asList(sharedLegs), false);
		net.osmand.shared.routing.JunctionConflictModel.MovementCost sharedCost = sharedModel
				.calculateMovementCost(sharedNode, sharedLegs[incomingIndex], sharedLegs[outgoingIndex]);

		assertEquals(label + " conflictLanes", javaCost.getConflictLanes(), sharedCost.getConflictLanes());
		assertEquals(label + " effectiveConflictLanes", javaCost.getEffectiveConflictLanes(),
				sharedCost.getEffectiveConflictLanes(), DELTA);
		assertEquals(label + " laneChanges", javaCost.getLaneChanges(), sharedCost.getLaneChanges());
		assertEquals(label + " totalSeconds", javaCost.getTotalSeconds(), sharedCost.getTotalSeconds(), DELTA);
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
				vulnerableSpec(WEST, 1, 1, false, false, true)), 3, 1, 25);

		assertSameVulnerableCost("trail to road inner merge", Arrays.asList(
				vulnerableSpec(NORTH, 1, 0, true, false, false),
				vulnerableSpec(EAST, 1, 1, false, false, true),
				vulnerableSpec(SOUTH, 0, 2, true, false, false),
				vulnerableSpec(WEST, 1, 1, false, false, false)), 1, 2, 75);

		assertSameVulnerableCost("protected left on multi-lane road", Arrays.asList(
				vulnerableSpec(NORTH, 3, 3, true, false, false),
				vulnerableSpec(EAST, 1, 1, true, false, false),
				vulnerableSpec(SOUTH, 3, 3, true, true, false),
				vulnerableSpec(WEST, 2, 2, true, false, false)), 2, 3, 100);
	}

	private void assertSameVulnerableCostWithTurnLanes(String label, boolean leftSide, String[] turnLanes,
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
				new net.osmand.router.JunctionConflictConfiguration(30, 20, Collections.emptySet(), true, true,
						50));
		net.osmand.shared.routing.JunctionConflictModel sharedModel =
				new net.osmand.shared.routing.JunctionConflictModel(
						new net.osmand.shared.routing.JunctionConflictConfiguration(30.0, 20.0,
								Collections.emptySet(), true, true, 50));
		NodeContext javaNode = new NodeContext(Arrays.asList(javaLegs), leftSide);
		MovementCost javaCost = javaModel.calculateMovementCost(javaNode, javaLegs[incomingIndex],
				javaLegs[outgoingIndex]);
		net.osmand.shared.routing.JunctionConflictModel.NodeContext sharedNode =
				new net.osmand.shared.routing.JunctionConflictModel.NodeContext(Arrays.asList(sharedLegs), leftSide);
		net.osmand.shared.routing.JunctionConflictModel.MovementCost sharedCost = sharedModel
				.calculateMovementCost(sharedNode, sharedLegs[incomingIndex], sharedLegs[outgoingIndex]);

		assertEquals(label + " conflictLanes", javaCost.getConflictLanes(), sharedCost.getConflictLanes());
		assertEquals(label + " approachLaneChanges", javaCost.getApproachLaneChanges(),
				sharedCost.getApproachLaneChanges());
		assertEquals(label + " outgoingLaneChanges", javaCost.getOutgoingLaneChanges(),
				sharedCost.getOutgoingLaneChanges());
		assertEquals(label + " totalSeconds", javaCost.getTotalSeconds(), sharedCost.getTotalSeconds(), DELTA);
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
}
