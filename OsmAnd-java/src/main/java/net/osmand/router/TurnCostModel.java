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
		NodeContext context = new NodeContext();
		RouteSegment segment = connectedNextSegment;
		while (segment != null) {
			addLeg(context, segment.initRouteSegment(true), nodeX, nodeY);
			addLeg(context, segment.initRouteSegment(false), nodeX, nodeY);
			segment = segment.getNext();
		}
		return context;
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
		if (incomingRoad.getId() == outgoingRoad.getId()) {
			return 0;
		}
		int incomingNodePoint = reverseWaySearch
				? incomingSegment.getSegmentStart()
				: incomingSegment.getSegmentEnd();
		int incomingOtherPoint = reverseWaySearch
				? incomingSegment.getSegmentEnd()
				: incomingSegment.getSegmentStart();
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
		double deflection = MapUtils.alignAngleDifference(outgoingBearing - aheadDirection);
		MovementType movementType = classifyMovement(deflection);
		if (movementType == MovementType.STRAIGHT && isSameRoadContinuation(incomingRoad, outgoingRoad)) {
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
		addRoad(roads, classifySector(deflection), outgoingRoad);
		if (nodeContext != null) {
			for (Leg leg : nodeContext.legs) {
				double legDeflection = MapUtils.alignAngleDifference(leg.bearing - aheadDirection);
				addRoad(roads, classifySector(legDeflection), leg.road);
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

	private static void addRoad(List<SectorRoad> roads, Sector sector, RouteDataObject road) {
		roads.add(new SectorRoad(sector, road));
	}

	private static MovementType classifyMovement(double deflection) {
		double abs = Math.abs(deflection);
		if (abs <= STRAIGHT_ANGLE + ANGLE_EPS) {
			return MovementType.STRAIGHT;
		}
		if (abs >= UTURN_ANGLE - ANGLE_EPS) {
			return MovementType.UTURN;
		}
		return deflection < 0 ? MovementType.LEFT : MovementType.RIGHT;
	}

	private static boolean isSameRoadContinuation(RouteDataObject incomingRoad,
			RouteDataObject outgoingRoad) {
		String incomingName = incomingRoad.getValue("name");
		String outgoingName = outgoingRoad.getValue("name");
		if (incomingName != null && !incomingName.isEmpty() && incomingName.equals(outgoingName)) {
			return true;
		}
		String incomingRef = incomingRoad.getValue("ref");
		String outgoingRef = outgoingRoad.getValue("ref");
		return incomingRef != null && !incomingRef.isEmpty() && incomingRef.equals(outgoingRef);
	}

	private static Sector classifySector(double deflection) {
		double abs = Math.abs(deflection);
		if (abs <= STRAIGHT_ANGLE + ANGLE_EPS) {
			return Sector.FRONT;
		}
		if (abs >= UTURN_ANGLE - ANGLE_EPS) {
			return Sector.BACK;
		}
		return deflection < 0 ? Sector.INNER : Sector.OUTER;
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
