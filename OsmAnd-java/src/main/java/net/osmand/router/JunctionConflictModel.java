package net.osmand.router;

import net.osmand.binary.BinaryMapRouteReaderAdapter.RouteTypeRule;
import net.osmand.binary.RouteDataObject;
import net.osmand.router.BinaryRoutePlanner.RouteSegment;
import net.osmand.util.MapUtils;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

public class JunctionConflictModel {

	private static final double STRAIGHT_ANGLE = Math.PI / 6.0;
	private static final double UTURN_ANGLE = Math.PI * 5.0 / 6.0;
	private static final double HALF_PI = Math.PI / 2.0;
	private static final double HALF_PI_LIMIT = HALF_PI - 1e-7;
	private static final double ANGLE_EPS = 1e-9;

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

		public Leg(long roadId, int nodePointIndex, int otherPointIndex, double bearing,
				int incomingLanes, int outgoingLanes, boolean motor,
				String incomingTurnLanes, boolean protectedApproach) {
			this.roadId = roadId;
			this.nodePointIndex = nodePointIndex;
			this.otherPointIndex = otherPointIndex;
			this.bearing = MapUtils.alignAngleDifference(bearing);
			this.incomingLanes = Math.max(0, incomingLanes);
			this.outgoingLanes = Math.max(0, outgoingLanes);
			this.motor = motor;
			this.incomingTurnLanes = incomingTurnLanes;
			this.protectedApproach = protectedApproach;
		}

		public Leg(double bearing, int incomingLanes, int outgoingLanes, boolean motor,
				String incomingTurnLanes, boolean protectedApproach) {
			this(0L, 0, 0, bearing, incomingLanes, outgoingLanes, motor, incomingTurnLanes, protectedApproach);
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

		public int getConflictIncomingLanes() {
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
		private final int conflictLanes;
		private final int approachLaneChanges;
		private final int outgoingLaneChanges;
		private final double conflictSeconds;
		private final double laneChangeSeconds;
		private final double totalSeconds;

		public MovementCost(MovementType movementType, int conflictLanes, int approachLaneChanges,
				int outgoingLaneChanges, double conflictSeconds, double laneChangeSeconds, double totalSeconds) {
			this.movementType = movementType;
			this.conflictLanes = conflictLanes;
			this.approachLaneChanges = approachLaneChanges;
			this.outgoingLaneChanges = outgoingLaneChanges;
			this.conflictSeconds = conflictSeconds;
			this.laneChangeSeconds = laneChangeSeconds;
			this.totalSeconds = totalSeconds;
		}

		public static MovementCost zero(MovementType movementType) {
			return new MovementCost(movementType, 0, 0, 0, 0, 0, 0);
		}

		public MovementType getMovementType() {
			return movementType;
		}

		public int getConflictLanes() {
			return conflictLanes;
		}

		public int getApproachLaneChanges() {
			return approachLaneChanges;
		}

		public int getOutgoingLaneChanges() {
			return outgoingLaneChanges;
		}

		public int getLaneChanges() {
			return approachLaneChanges + outgoingLaneChanges;
		}

		public double getConflictSeconds() {
			return conflictSeconds;
		}

		public double getLaneChangeSeconds() {
			return laneChangeSeconds;
		}

		public double getTotalSeconds() {
			return totalSeconds;
		}

		public double getTotalCost() {
			return totalSeconds;
		}

		public int getConflictLaneCount() {
			return conflictLanes;
		}

		public int getLaneChangeCount() {
			return getLaneChanges();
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
		boolean protectedApproach = hasApplicableTrafficSignal(road, nodePoint, incomingPositive);
		legs.add(new Leg(road.getId(), nodePoint, otherPoint, bearing, incomingLanes, outgoingLanes,
				motor, turnLanes, protectedApproach));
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
		boolean protectedApproach = incoming.isProtectedApproach();
		int conflictLanes = 0;
		int approachChanges = 0;
		int outgoingChanges = 0;
		switch (movementType) {
			case INNER_TURN:
				if (protectedApproach) {
					if (aheadLeg != null) {
						conflictLanes += aheadLeg.getConflictIncomingLanes();
					}
				} else {
					List<Leg> sector = getInnerSectorLegs(node, aheadDirection, deflection, aheadLeg, incoming,
							outgoing);
					for (Leg leg : sector) {
						conflictLanes += leg.getConflictIncomingLanes();
					}
					if (mergeLeg != null && !containsLeg(sector, mergeLeg) && mergeLeg != outgoing
							&& mergeLeg != incoming && mergeLeg.getConflictIncomingLanes() > 0) {
						conflictLanes += 1;
					}
				}
				approachChanges = calculateApproachLaneChanges(incoming, movementType, node.isLeftSideNavigation());
				outgoingChanges = Math.max(0, outgoing.getOutgoingLanes() - 1);
				break;
			case STRAIGHT:
				if (!protectedApproach) {
					for (Leg leg : node.getLegs()) {
						if (leg == incoming || leg == outgoing || leg == aheadLeg) {
							continue;
						}
						conflictLanes += leg.getConflictIncomingLanes();
					}
				}
				approachChanges = calculateApproachLaneChanges(incoming, movementType, node.isLeftSideNavigation());
				break;
			case OUTER_TURN:
				if (!protectedApproach && mergeLeg != null && mergeLeg != incoming && mergeLeg != outgoing
						&& mergeLeg.getConflictIncomingLanes() > 0) {
					conflictLanes += 1;
				}
				approachChanges = calculateApproachLaneChanges(incoming, movementType, node.isLeftSideNavigation());
				break;
			case UTURN:
				int oncomingIncomingRoad = incoming.isMotor() ? incoming.getOutgoingLanes() : 0;
				if (protectedApproach) {
					conflictLanes += oncomingIncomingRoad;
				} else {
					for (Leg leg : node.getLegs()) {
						if (leg == incoming) {
							continue;
						}
						conflictLanes += leg.getConflictIncomingLanes();
					}
					conflictLanes += oncomingIncomingRoad;
				}
				approachChanges = calculateApproachLaneChanges(incoming, movementType, node.isLeftSideNavigation());
				break;
			default:
				break;
		}
		boolean onlyMotorLegs = incoming.isMotor() && outgoing.isMotor();
		if (!onlyMotorLegs) {
			boolean motorToNonMotorOuterTurn = incoming.isMotor() && !outgoing.isMotor()
					&& movementType == MovementType.OUTER_TURN;
			if (motorToNonMotorOuterTurn) {
				conflictLanes = 0;
			} else {
				conflictLanes = getTotalIncomingMotorLanes(node);
			}
		}
		int laneChanges = approachChanges + outgoingChanges;
		double conflictSeconds = conflictLanes * configuration.getLaneTimeSeconds();
		double laneChangeSeconds = laneChanges * configuration.getLaneChangeTimeSeconds();
		double totalSeconds = conflictSeconds + laneChangeSeconds;
		return new MovementCost(movementType, conflictLanes, approachChanges, outgoingChanges,
				conflictSeconds, laneChangeSeconds, totalSeconds);
	}

	private static int getTotalIncomingMotorLanes(NodeContext node) {
		int total = 0;
		for (Leg leg : node.getLegs()) {
			total += leg.getConflictIncomingLanes();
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

	private int calculateApproachLaneChanges(Leg incoming, MovementType movementType, boolean leftSideNavigation) {
		String turnLanes = incoming.getIncomingTurnLanes();
		String[] tokens = null;
		if (turnLanes != null && !turnLanes.trim().isEmpty()) {
			tokens = turnLanes.split("\\|", -1);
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
		String highway = null;
		if (road.region != null && road.types != null) {
			highway = road.getHighway();
			if (highway == null) {
				highway = road.getValue("highway");
			}
		}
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
		return hasApplicableTrafficSignal(road, point, travelPositiveWay);
	}

	private static boolean hasApplicableTrafficSignal(RouteDataObject road, int point,
			boolean travelPositiveWay) {
		int[] pointTypes = road.getPointTypes(point);
		boolean hasSignal = false;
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
				if (value != null && value.toLowerCase(Locale.ROOT).startsWith("traffic_signals")) {
					hasSignal = true;
				}
				if ("traffic_signals:direction".equalsIgnoreCase(tag) && value != null) {
					signalDirection = value;
				} else if ("direction".equalsIgnoreCase(tag) && value != null) {
					direction = value;
				}
			}
		}
		if (!hasSignal) {
			return false;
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
			return true;
		}
		if ("forward".equalsIgnoreCase(applicableDirection.trim())) {
			return travelPositiveWay;
		}
		if ("backward".equalsIgnoreCase(applicableDirection.trim())) {
			return !travelPositiveWay;
		}
		return true;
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
