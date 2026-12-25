package net.osmand.router;

import net.osmand.binary.BinaryMapRouteReaderAdapter.RouteTypeRule;
import net.osmand.binary.RouteDataObject;
import net.osmand.router.BinaryRoutePlanner.RouteSegment;
import net.osmand.util.MapUtils;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

public class JunctionConflictModel {

	private static final double STRAIGHT_ANGLE = Math.PI / 6.0;
	private static final double UTURN_ANGLE = Math.PI * 5.0 / 6.0;
	private static final double HALF_PI = Math.PI / 2.0;
	private static final double HALF_PI_LIMIT = HALF_PI - 1e-7;
	private static final double ANGLE_EPS = 1e-9;

	private enum RelDir {
		FRONT,
		INNER,
		OUTER,
		BACK
	}

	private enum Turn {
		LEFT,
		STRAIGHT,
		RIGHT,
		UTURN
	}

	private static final class MovementQuery {
		private final RelDir source;
		private final Turn turn;
		private final RelDir dest;

		private MovementQuery(RelDir source, Turn turn, RelDir dest) {
			this.source = source;
			this.turn = turn;
			this.dest = dest;
		}
	}

	private static final class Lane {
		private final int index;
		private final Set<Turn> turns;

		private Lane(int index, Set<Turn> turns) {
			this.index = index;
			this.turns = turns;
		}
	}

	private static final MovementQuery[] QUERIES_STRAIGHT_PROTECTED = {
			new MovementQuery(RelDir.FRONT, Turn.LEFT, RelDir.OUTER),
			new MovementQuery(RelDir.OUTER, Turn.RIGHT, RelDir.FRONT)
	};

	private static final MovementQuery[] QUERIES_STRAIGHT_PROTECTED_NON_MOTOR = {
			new MovementQuery(RelDir.FRONT, Turn.LEFT, RelDir.OUTER),
			new MovementQuery(RelDir.OUTER, Turn.RIGHT, RelDir.FRONT),
			new MovementQuery(RelDir.INNER, Turn.STRAIGHT, RelDir.OUTER),
			new MovementQuery(RelDir.OUTER, Turn.STRAIGHT, RelDir.INNER)
	};

	private static final MovementQuery[] QUERIES_STRAIGHT_UNPROTECTED = {
			new MovementQuery(RelDir.FRONT, Turn.LEFT, RelDir.OUTER),
			new MovementQuery(RelDir.OUTER, Turn.RIGHT, RelDir.FRONT),
			new MovementQuery(RelDir.INNER, Turn.STRAIGHT, RelDir.OUTER),
			new MovementQuery(RelDir.OUTER, Turn.STRAIGHT, RelDir.INNER),
			new MovementQuery(RelDir.OUTER, Turn.LEFT, RelDir.BACK)
	};

	private static final MovementQuery[] QUERIES_INNER_PROTECTED = {
			new MovementQuery(RelDir.FRONT, Turn.STRAIGHT, RelDir.BACK)
	};

	private static final MovementQuery[] QUERIES_INNER_UNPROTECTED = {
			new MovementQuery(RelDir.FRONT, Turn.STRAIGHT, RelDir.BACK),
			new MovementQuery(RelDir.FRONT, Turn.RIGHT, RelDir.INNER),
			new MovementQuery(RelDir.OUTER, Turn.STRAIGHT, RelDir.INNER)
	};

	private static final MovementQuery[] QUERIES_OUTER = new MovementQuery[0];

	private static final MovementQuery[] QUERIES_UTURN_PROTECTED = {
			new MovementQuery(RelDir.FRONT, Turn.STRAIGHT, RelDir.BACK),
			new MovementQuery(RelDir.OUTER, Turn.LEFT, RelDir.BACK)
	};

	private static final MovementQuery[] QUERIES_UTURN_UNPROTECTED = {
			new MovementQuery(RelDir.FRONT, Turn.STRAIGHT, RelDir.BACK),
			new MovementQuery(RelDir.OUTER, Turn.LEFT, RelDir.BACK),
			new MovementQuery(RelDir.INNER, Turn.STRAIGHT, RelDir.OUTER)
	};

	public enum MovementType {
		STRAIGHT,
		INNER_TURN,
		OUTER_TURN,
		UTURN
	}

	public static class Leg {
		private final long roadId;
		private final int nodePointIndex;
		private final int otherPointIndex;
		private final double bearing;
		private final int incomingLanes;
		private final int outgoingLanes;
		private final boolean motor;
		private final String incomingTurnLanes;
		private final boolean protectedApproach;
		private final boolean vehicleSignal;
		private final boolean crossingSignal;
		private final String highway;
		private final boolean protectedBikeLane;

		public Leg(long roadId, int nodePointIndex, int otherPointIndex, double bearing,
				int incomingLanes, int outgoingLanes, boolean motor,
				String incomingTurnLanes, boolean protectedApproach) {
			this(roadId, nodePointIndex, otherPointIndex, bearing, incomingLanes, outgoingLanes, motor,
					incomingTurnLanes, protectedApproach, protectedApproach);
		}

		public Leg(long roadId, int nodePointIndex, int otherPointIndex, double bearing,
				int incomingLanes, int outgoingLanes, boolean motor,
				String incomingTurnLanes, boolean protectedApproach, String highway) {
			this(roadId, nodePointIndex, otherPointIndex, bearing, incomingLanes, outgoingLanes, motor,
					incomingTurnLanes, protectedApproach, protectedApproach, highway);
		}

		public Leg(long roadId, int nodePointIndex, int otherPointIndex, double bearing,
				int incomingLanes, int outgoingLanes, boolean motor,
				String incomingTurnLanes, boolean vehicleSignal, boolean crossingSignal) {
			this(roadId, nodePointIndex, otherPointIndex, bearing, incomingLanes, outgoingLanes, motor,
					incomingTurnLanes, vehicleSignal, crossingSignal, null);
		}

		public Leg(long roadId, int nodePointIndex, int otherPointIndex, double bearing,
				int incomingLanes, int outgoingLanes, boolean motor,
				String incomingTurnLanes, boolean vehicleSignal, boolean crossingSignal, String highway) {
			this(roadId, nodePointIndex, otherPointIndex, bearing, incomingLanes, outgoingLanes, motor,
					incomingTurnLanes, vehicleSignal, crossingSignal, highway, false);
		}

		public Leg(long roadId, int nodePointIndex, int otherPointIndex, double bearing,
				int incomingLanes, int outgoingLanes, boolean motor,
				String incomingTurnLanes, boolean vehicleSignal, boolean crossingSignal, String highway,
				boolean protectedBikeLane) {
			this.roadId = roadId;
			this.nodePointIndex = nodePointIndex;
			this.otherPointIndex = otherPointIndex;
			this.bearing = MapUtils.alignAngleDifference(bearing);
			this.incomingLanes = Math.max(0, incomingLanes);
			this.outgoingLanes = Math.max(0, outgoingLanes);
			this.motor = motor;
			this.incomingTurnLanes = incomingTurnLanes;
			this.vehicleSignal = vehicleSignal;
			this.crossingSignal = crossingSignal;
			this.protectedApproach = vehicleSignal || crossingSignal;
			this.highway = highway;
			this.protectedBikeLane = protectedBikeLane;
		}

		public Leg(double bearing, int incomingLanes, int outgoingLanes, boolean motor,
				String incomingTurnLanes, boolean protectedApproach) {
			this(0L, 0, 0, bearing, incomingLanes, outgoingLanes, motor, incomingTurnLanes, protectedApproach);
		}

		public Leg(double bearing, int incomingLanes, int outgoingLanes, boolean motor,
				String incomingTurnLanes, boolean protectedApproach, String highway) {
			this(0L, 0, 0, bearing, incomingLanes, outgoingLanes, motor, incomingTurnLanes, protectedApproach,
					highway);
		}

		public Leg(double bearing, int incomingLanes, int outgoingLanes, boolean motor,
				String incomingTurnLanes, boolean vehicleSignal, boolean crossingSignal) {
			this(0L, 0, 0, bearing, incomingLanes, outgoingLanes, motor, incomingTurnLanes, vehicleSignal,
					crossingSignal);
		}

		public Leg(double bearing, int incomingLanes, int outgoingLanes, boolean motor,
				String incomingTurnLanes, boolean vehicleSignal, boolean crossingSignal, String highway) {
			this(0L, 0, 0, bearing, incomingLanes, outgoingLanes, motor, incomingTurnLanes, vehicleSignal,
					crossingSignal, highway);
		}

		public Leg(double bearing, int incomingLanes, int outgoingLanes, boolean motor,
				String incomingTurnLanes, boolean protectedApproach, String highway, boolean protectedBikeLane) {
			this(0L, 0, 0, bearing, incomingLanes, outgoingLanes, motor, incomingTurnLanes, protectedApproach,
					protectedApproach, highway, protectedBikeLane);
		}

		public long getRoadId() {
			return roadId;
		}

		public int getNodePointIndex() {
			return nodePointIndex;
		}

		public int getOtherPointIndex() {
			return otherPointIndex;
		}

		public double getBearing() {
			return bearing;
		}

		public int getIncomingLanes() {
			return incomingLanes;
		}

		public int getOutgoingLanes() {
			return outgoingLanes;
		}

		public boolean isMotor() {
			return motor;
		}

		public String getIncomingTurnLanes() {
			return incomingTurnLanes;
		}

		public boolean isProtectedApproach() {
			return protectedApproach;
		}

		public boolean isVehicleSignal() {
			return vehicleSignal;
		}

		public boolean isCrossingSignal() {
			return crossingSignal;
		}

		public String getHighway() {
			return highway;
		}

		public boolean hasProtectedBikeLane() {
			return protectedBikeLane;
		}

		public int getIncomingLaneConflicts() {
			return motor ? incomingLanes : 0;
		}

		private boolean matches(long roadId, int nodePointIndex, int otherPointIndex) {
			return this.roadId == roadId && this.nodePointIndex == nodePointIndex
					&& this.otherPointIndex == otherPointIndex;
		}
	}

	public static class NodeContext {
		private final List<Leg> legs;
		private final boolean leftSideNavigation;

		public NodeContext(List<Leg> legs, boolean leftSideNavigation) {
			List<Leg> copy = new ArrayList<>(legs);
			copy.sort((a, b) -> Double.compare(normalize360(a.getBearing()), normalize360(b.getBearing())));
			this.legs = Collections.unmodifiableList(copy);
			this.leftSideNavigation = leftSideNavigation;
		}

		public List<Leg> getLegs() {
			return legs;
		}

		public boolean isLeftSideNavigation() {
			return leftSideNavigation;
		}

		public boolean isConflictNode() {
			return legs.size() > 2;
		}

		public Leg findLeg(long roadId, int nodePointIndex, int otherPointIndex) {
			for (Leg leg : legs) {
				if (leg.matches(roadId, nodePointIndex, otherPointIndex)) {
					return leg;
				}
			}
			return null;
		}
	}

	public static class MovementCost {
		private final MovementType movementType;
		private final int laneConflicts;
		private final int approachLaneMerges;
		private final int outgoingLaneMerges;
		private final double effectiveLaneConflicts;
		private final double laneConflictSeconds;
		private final double laneMergeSeconds;
		private final double totalSeconds;

		public MovementCost(MovementType movementType, int laneConflicts, int approachLaneMerges,
				int outgoingLaneMerges, double laneConflictSeconds, double laneMergeSeconds, double totalSeconds) {
			this(movementType, laneConflicts, approachLaneMerges, outgoingLaneMerges, laneConflicts,
					laneConflictSeconds, laneMergeSeconds, totalSeconds);
		}

		public MovementCost(MovementType movementType, int laneConflicts, int approachLaneMerges,
				int outgoingLaneMerges, double effectiveLaneConflicts, double laneConflictSeconds,
				double laneMergeSeconds, double totalSeconds) {
			this.movementType = movementType;
			this.laneConflicts = laneConflicts;
			this.approachLaneMerges = approachLaneMerges;
			this.outgoingLaneMerges = outgoingLaneMerges;
			this.effectiveLaneConflicts = effectiveLaneConflicts;
			this.laneConflictSeconds = laneConflictSeconds;
			this.laneMergeSeconds = laneMergeSeconds;
			this.totalSeconds = totalSeconds;
		}

		public static MovementCost zero(MovementType movementType) {
			return new MovementCost(movementType, 0, 0, 0, 0, 0, 0);
		}

		public static MovementCost forbidden(MovementType movementType) {
			return new MovementCost(movementType, 0, 0, 0, 0.0, 0.0, 0.0, Double.POSITIVE_INFINITY);
		}

		public MovementType getMovementType() {
			return movementType;
		}

		public int getLaneConflicts() {
			return laneConflicts;
		}

		public double getEffectiveLaneConflicts() {
			return effectiveLaneConflicts;
		}

		public int getApproachLaneMerges() {
			return approachLaneMerges;
		}

		public int getOutgoingLaneMerges() {
			return outgoingLaneMerges;
		}

		public int getLaneMerges() {
			return approachLaneMerges + outgoingLaneMerges;
		}

		public double getLaneConflictSeconds() {
			return laneConflictSeconds;
		}

		public double getLaneMergeSeconds() {
			return laneMergeSeconds;
		}

		public double getTotalSeconds() {
			return totalSeconds;
		}

		public double getTotalCost() {
			return totalSeconds;
		}

		public int getLaneConflictCount() {
			return laneConflicts;
		}

		public int getLaneMergeCount() {
			return getLaneMerges();
		}
	}

	private static class DirectionalLanes {
		private final int forward;
		private final int backward;

		private DirectionalLanes(int forward, int backward) {
			this.forward = forward;
			this.backward = backward;
		}
	}

	private static class SignalInfo {
		private boolean vehicleSignal;
		private boolean crossingSignal;
	}

	private static class LaneConflictCount {
		private int laneConflicts;
		private double weightedLaneConflicts;

		private void add(double multiplier) {
			laneConflicts++;
			weightedLaneConflicts += multiplier;
		}

		private void add(LaneConflictCount other) {
			laneConflicts += other.laneConflicts;
			weightedLaneConflicts += other.weightedLaneConflicts;
		}
	}

	private final JunctionConflictConfiguration configuration;

	public JunctionConflictModel(JunctionConflictConfiguration configuration) {
		this.configuration = configuration == null ? JunctionConflictConfiguration.disabled() : configuration;
	}

	public JunctionConflictConfiguration getConfiguration() {
		return configuration;
	}

	public boolean isEnabled() {
		return configuration.isEnabled();
	}

	public NodeContext buildNodeContext(RoutingContext ctx, RouteSegment currentSegment,
			RouteSegment connectedNextSegment, int nodeX, int nodeY, boolean reverseWaySearch) {
		List<Leg> legs = new ArrayList<>();
		RouteSegment iter = connectedNextSegment;
		while (iter != null) {
			addLeg(legs, iter.initRouteSegment(true), nodeX, nodeY);
			addLeg(legs, iter.initRouteSegment(false), nodeX, nodeY);
			iter = iter.getNext();
		}
		return new NodeContext(legs, ctx.leftSideNavigation);
	}

	private void addLeg(List<Leg> legs, RouteSegment out, int nodeX, int nodeY) {
		if (out == null) {
			return;
		}
		RouteDataObject road = out.getRoad();
		int nodePoint = out.getSegmentStart();
		int otherPoint = out.getSegmentEnd();
		for (Leg leg : legs) {
			if (leg.matches(road.getId(), nodePoint, otherPoint)) {
				return;
			}
		}
		int otherX = road.getPoint31XTile(otherPoint);
		int otherY = road.getPoint31YTile(otherPoint);
		double bearing = bearing(nodeX, nodeY, otherX, otherY);
		int oneway = getRoadOneway(road);
		DirectionalLanes lanes = getDirectionalLanes(road, oneway);
		boolean rayPositive = out.isPositive();
		int outgoingLanes = rayPositive ? lanes.forward : lanes.backward;
		int incomingLanes = rayPositive ? lanes.backward : lanes.forward;
		boolean motor = isMotorLeg(road);
		boolean incomingPositive = !rayPositive;
		String turnLanes = getTurnLanes(road, oneway, incomingPositive);
		SignalInfo signal = getApplicableTrafficSignal(road, nodePoint, incomingPositive);
		String highway = getHighway(road);
		boolean protectedBikeLane = hasProtectedBikeLane(road);
		legs.add(new Leg(road.getId(), nodePoint, otherPoint, bearing, incomingLanes, outgoingLanes,
				motor, turnLanes, signal.vehicleSignal, signal.crossingSignal, highway, protectedBikeLane));
	}

	public MovementCost calculateMovementCost(NodeContext node, RouteSegment incomingSegment,
			RouteSegment outgoingSegment, boolean reverseWaySearch) {
		if (node == null || incomingSegment == null || outgoingSegment == null) {
			return MovementCost.zero(MovementType.STRAIGHT);
		}
		int incomingNodePoint = reverseWaySearch ? incomingSegment.getSegmentStart()
				: incomingSegment.getSegmentEnd();
		int incomingOtherPoint = reverseWaySearch ? incomingSegment.getSegmentEnd()
				: incomingSegment.getSegmentStart();
		int outgoingNodePoint = reverseWaySearch ? outgoingSegment.getSegmentEnd()
				: outgoingSegment.getSegmentStart();
		int outgoingOtherPoint = reverseWaySearch ? outgoingSegment.getSegmentStart()
				: outgoingSegment.getSegmentEnd();
		Leg incoming = node.findLeg(incomingSegment.getRoad().getId(), incomingNodePoint, incomingOtherPoint);
		Leg outgoing = node.findLeg(outgoingSegment.getRoad().getId(), outgoingNodePoint, outgoingOtherPoint);
		if (incoming == null || outgoing == null) {
			return MovementCost.zero(MovementType.STRAIGHT);
		}
		return calculateMovementCost(node, incoming, outgoing);
	}

	public MovementCost calculateCost(NodeContext node, Leg incoming, Leg outgoing) {
		return calculateMovementCost(node, incoming, outgoing);
	}

	public MovementCost calculateMovementCost(NodeContext node, Leg incoming, Leg outgoing) {
		if (node == null || incoming == null || outgoing == null) {
			return MovementCost.zero(MovementType.STRAIGHT);
		}
		double aheadDirection = MapUtils.alignAngleDifference(incoming.getBearing() + Math.PI);
		double outgoingDirection = outgoing.getBearing();
		double deflection = MapUtils.alignAngleDifference(outgoingDirection - aheadDirection);
		MovementType movementType = classifyMovement(deflection, node.isLeftSideNavigation());
		Leg aheadLeg = findAheadLeg(node, aheadDirection);
		Leg mergeLeg = findMergeLeg(node, outgoingDirection, outgoing);
		if (configuration.isVulnerableUser()) {
			return calculateVulnerableQueryCost(node, incoming, outgoing, movementType);
		}
		return calculateLegacyMovementCost(node, incoming, outgoing, movementType, aheadDirection, deflection,
				aheadLeg, mergeLeg);
	}

	private MovementCost calculateLegacyMovementCost(NodeContext node, Leg incoming, Leg outgoing,
			MovementType movementType, double aheadDirection, double deflection, Leg aheadLeg, Leg mergeLeg) {
		boolean protectedApproach = incoming.isProtectedApproach();
		int laneConflicts = calculateBaseMotorLaneConflicts(node, incoming, outgoing, movementType,
				aheadDirection, deflection, aheadLeg, mergeLeg, protectedApproach);
		int approachChanges = calculateApproachLaneMerges(incoming, movementType, node.isLeftSideNavigation());
		int outgoingChanges = calculateLegacyOutgoingLaneMerges(outgoing, movementType);
		boolean onlyMotorLegs = incoming.isMotor() && outgoing.isMotor();
		if (!onlyMotorLegs) {
			boolean motorToNonMotorOuterTurn = incoming.isMotor() && !outgoing.isMotor()
					&& movementType == MovementType.OUTER_TURN;
			if (motorToNonMotorOuterTurn) {
				laneConflicts = 0;
			} else {
				laneConflicts = getTotalIncomingMotorLanes(node);
			}
		}
		int laneMerges = approachChanges + outgoingChanges;
		double laneConflictSeconds = laneConflicts * configuration.getLaneConflictTimeSeconds();
		double laneMergeSeconds = laneMerges * configuration.getLaneMergeTimeSeconds();
		double totalSeconds = laneConflictSeconds + laneMergeSeconds;
		return new MovementCost(movementType, laneConflicts, approachChanges, outgoingChanges,
				laneConflictSeconds, laneMergeSeconds, totalSeconds);
	}

	private MovementCost calculateVulnerableQueryCost(NodeContext node, Leg incoming, Leg outgoing,
			MovementType movementType) {
		boolean leftSide = node.isLeftSideNavigation();
		Map<RelDir, List<Leg>> sectors = buildSectors(node, incoming);
		if (isForbiddenCrossingTurn(sectors, incoming, outgoing, movementType)) {
			return MovementCost.forbidden(movementType);
		}
		Map<Leg, List<Lane>> laneCache = new IdentityHashMap<>();
		boolean nonMotorStraightCrossing = !incoming.isMotor() && !outgoing.isMotor();
		LaneConflictCount laneConflictCounts = laneConflictCount(sectors, leftSide, laneCache, movementType,
				incoming.isProtectedApproach(), nonMotorStraightCrossing);
		int laneConflicts = laneConflictCounts.laneConflicts;
		double weightedLaneConflicts = laneConflictCounts.weightedLaneConflicts;
		int[] mergeCounts = movementMergeCounts(incoming, outgoing, movementType, leftSide, laneCache);
		int approachMerges = mergeCounts[0];
		int outgoingMerges = mergeCounts[1];
		double incomingMergeMultiplier = configuration.getHighwayCostMultiplier(incoming.getHighway(), incoming.hasProtectedBikeLane());
		double outgoingMergeMultiplier = configuration.getHighwayCostMultiplier(outgoing.getHighway(), outgoing.hasProtectedBikeLane());
		double weightedLaneMerges = approachMerges * incomingMergeMultiplier
				+ outgoingMerges * outgoingMergeMultiplier;
		double laneConflictSeconds = weightedLaneConflicts * configuration.getLaneConflictTimeSeconds();
		double laneMergeSeconds = weightedLaneMerges * configuration.getLaneMergeTimeSeconds();
		double totalSeconds = laneConflictSeconds + laneMergeSeconds;
		return new MovementCost(movementType, laneConflicts, approachMerges, outgoingMerges,
				weightedLaneConflicts, laneConflictSeconds, laneMergeSeconds, totalSeconds);
	}

	private boolean isForbiddenCrossingTurn(Map<RelDir, List<Leg>> sectors, Leg incoming, Leg outgoing,
			MovementType movementType) {
		if (movementType != MovementType.INNER_TURN && movementType != MovementType.OUTER_TURN) {
			return false;
		}
		if (incoming.isMotor() || !outgoing.isMotor()) {
			return false;
		}
		if (incoming.isProtectedApproach()) {
			return true;
		}
		boolean hasMotorLeg = false;
		for (RelDir dir : new RelDir[] { RelDir.INNER, RelDir.OUTER }) {
			List<Leg> legs = sectors.get(dir);
			if (legs == null) {
				continue;
			}
			for (Leg leg : legs) {
				if (leg.isMotor()) {
					hasMotorLeg = true;
					if (!configuration.isAllowedUnprotectedCrossingTurnHighway(leg.getHighway())) {
						return true;
					}
				}
			}
		}
		return !hasMotorLeg;
	}

	private static MovementQuery[] getConflictQueries(MovementType movementType, boolean protectedApproach,
			boolean nonMotorStraightCrossing) {
		switch (movementType) {
			case STRAIGHT:
				if (protectedApproach) {
					return nonMotorStraightCrossing ? QUERIES_STRAIGHT_PROTECTED_NON_MOTOR : QUERIES_STRAIGHT_PROTECTED;
				}
				return QUERIES_STRAIGHT_UNPROTECTED;
			case INNER_TURN:
				return protectedApproach ? QUERIES_INNER_PROTECTED : QUERIES_INNER_UNPROTECTED;
			case UTURN:
				return protectedApproach ? QUERIES_UTURN_PROTECTED : QUERIES_UTURN_UNPROTECTED;
			case OUTER_TURN:
			default:
				return QUERIES_OUTER;
		}
	}

	private static Map<RelDir, List<Leg>> buildSectors(NodeContext node, Leg incoming) {
		Map<RelDir, List<Leg>> sectors = new EnumMap<>(RelDir.class);
		for (RelDir dir : RelDir.values()) {
			sectors.put(dir, new ArrayList<Leg>());
		}
		double aheadDirection = MapUtils.alignAngleDifference(incoming.getBearing() + Math.PI);
		for (Leg leg : node.getLegs()) {
			double deflection = MapUtils.alignAngleDifference(leg.getBearing() - aheadDirection);
			RelDir dir = classifyRelDir(deflection, node.isLeftSideNavigation());
			sectors.get(dir).add(leg);
		}
		return sectors;
	}

	private static RelDir classifyRelDir(double deflection, boolean leftSideNavigation) {
		double abs = Math.abs(deflection);
		if (abs <= STRAIGHT_ANGLE + ANGLE_EPS) {
			return RelDir.FRONT;
		}
		if (abs >= UTURN_ANGLE - ANGLE_EPS) {
			return RelDir.BACK;
		}
		boolean inner = leftSideNavigation ? deflection > 0 : deflection < 0;
		return inner ? RelDir.INNER : RelDir.OUTER;
	}

	private LaneConflictCount laneConflictCount(Map<RelDir, List<Leg>> sectors, boolean leftSide,
			Map<Leg, List<Lane>> laneCache, MovementType movementType, boolean protectedApproach,
			boolean nonMotorStraightCrossing) {
		LaneConflictCount count = new LaneConflictCount();
		if (movementType == MovementType.OUTER_TURN) {
			if (!protectedApproach) {
				count.add(outerTurnLaneConflictCount(sectors));
			}
			return count;
		}
		if (movementType == MovementType.UTURN) {
			List<Leg> back = sectors.get(RelDir.BACK);
			if (back == null || !hasMotorDestination(back)) {
				return count;
			}
		}
		for (MovementQuery query : getConflictQueries(movementType, protectedApproach, nonMotorStraightCrossing)) {
			count.add(countLaneConflictsForQuery(sectors, leftSide, laneCache, query));
		}
		return count;
	}

	private LaneConflictCount outerTurnLaneConflictCount(Map<RelDir, List<Leg>> sectors) {
		LaneConflictCount count = new LaneConflictCount();
		List<Leg> dest = sectors.get(RelDir.OUTER);
		double destMultiplier = getMotorDestinationMultiplier(dest);
		if (destMultiplier <= 0) {
			return count;
		}
		List<Leg> source = sectors.get(RelDir.INNER);
		if (source == null) {
			return count;
		}
		for (Leg leg : source) {
			if (leg.isMotor() && leg.getIncomingLanes() > 0) {
				double sourceMultiplier = configuration.getHighwayCostMultiplier(leg.getHighway(), leg.hasProtectedBikeLane());
				count.add(Math.sqrt(sourceMultiplier * destMultiplier));
			}
		}
		return count;
	}

	private LaneConflictCount countLaneConflictsForQuery(Map<RelDir, List<Leg>> sectors, boolean leftSide,
			Map<Leg, List<Lane>> laneCache, MovementQuery query) {
		LaneConflictCount count = new LaneConflictCount();
		List<Leg> source = sectors.get(query.source);
		List<Leg> dest = sectors.get(query.dest);
		if (source == null || dest == null || source.isEmpty()) {
			return count;
		}
		double destMultiplier = getMotorDestinationMultiplier(dest);
		if (destMultiplier <= 0) {
			return count;
		}
		Turn turn = leftSide ? mirrorTurn(query.turn) : query.turn;
		for (Leg leg : source) {
			double sourceMultiplier = configuration.getHighwayCostMultiplier(leg.getHighway(), leg.hasProtectedBikeLane());
			for (Lane lane : getMotorLanes(leg, leftSide, laneCache)) {
				if (lane.turns.contains(turn)) {
					count.add(Math.sqrt(sourceMultiplier * destMultiplier));
				}
			}
		}
		return count;
	}

	private double getMotorDestinationMultiplier(List<Leg> legs) {
		if (legs == null) {
			return 0;
		}
		double max = 0;
		for (Leg leg : legs) {
			if (leg.isMotor() && leg.getOutgoingLanes() > 0) {
				double multiplier = configuration.getHighwayCostMultiplier(leg.getHighway(), leg.hasProtectedBikeLane());
				if (multiplier > max) {
					max = multiplier;
				}
			}
		}
		return max;
	}

	private static boolean hasMotorDestination(List<Leg> legs) {
		for (Leg leg : legs) {
			if (leg.isMotor() && leg.getOutgoingLanes() > 0) {
				return true;
			}
		}
		return false;
	}

	private static Turn mirrorTurn(Turn turn) {
		if (turn == Turn.LEFT) {
			return Turn.RIGHT;
		}
		if (turn == Turn.RIGHT) {
			return Turn.LEFT;
		}
		return turn;
	}

	private static List<Lane> getMotorLanes(Leg leg, boolean leftSide, Map<Leg, List<Lane>> laneCache) {
		List<Lane> cached = laneCache.get(leg);
		if (cached != null) {
			return cached;
		}
		List<Lane> result;
		if (!leg.isMotor() || leg.getIncomingLanes() <= 0) {
			result = Collections.emptyList();
		} else {
			String turnLanes = leg.getIncomingTurnLanes();
			if (turnLanes != null && !turnLanes.trim().isEmpty()) {
				String[] tokens = turnLanes.split("\\|", -1);
				int count = tokens.length;
				List<Lane> lanes = new ArrayList<>(count);
				for (int i = 0; i < count; i++) {
					int tokenIndex = leftSide ? count - 1 - i : i;
					Set<Turn> turns = parseTurnTokens(tokens[tokenIndex]);
					if (turns.isEmpty()) {
						turns.add(Turn.STRAIGHT);
					}
					lanes.add(new Lane(i, turns));
				}
				result = lanes;
			} else {
				int count = leg.getIncomingLanes();
				List<Lane> lanes = new ArrayList<>(count);
				for (int i = 0; i < count; i++) {
					lanes.add(new Lane(i, defaultTurns(i, count, leftSide)));
				}
				result = lanes;
			}
		}
		laneCache.put(leg, result);
		return result;
	}

	private static Set<Turn> parseTurnTokens(String token) {
		EnumSet<Turn> turns = EnumSet.noneOf(Turn.class);
		if (token == null) {
			return turns;
		}
		for (String raw : token.split(";")) {
			String part = raw.trim().toLowerCase(Locale.ROOT);
			if (part.isEmpty()) {
				continue;
			}
			if (part.equals("none") || part.contains("through") || part.contains("straight")
					|| part.equals("merge_to_left") || part.equals("merge_to_right")) {
				turns.add(Turn.STRAIGHT);
			} else if (isUTurnToken(part)) {
				turns.add(Turn.UTURN);
			} else if (part.contains("left")) {
				turns.add(Turn.LEFT);
			} else if (part.contains("right")) {
				turns.add(Turn.RIGHT);
			}
		}
		return turns;
	}

	private static boolean isUTurnToken(String part) {
		return part.contains("reverse") || part.contains("uturn") || part.contains("u_turn")
				|| part.contains("u-turn");
	}

	private static Set<Turn> defaultTurns(int index, int count, boolean leftSide) {
		EnumSet<Turn> turns = EnumSet.noneOf(Turn.class);
		Turn innerTurn = leftSide ? Turn.RIGHT : Turn.LEFT;
		Turn outerTurn = leftSide ? Turn.LEFT : Turn.RIGHT;
		if (count <= 1) {
			turns.add(innerTurn);
			turns.add(Turn.STRAIGHT);
			turns.add(outerTurn);
		} else if (count == 2) {
			if (index == 0) {
				turns.add(innerTurn);
				turns.add(Turn.STRAIGHT);
			} else {
				turns.add(Turn.STRAIGHT);
				turns.add(outerTurn);
			}
		} else if (index == 0) {
			turns.add(innerTurn);
		} else if (index == count - 1) {
			turns.add(outerTurn);
		} else {
			turns.add(Turn.STRAIGHT);
		}
		return turns;
	}

	private static int[] movementMergeCounts(Leg incoming, Leg outgoing, MovementType movementType,
			boolean leftSide, Map<Leg, List<Lane>> laneCache) {
		if (movementType == MovementType.OUTER_TURN) {
			int incomingMerges = getMotorLanes(incoming, leftSide, laneCache).isEmpty() ? 0 : 1;
			return new int[] { incomingMerges, 0, incomingMerges };
		}
		int incomingMerges = 0;
		List<Lane> incomingLanes = getMotorLanes(incoming, leftSide, laneCache);
		if (!incomingLanes.isEmpty()) {
			int laneCount = incomingLanes.size();
			int target;
			if (movementType == MovementType.STRAIGHT) {
				target = findLaneServing(incomingLanes, Turn.STRAIGHT, true);
				if (target < 0) {
					target = laneCount - 1;
				}
			} else {
				Turn innerTurn = leftSide ? Turn.RIGHT : Turn.LEFT;
				target = findLaneServing(incomingLanes, innerTurn, false);
				if (target < 0) {
					target = 0;
				}
			}
			incomingMerges = laneCount - target;
		}
		int outgoingMerges = 0;
		if (outgoing != null && outgoing.isMotor() && outgoing.getOutgoingLanes() > 0) {
			int laneCount = outgoing.getOutgoingLanes();
			int outermost = laneCount - 1;
			int entry;
			if (movementType == MovementType.STRAIGHT) {
				entry = findDefaultLaneServing(laneCount, Turn.STRAIGHT, leftSide, true);
				if (entry < 0) {
					entry = outermost;
				}
			} else {
				entry = 0;
			}
			outgoingMerges = outermost - entry;
		}
		return new int[] { incomingMerges, outgoingMerges, incomingMerges + outgoingMerges };
	}

	private static int findLaneServing(List<Lane> lanes, Turn turn, boolean preferOutermost) {
		if (preferOutermost) {
			for (int i = lanes.size() - 1; i >= 0; i--) {
				if (lanes.get(i).turns.contains(turn)) {
					return i;
				}
			}
		} else {
			for (int i = 0; i < lanes.size(); i++) {
				if (lanes.get(i).turns.contains(turn)) {
					return i;
				}
			}
		}
		return -1;
	}

	private static int findDefaultLaneServing(int count, Turn turn, boolean leftSide,
			boolean preferOutermost) {
		if (preferOutermost) {
			for (int i = count - 1; i >= 0; i--) {
				if (defaultTurns(i, count, leftSide).contains(turn)) {
					return i;
				}
			}
		} else {
			for (int i = 0; i < count; i++) {
				if (defaultTurns(i, count, leftSide).contains(turn)) {
					return i;
				}
			}
		}
		return -1;
	}

	private static int calculateBaseMotorLaneConflicts(NodeContext node, Leg incoming, Leg outgoing,
			MovementType movementType, double aheadDirection, double deflection, Leg aheadLeg, Leg mergeLeg,
			boolean protectedApproach) {
		int laneConflicts = 0;
		switch (movementType) {
			case INNER_TURN:
				if (protectedApproach) {
					if (aheadLeg != null) {
						laneConflicts += aheadLeg.getIncomingLaneConflicts();
					}
				} else {
					List<Leg> sector = getInnerSectorLegs(node, aheadDirection, deflection, aheadLeg, incoming,
							outgoing);
					for (Leg leg : sector) {
						laneConflicts += leg.getIncomingLaneConflicts();
					}
					if (mergeLeg != null && !containsLeg(sector, mergeLeg) && mergeLeg != outgoing
							&& mergeLeg != incoming && mergeLeg.getIncomingLaneConflicts() > 0) {
						laneConflicts += 1;
					}
				}
				break;
			case STRAIGHT:
				if (!protectedApproach) {
					for (Leg leg : node.getLegs()) {
						if (leg == incoming || leg == outgoing || leg == aheadLeg) {
							continue;
						}
						laneConflicts += leg.getIncomingLaneConflicts();
					}
				}
				break;
			case OUTER_TURN:
				if (!protectedApproach && mergeLeg != null && mergeLeg != incoming && mergeLeg != outgoing
						&& mergeLeg.getIncomingLaneConflicts() > 0) {
					laneConflicts += 1;
				}
				break;
			case UTURN:
				int oncomingIncomingRoad = incoming.isMotor() ? incoming.getOutgoingLanes() : 0;
				if (protectedApproach) {
					laneConflicts += oncomingIncomingRoad;
				} else {
					for (Leg leg : node.getLegs()) {
						if (leg == incoming) {
							continue;
						}
						laneConflicts += leg.getIncomingLaneConflicts();
					}
					laneConflicts += oncomingIncomingRoad;
				}
				break;
			default:
				break;
		}
		return laneConflicts;
	}

	private static int getTotalIncomingMotorLanes(NodeContext node) {
		int total = 0;
		for (Leg leg : node.getLegs()) {
			total += leg.getIncomingLaneConflicts();
		}
		return total;
	}

	private static MovementType classifyMovement(double deflection, boolean leftSideNavigation) {
		double abs = Math.abs(deflection);
		if (abs <= STRAIGHT_ANGLE + ANGLE_EPS) {
			return MovementType.STRAIGHT;
		}
		if (abs >= UTURN_ANGLE - ANGLE_EPS) {
			return MovementType.UTURN;
		}
		boolean inner = leftSideNavigation ? deflection > 0 : deflection < 0;
		return inner ? MovementType.INNER_TURN : MovementType.OUTER_TURN;
	}

	private static Leg findAheadLeg(NodeContext node, double aheadDirection) {
		Leg best = null;
		double bestDistance = Double.MAX_VALUE;
		for (Leg leg : node.getLegs()) {
			double distance = Math.abs(MapUtils.alignAngleDifference(leg.getBearing() - aheadDirection));
			if (distance < bestDistance - ANGLE_EPS) {
				bestDistance = distance;
				best = leg;
			}
		}
		return bestDistance < HALF_PI_LIMIT ? best : null;
	}

	private static Leg findMergeLeg(NodeContext node, double outgoingDirection, Leg outgoing) {
		double oppositeOutgoing = MapUtils.alignAngleDifference(outgoingDirection + Math.PI);
		Leg best = null;
		double bestDistance = Double.MAX_VALUE;
		for (Leg leg : node.getLegs()) {
			if (leg == outgoing) {
				continue;
			}
			double distance = Math.abs(MapUtils.alignAngleDifference(leg.getBearing() - oppositeOutgoing));
			if (distance < bestDistance - ANGLE_EPS) {
				bestDistance = distance;
				best = leg;
			}
		}
		return bestDistance < HALF_PI_LIMIT ? best : null;
	}

	private static List<Leg> getInnerSectorLegs(NodeContext node, double aheadDirection, double deflection,
			Leg aheadLeg, Leg incoming, Leg outgoing) {
		List<Leg> result = new ArrayList<>();
		for (Leg leg : node.getLegs()) {
			if (leg == incoming || leg == outgoing) {
				continue;
			}
			boolean include = leg == aheadLeg;
			if (!include) {
				double delta = MapUtils.alignAngleDifference(leg.getBearing() - aheadDirection);
				if (deflection > 0) {
					include = delta > ANGLE_EPS && delta < deflection - ANGLE_EPS;
				} else {
					include = delta < -ANGLE_EPS && delta > deflection + ANGLE_EPS;
				}
			}
			if (include) {
				result.add(leg);
			}
		}
		return result;
	}

	private static boolean containsLeg(List<Leg> legs, Leg target) {
		for (Leg leg : legs) {
			if (leg == target) {
				return true;
			}
		}
		return false;
	}

	private int calculateApproachLaneMerges(Leg incoming, MovementType movementType, boolean leftSideNavigation) {
		String turnLanes = incoming.getIncomingTurnLanes();
		String[] tokens = null;
		if (turnLanes != null && !turnLanes.trim().isEmpty()) {
			tokens = turnLanes.split("\\|", -1);
		}
		if (configuration.isVulnerableUser() && configuration.isImplicitBicycleLane() && incoming.isMotor()) {
			if (movementType == MovementType.STRAIGHT || movementType == MovementType.OUTER_TURN) {
				return 0;
			}
			int laneCount = tokens != null && tokens.length > 0 ? tokens.length : incoming.getIncomingLanes();
			if (laneCount <= 0) {
				laneCount = 1;
			}
			int matching = -1;
			if (tokens != null && tokens.length > 1) {
				matching = findClosestMatchingLane(tokens, movementType, leftSideNavigation);
			}
			int targetLane;
			if (matching >= 0) {
				targetLane = matching;
			} else {
				targetLane = leftSideNavigation ? laneCount - 1 : 0;
			}
			return leftSideNavigation ? targetLane + 1 : laneCount - targetLane;
		}
		int laneCount = tokens != null && tokens.length > 0 ? tokens.length : incoming.getIncomingLanes();
		if (laneCount <= 1) {
			return 0;
		}
		int outermost = leftSideNavigation ? 0 : laneCount - 1;
		if (tokens != null && tokens.length > 1) {
			int matching = findClosestMatchingLane(tokens, movementType, leftSideNavigation);
			if (matching >= 0) {
				return Math.abs(matching - outermost);
			}
		}
		if (movementType == MovementType.INNER_TURN) {
			int innermost = leftSideNavigation ? laneCount - 1 : 0;
			return Math.abs(innermost - outermost);
		}
		return 0;
	}

	private static int calculateLegacyOutgoingLaneMerges(Leg outgoing, MovementType movementType) {
		if (movementType == MovementType.INNER_TURN) {
			return Math.max(0, outgoing.getOutgoingLanes() - 1);
		}
		return 0;
	}

	private static int findClosestMatchingLane(String[] tokens, MovementType movementType,
			boolean leftSideNavigation) {
		int count = tokens.length;
		for (int distance = 0; distance < count; distance++) {
			int index = leftSideNavigation ? distance : count - 1 - distance;
			if (laneServes(tokens[index], movementType, leftSideNavigation)) {
				return index;
			}
		}
		return -1;
	}

	private static boolean laneServes(String token, MovementType movementType, boolean leftSideNavigation) {
		if (token == null) {
			return false;
		}
		String[] parts = token.split(";");
		for (String raw : parts) {
			String part = raw.trim().toLowerCase(Locale.ROOT);
			if (part.isEmpty()) {
				continue;
			}
			if (movementType == MovementType.STRAIGHT) {
				if (isStraightLane(part)) {
					return true;
				}
			} else if (movementType == MovementType.UTURN) {
				if (isUTurnLane(part)) {
					return true;
				}
			} else if (movementType == MovementType.INNER_TURN) {
				String side = leftSideNavigation ? "right" : "left";
				if (isTurnLane(part, side)) {
					return true;
				}
			} else if (movementType == MovementType.OUTER_TURN) {
				String side = leftSideNavigation ? "left" : "right";
				if (isTurnLane(part, side)) {
					return true;
				}
			}
		}
		return false;
	}

	private static boolean isStraightLane(String part) {
		return part.equals("none") || part.contains("through") || part.contains("straight")
				|| part.equals("merge_to_left") || part.equals("merge_to_right");
	}

	private static boolean isUTurnLane(String part) {
		return part.contains("reverse") || part.contains("uturn") || part.contains("u_turn")
				|| part.contains("u-turn");
	}

	private static boolean isTurnLane(String part, String side) {
		if (isUTurnLane(part) || part.contains("merge_to")) {
			return false;
		}
		return part.contains(side);
	}

	private boolean isMotorLeg(RouteDataObject road) {
		return isMotorRoad(road, configuration);
	}

	public static boolean isMotorRoad(RouteDataObject road, JunctionConflictConfiguration configuration) {
		String highway = getHighway(road);
		if (configuration.isExemptHighway(highway)) {
			return false;
		}
		if (equalsNo(getRoadValue(road, "motor_vehicle"))) {
			return false;
		}
		if (equalsNo(getRoadValue(road, "access"))) {
			return false;
		}
		return true;
	}

	public static boolean hasProtectedBikeLane(RouteDataObject road) {
		return isProtectedBikeLaneValue(getRoadValue(road, "cycleway"))
				|| isProtectedBikeLaneValue(getRoadValue(road, "cycleway:both"))
				|| isProtectedBikeLaneValue(getRoadValue(road, "cycleway:left"))
				|| isProtectedBikeLaneValue(getRoadValue(road, "cycleway:right"));
	}

	private static boolean isProtectedBikeLaneValue(String value) {
		if (value == null) {
			return false;
		}
		String normalized = value.trim().toLowerCase(Locale.ROOT);
		return "track".equals(normalized) || "opposite_track".equals(normalized);
	}

	private static String getHighway(RouteDataObject road) {
		if (road.region == null || road.types == null) {
			return null;
		}
		String highway = road.getHighway();
		if (highway == null) {
			highway = road.getValue("highway");
		}
		return highway;
	}

	private static String getRoadValue(RouteDataObject road, String tag) {
		if (road.region == null || road.types == null) {
			return null;
		}
		return road.getValue(tag);
	}

	private static boolean equalsNo(String value) {
		return value != null && "no".equalsIgnoreCase(value.trim());
	}

	public static int[] getDirectionalLaneCounts(RouteDataObject road, int oneway) {
		DirectionalLanes lanes = getDirectionalLanes(road, oneway);
		return new int[] { lanes.forward, lanes.backward };
	}

	private static DirectionalLanes getDirectionalLanes(RouteDataObject road, int oneway) {
		Integer lanes = parsePositiveInt(getRoadValue(road, "lanes"));
		if (lanes == null && road.region != null && road.types != null) {
			int parsed = road.getLanes();
			if (parsed > 0) {
				lanes = parsed;
			}
		}
		Integer forward = parsePositiveInt(getRoadValue(road, "lanes:forward"));
		Integer backward = parsePositiveInt(getRoadValue(road, "lanes:backward"));
		int forwardLanes;
		int backwardLanes;
		if (oneway > 0) {
			forwardLanes = forward != null ? forward : (lanes != null ? lanes : 1);
			backwardLanes = 0;
		} else if (oneway < 0) {
			backwardLanes = backward != null ? backward : (lanes != null ? lanes : 1);
			forwardLanes = 0;
		} else if (forward != null || backward != null) {
			if (forward != null && backward != null) {
				forwardLanes = forward;
				backwardLanes = backward;
			} else if (forward != null) {
				forwardLanes = forward;
				backwardLanes = lanes != null && lanes > forward ? lanes - forward : 1;
			} else {
				backwardLanes = backward;
				forwardLanes = lanes != null && lanes > backward ? lanes - backward : 1;
			}
		} else if (lanes != null) {
			if (lanes <= 1) {
				forwardLanes = 1;
				backwardLanes = 1;
			} else {
				forwardLanes = (lanes + 1) / 2;
				backwardLanes = lanes / 2;
			}
		} else {
			forwardLanes = 1;
			backwardLanes = 1;
		}
		return new DirectionalLanes(forwardLanes, backwardLanes);
	}

	private static Integer parsePositiveInt(String value) {
		if (value == null) {
			return null;
		}
		String trimmed = value.trim();
		if (trimmed.isEmpty()) {
			return null;
		}
		int index = 0;
		while (index < trimmed.length() && Character.isDigit(trimmed.charAt(index))) {
			index++;
		}
		if (index == 0) {
			return null;
		}
		try {
			int parsed = Integer.parseInt(trimmed.substring(0, index));
			return parsed > 0 ? parsed : null;
		} catch (NumberFormatException e) {
			return null;
		}
	}

	public static String getTurnLanesForDirection(RouteDataObject road, int oneway, boolean travelPositive) {
		return getTurnLanes(road, oneway, travelPositive);
	}

	private static String getTurnLanes(RouteDataObject road, int oneway, boolean travelPositive) {
		String plain = getRoadValue(road, "turn:lanes");
		String forward = getRoadValue(road, "turn:lanes:forward");
		String backward = getRoadValue(road, "turn:lanes:backward");
		String result;
		if (oneway == 0) {
			result = travelPositive ? forward : backward;
			if (result == null) {
				result = plain;
			}
		} else {
			result = plain;
			if (result == null) {
				result = travelPositive ? forward : backward;
			}
		}
		return result;
	}

	public static boolean isTrafficSignalApplicable(RouteDataObject road, int point,
			boolean travelPositiveWay) {
		SignalInfo signal = getApplicableTrafficSignal(road, point, travelPositiveWay);
		return signal.vehicleSignal || signal.crossingSignal;
	}

	private static SignalInfo getApplicableTrafficSignal(RouteDataObject road, int point,
			boolean travelPositiveWay) {
		SignalInfo signal = new SignalInfo();
		int[] pointTypes = road.getPointTypes(point);
		String signalDirection = null;
		String direction = null;
		if (pointTypes != null && road.region != null) {
			for (int type : pointTypes) {
				RouteTypeRule rule = road.region.quickGetEncodingRule(type);
				if (rule == null) {
					continue;
				}
				String tag = rule.getTag();
				String value = rule.getValue();
				if (value != null) {
					String lower = value.toLowerCase(Locale.ROOT);
					if (lower.startsWith("traffic_signals")) {
						if ("crossing".equalsIgnoreCase(tag) || "crossing:signals".equalsIgnoreCase(tag)) {
							signal.crossingSignal = true;
						} else {
							signal.vehicleSignal = true;
						}
					} else if ("crossing:signals".equalsIgnoreCase(tag)
							&& "yes".equalsIgnoreCase(value.trim())) {
						signal.crossingSignal = true;
					}
				}
				if ("traffic_signals:direction".equalsIgnoreCase(tag) && value != null) {
					signalDirection = value;
				} else if ("direction".equalsIgnoreCase(tag) && value != null) {
					direction = value;
				}
			}
		}
		if (!signal.vehicleSignal && !signal.crossingSignal) {
			return signal;
		}
		if (road.region != null) {
			if (signalDirection == null) {
				signalDirection = road.getValue(point, "traffic_signals:direction");
			}
			if (direction == null) {
				direction = road.getValue(point, "direction");
			}
		}
		String applicableDirection = signalDirection != null ? signalDirection : direction;
		if (applicableDirection == null || applicableDirection.trim().isEmpty()) {
			return signal;
		}
		boolean applies;
		if ("forward".equalsIgnoreCase(applicableDirection.trim())) {
			applies = travelPositiveWay;
		} else if ("backward".equalsIgnoreCase(applicableDirection.trim())) {
			applies = !travelPositiveWay;
		} else {
			applies = true;
		}
		if (!applies) {
			return new SignalInfo();
		}
		return signal;
	}

	private static int getRoadOneway(RouteDataObject road) {
		if (road.region == null || road.types == null) {
			return 0;
		}
		return normalizeOneway(road.getOneway());
	}

	private static int normalizeOneway(int oneway) {
		return oneway > 0 ? 1 : (oneway < 0 ? -1 : 0);
	}

	private static double bearing(int x1, int y1, int x2, int y2) {
		double dx = (double) x2 - x1;
		double dy = (double) y1 - y2;
		if (dx == 0 && dy == 0) {
			return 0;
		}
		return Math.atan2(dx, dy);
	}

	private static double normalize360(double angle) {
		double result = angle;
		while (result < 0) {
			result += 2 * Math.PI;
		}
		while (result >= 2 * Math.PI) {
			result -= 2 * Math.PI;
		}
		return result;
	}
}
