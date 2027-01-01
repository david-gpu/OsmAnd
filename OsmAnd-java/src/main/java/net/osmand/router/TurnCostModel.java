package net.osmand.router;

import net.osmand.binary.BinaryMapRouteReaderAdapter.RouteRegion;
import net.osmand.binary.BinaryMapRouteReaderAdapter.RouteTypeRule;
import net.osmand.binary.RouteDataObject;
import net.osmand.router.BinaryRoutePlanner.RouteSegment;
import net.osmand.router.GeneralRouter.RouteDataObjectAttribute;
import net.osmand.util.MapUtils;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;

public class TurnCostModel {

	private static final double STRAIGHT_ANGLE = Math.PI / 6.0;
	private static final double UTURN_ANGLE = Math.PI * 5.0 / 6.0;
	private static final double ANGLE_EPS = 1e-9;

	private final GeneralRouter router;

	public TurnCostModel(GeneralRouter router) {
		this.router = router;
	}

	public NodeContext buildNodeContext(RouteSegment currentSegment, RouteSegment connectedNextSegment,
			int nodeX, int nodeY) {
		return buildNodeContext(currentSegment, connectedNextSegment, null, nodeX, nodeY);
	}

	public NodeContext buildNodeContext(RouteSegment currentSegment, RouteSegment connectedNextSegment,
			RouteSegment turnCostSegment, int nodeX, int nodeY) {
		NodeContext context = new NodeContext();
		addNodeContextSegments(context, connectedNextSegment, nodeX, nodeY);
		addNodeContextSegments(context, turnCostSegment, nodeX, nodeY);
		return context;
	}

	private static void addNodeContextSegments(NodeContext context, RouteSegment segment,
			int nodeX, int nodeY) {
		while (segment != null) {
			addLeg(context, segment.initRouteSegment(true), nodeX, nodeY);
			addLeg(context, segment.initRouteSegment(false), nodeX, nodeY);
			segment = segment.getNext();
		}
	}

	private static void addLeg(NodeContext context, RouteSegment out, int nodeX, int nodeY) {
		if (out == null) {
			return;
		}
		RouteDataObject road = out.getRoad();
		int nodePoint = out.getSegmentStart();
		int otherPoint = out.getSegmentEnd();
		for (Leg leg : context.legs) {
			if (leg.road.getId() == road.getId() && leg.nodePoint == nodePoint
					&& leg.otherPoint == otherPoint) {
				return;
			}
		}
		int x = road.getPoint31XTile(otherPoint);
		int y = road.getPoint31YTile(otherPoint);
		if (x != nodeX || y != nodeY) {
			context.legs.add(new Leg(road, nodePoint, otherPoint, bearing(nodeX, nodeY, x, y)));
		}
	}

	public double calculateTurnCost(RouteSegment currentSegment, RouteSegment nextSegment,
			boolean reverseWaySearch, boolean leftSideNavigation, NodeContext nodeContext) {
		if (currentSegment == null || nextSegment == null) {
			return 0;
		}
		RouteSegment incomingSegment;
		RouteSegment outgoingSegment;
		if (reverseWaySearch) {
			incomingSegment = nextSegment;
			outgoingSegment = currentSegment;
		} else {
			incomingSegment = currentSegment;
			outgoingSegment = nextSegment;
		}
		RouteDataObject incomingRoad = incomingSegment.getRoad();
		RouteDataObject outgoingRoad = outgoingSegment.getRoad();
		int incomingNodePoint = reverseWaySearch
				? incomingSegment.getSegmentStart()
				: incomingSegment.getSegmentEnd();
		int incomingOtherPoint = reverseWaySearch
				? incomingSegment.getSegmentEnd()
				: incomingSegment.getSegmentStart();
		int outgoingNodePoint = reverseWaySearch
				? outgoingSegment.getSegmentEnd()
				: outgoingSegment.getSegmentStart();
		int outgoingOtherPoint = reverseWaySearch
				? outgoingSegment.getSegmentStart()
				: outgoingSegment.getSegmentEnd();
		int nodeX = incomingRoad.getPoint31XTile(incomingNodePoint);
		int nodeY = incomingRoad.getPoint31YTile(incomingNodePoint);
		double incomingBearing = bearing(nodeX, nodeY,
				incomingRoad.getPoint31XTile(incomingOtherPoint),
				incomingRoad.getPoint31YTile(incomingOtherPoint));
		double outgoingBearing = bearing(nodeX, nodeY,
				outgoingRoad.getPoint31XTile(outgoingOtherPoint),
				outgoingRoad.getPoint31YTile(outgoingOtherPoint));
		double aheadDirection = MapUtils.alignAngleDifference(incomingBearing + Math.PI);
		double outgoingDeflection = MapUtils.alignAngleDifference(outgoingBearing - aheadDirection);

		List<Leg> legs = new ArrayList<>();
		if (nodeContext != null) {
			legs.addAll(nodeContext.legs);
		}
		Leg outgoingLeg = null;
		for (Leg leg : legs) {
			if (leg.road.getId() == outgoingRoad.getId()
					&& leg.nodePoint == outgoingNodePoint
					&& leg.otherPoint == outgoingOtherPoint) {
				outgoingLeg = leg;
				break;
			}
		}
		if (outgoingLeg == null) {
			outgoingLeg = new Leg(outgoingRoad, outgoingNodePoint, outgoingOtherPoint, outgoingBearing);
			legs.add(outgoingLeg);
		}
		Leg frontLeg = selectFrontLeg(incomingRoad, aheadDirection, legs);
		Sector outgoingSector = classifySector(outgoingLeg, outgoingDeflection, frontLeg);
		MovementType movementType = movementTypeForSector(outgoingSector);
		if (movementType == MovementType.STRAIGHT && (nodeContext == null || !nodeContext.isConflictNode())) {
			return 0;
		}
		boolean incomingPositive = reverseWaySearch
				? !incomingSegment.isPositive()
				: incomingSegment.isPositive();
		boolean protectedApproach = isProtectedApproach(incomingRoad, incomingNodePoint, incomingPositive);
		RouteDataObjectAttribute attribute = getTurnCostAttribute(movementType, protectedApproach);
		EnumSet<Sector> sectors = getSectors(movementType, protectedApproach, leftSideNavigation);

		List<SectorRoad> roads = new ArrayList<>();
		addRoad(roads, Sector.BACK, incomingRoad);
		addRoad(roads, outgoingSector, outgoingRoad);
		if (nodeContext != null) {
			for (Leg leg : nodeContext.legs) {
				double legDeflection = MapUtils.alignAngleDifference(leg.bearing - aheadDirection);
				addRoad(roads, classifySector(leg, legDeflection, frontLeg), leg.road);
			}
		}
		double maxCost = 0;
		for (SectorRoad road : roads) {
			if (!sectors.contains(road.sector)) {
				continue;
			}
			double cost = router.evaluateTurnCost(road.road, attribute);
			if (Double.isInfinite(cost)) {
				return cost;
			}
			if (cost > maxCost) {
				maxCost = cost;
			}
		}
		return maxCost;
	}

	private static Leg selectFrontLeg(RouteDataObject incomingRoad, double aheadDirection, List<Leg> legs) {
		List<Leg> candidates = new ArrayList<>();
		for (Leg leg : legs) {
			double legDeflection = MapUtils.alignAngleDifference(leg.bearing - aheadDirection);
			if (Math.abs(legDeflection) <= STRAIGHT_ANGLE + ANGLE_EPS) {
				candidates.add(leg);
			}
		}
		if (candidates.isEmpty()) {
			return null;
		}
		String incomingName = incomingRoad.getValue("name");
		List<Leg> pool = candidates;
		if (incomingName != null && !incomingName.isEmpty()) {
			List<Leg> namedCandidates = new ArrayList<>();
			for (Leg candidate : candidates) {
				String candidateName = candidate.road.getValue("name");
				if (incomingName.equals(candidateName)) {
					namedCandidates.add(candidate);
				}
			}
			if (!namedCandidates.isEmpty()) {
				pool = namedCandidates;
			}
		}
		Leg best = null;
		double bestDeflection = 0;
		for (Leg candidate : pool) {
			double candidateDeflection = Math.abs(
					MapUtils.alignAngleDifference(candidate.bearing - aheadDirection));
			if (best == null || candidateDeflection < bestDeflection - ANGLE_EPS
					|| (Math.abs(candidateDeflection - bestDeflection) <= ANGLE_EPS
							&& isDeterministicTieBreakWinner(candidate, best))) {
				best = candidate;
				bestDeflection = candidateDeflection;
			}
		}
		return best;
	}

	private static boolean isDeterministicTieBreakWinner(Leg candidate, Leg current) {
		if (candidate.road.getId() != current.road.getId()) {
			return candidate.road.getId() < current.road.getId();
		}
		if (candidate.nodePoint != current.nodePoint) {
			return candidate.nodePoint < current.nodePoint;
		}
		return candidate.otherPoint < current.otherPoint;
	}

	private static Sector classifySector(Leg leg, double deflection, Leg frontLeg) {
		if (leg == frontLeg) {
			return Sector.FRONT;
		}
		double abs = Math.abs(deflection);
		if (abs >= UTURN_ANGLE - ANGLE_EPS) {
			return Sector.BACK;
		}
		return deflection < 0 ? Sector.INNER : Sector.OUTER;
	}

	private static MovementType movementTypeForSector(Sector sector) {
		switch (sector) {
			case FRONT:
				return MovementType.STRAIGHT;
			case INNER:
				return MovementType.LEFT;
			case OUTER:
				return MovementType.RIGHT;
			case BACK:
			default:
				return MovementType.UTURN;
		}
	}

	private static void addRoad(List<SectorRoad> roads, Sector sector, RouteDataObject road) {
		roads.add(new SectorRoad(sector, road));
	}

	private static EnumSet<Sector> getSectors(MovementType movementType, boolean protectedApproach,
			boolean leftSideNavigation) {
		EnumSet<Sector> sectors;
		switch (movementType) {
			case STRAIGHT:
				sectors = protectedApproach
						? EnumSet.of(Sector.BACK, Sector.FRONT, Sector.OUTER)
						: EnumSet.allOf(Sector.class);
				break;
			case LEFT:
				sectors = protectedApproach
						? EnumSet.of(Sector.BACK, Sector.FRONT, Sector.INNER)
						: EnumSet.allOf(Sector.class);
				break;
			case RIGHT:
				sectors = protectedApproach
						? EnumSet.of(Sector.BACK)
						: EnumSet.of(Sector.BACK, Sector.FRONT, Sector.INNER);
				break;
			case UTURN:
			default:
				sectors = protectedApproach
						? EnumSet.of(Sector.BACK, Sector.FRONT, Sector.OUTER)
						: EnumSet.allOf(Sector.class);
				break;
		}
		if (leftSideNavigation) {
			EnumSet<Sector> mirrored = EnumSet.noneOf(Sector.class);
			for (Sector sector : sectors) {
				mirrored.add(mirrorSector(sector));
			}
			sectors = mirrored;
		}
		return sectors;
	}

	private static Sector mirrorSector(Sector sector) {
		if (sector == Sector.INNER) {
			return Sector.OUTER;
		}
		if (sector == Sector.OUTER) {
			return Sector.INNER;
		}
		return sector;
	}

	private static RouteDataObjectAttribute getTurnCostAttribute(MovementType movementType,
			boolean protectedApproach) {
		switch (movementType) {
			case LEFT:
				return protectedApproach
						? RouteDataObjectAttribute.PROTECTED_LEFT_TURN_COST
						: RouteDataObjectAttribute.UNPROTECTED_LEFT_TURN_COST;
			case RIGHT:
				return protectedApproach
						? RouteDataObjectAttribute.PROTECTED_RIGHT_TURN_COST
						: RouteDataObjectAttribute.UNPROTECTED_RIGHT_TURN_COST;
			case STRAIGHT:
				return protectedApproach
						? RouteDataObjectAttribute.PROTECTED_STRAIGHT_COST
						: RouteDataObjectAttribute.UNPROTECTED_STRAIGHT_COST;
			case UTURN:
				return protectedApproach
						? RouteDataObjectAttribute.PROTECTED_UTURN_COST
						: RouteDataObjectAttribute.UNPROTECTED_UTURN_COST;
			default:
				return RouteDataObjectAttribute.UNPROTECTED_STRAIGHT_COST;
		}
	}

	private static boolean isProtectedApproach(RouteDataObject road, int point, boolean travelPositiveWay) {
		SignalInfo signal = getApplicableTrafficSignal(road, point, travelPositiveWay);
		return signal.vehicleSignal || signal.crossingSignal;
	}

	private static SignalInfo getApplicableTrafficSignal(RouteDataObject road, int point,
			boolean travelPositiveWay) {
		SignalInfo signal = new SignalInfo();
		int[] pointTypes = road.getPointTypes(point);
		String signalDirection = null;
		String direction = null;
		RouteRegion region = road.region;
		if (pointTypes != null && region != null) {
			for (int type : pointTypes) {
				RouteTypeRule rule = region.quickGetEncodingRule(type);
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
		if (region != null) {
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
		String trimmed = applicableDirection.trim();
		if ("forward".equalsIgnoreCase(trimmed)) {
			applies = travelPositiveWay;
		} else if ("backward".equalsIgnoreCase(trimmed)) {
			applies = !travelPositiveWay;
		} else {
			applies = true;
		}
		return applies ? signal : new SignalInfo();
	}

	private static double bearing(int x1, int y1, int x2, int y2) {
		double dx = (double) x2 - x1;
		double dy = (double) y1 - y2;
		if (dx == 0 && dy == 0) {
			return 0;
		}
		return Math.atan2(dx, dy);
	}

	private enum MovementType {
		LEFT,
		RIGHT,
		STRAIGHT,
		UTURN
	}

	private enum Sector {
		BACK,
		FRONT,
		INNER,
		OUTER
	}

	public static class NodeContext {
		private final List<Leg> legs = new ArrayList<>();

		public boolean isConflictNode() {
			return legs.size() > 2;
		}
	}

	private static class Leg {
		private final RouteDataObject road;
		private final int nodePoint;
		private final int otherPoint;
		private final double bearing;

		private Leg(RouteDataObject road, int nodePoint, int otherPoint, double bearing) {
			this.road = road;
			this.nodePoint = nodePoint;
			this.otherPoint = otherPoint;
			this.bearing = bearing;
		}
	}

	private static class SectorRoad {
		private final Sector sector;
		private final RouteDataObject road;

		private SectorRoad(Sector sector, RouteDataObject road) {
			this.sector = sector;
			this.road = road;
		}
	}

	private static class SignalInfo {
		private boolean vehicleSignal;
		private boolean crossingSignal;
	}
}
