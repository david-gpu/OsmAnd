package net.osmand.shared.routing

import net.osmand.shared.util.KMapUtils
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2

class TurnCostModel(private val router: GeneralRouter) {

	fun buildNodeContext(
		currentSegment: RouteSegment, connectedNextSegment: RouteSegment?, nodeX: Int, nodeY: Int
	): NodeContext {
		return buildNodeContext(currentSegment, connectedNextSegment, null, nodeX, nodeY)
	}

	fun buildNodeContext(
		currentSegment: RouteSegment, connectedNextSegment: RouteSegment?, turnCostSegment: RouteSegment?,
		nodeX: Int, nodeY: Int
	): NodeContext {
		val context = NodeContext()
		addNodeContextSegments(context, connectedNextSegment, nodeX, nodeY)
		addNodeContextSegments(context, turnCostSegment, nodeX, nodeY)
		return context
	}

	private fun addNodeContextSegments(
		context: NodeContext, segmentArg: RouteSegment?, nodeX: Int, nodeY: Int
	) {
		var segment = segmentArg
		while (segment != null) {
			addLeg(context, segment.initRouteSegment(true), nodeX, nodeY)
			addLeg(context, segment.initRouteSegment(false), nodeX, nodeY)
			segment = segment.next
		}
	}

	private fun addLeg(context: NodeContext, out: RouteSegment?, nodeX: Int, nodeY: Int) {
		if (out == null) {
			return
		}
		val road = out.getRoad()
		val nodePoint = out.getSegmentStart().toInt()
		val otherPoint = out.getSegmentEnd().toInt()
		for (leg in context.legs) {
			if (leg.road.getId() == road.getId() && leg.nodePoint == nodePoint &&
				leg.otherPoint == otherPoint
			) {
				return
			}
		}
		val x = road.getPoint31XTile(otherPoint)
		val y = road.getPoint31YTile(otherPoint)
		if (x != nodeX || y != nodeY) {
			context.legs.add(Leg(road, nodePoint, otherPoint, bearing(nodeX, nodeY, x, y)))
		}
	}

	fun calculateTurnCost(
		currentSegment: RouteSegment, nextSegment: RouteSegment?, reverseWaySearch: Boolean,
		leftSideNavigation: Boolean, nodeContext: NodeContext?
	): Double {
		if (nextSegment == null) {
			return 0.0
		}
		val incomingSegment: RouteSegment
		val outgoingSegment: RouteSegment
		if (reverseWaySearch) {
			incomingSegment = nextSegment
			outgoingSegment = currentSegment
		} else {
			incomingSegment = currentSegment
			outgoingSegment = nextSegment
		}
		val incomingRoad = incomingSegment.getRoad()
		val outgoingRoad = outgoingSegment.getRoad()
		val incomingNodePoint = if (reverseWaySearch) {
			incomingSegment.getSegmentStart().toInt()
		} else {
			incomingSegment.getSegmentEnd().toInt()
		}
		val incomingOtherPoint = if (reverseWaySearch) {
			incomingSegment.getSegmentEnd().toInt()
		} else {
			incomingSegment.getSegmentStart().toInt()
		}
		val outgoingNodePoint = if (reverseWaySearch) {
			outgoingSegment.getSegmentEnd().toInt()
		} else {
			outgoingSegment.getSegmentStart().toInt()
		}
		val outgoingOtherPoint = if (reverseWaySearch) {
			outgoingSegment.getSegmentStart().toInt()
		} else {
			outgoingSegment.getSegmentEnd().toInt()
		}
		val nodeX = incomingRoad.getPoint31XTile(incomingNodePoint)
		val nodeY = incomingRoad.getPoint31YTile(incomingNodePoint)
		val incomingBearing = bearing(
			nodeX, nodeY,
			incomingRoad.getPoint31XTile(incomingOtherPoint),
			incomingRoad.getPoint31YTile(incomingOtherPoint)
		)
		val outgoingBearing = bearing(
			nodeX, nodeY,
			outgoingRoad.getPoint31XTile(outgoingOtherPoint),
			outgoingRoad.getPoint31YTile(outgoingOtherPoint)
		)
		val aheadDirection = KMapUtils.alignAngleDifference(incomingBearing + PI)
		val outgoingDeflection = KMapUtils.alignAngleDifference(outgoingBearing - aheadDirection)

		val legs = mutableListOf<Leg>()
		nodeContext?.legs?.let { legs.addAll(it) }
		var matchedOutgoingLeg: Leg? = null
		for (leg in legs) {
			if (leg.road.getId() == outgoingRoad.getId() &&
				leg.nodePoint == outgoingNodePoint &&
				leg.otherPoint == outgoingOtherPoint
			) {
				matchedOutgoingLeg = leg
				break
			}
		}
		val outgoingLeg = matchedOutgoingLeg ?: Leg(
			outgoingRoad, outgoingNodePoint, outgoingOtherPoint, outgoingBearing
		).also { legs.add(it) }
		val frontLeg = selectFrontLeg(incomingRoad, aheadDirection, legs)
		val outgoingSector = classifySector(outgoingLeg, outgoingDeflection, frontLeg)
		val movementType = movementTypeForSector(outgoingSector)
		if (movementType == MovementType.STRAIGHT && (nodeContext == null || !nodeContext.isConflictNode())) {
			return 0.0
		}
		val incomingPositive = if (reverseWaySearch) {
			!incomingSegment.isPositive()
		} else {
			incomingSegment.isPositive()
		}
		val protectedApproach = isProtectedApproach(incomingRoad, incomingNodePoint, incomingPositive)
		val attribute = getTurnCostAttribute(movementType, protectedApproach)
		val sectors = getSectors(movementType, protectedApproach, leftSideNavigation)

		val roads = mutableListOf<SectorRoad>()
		addRoad(roads, Sector.BACK, incomingRoad)
		addRoad(roads, outgoingSector, outgoingRoad)
		nodeContext?.legs?.forEach { leg ->
			val legDeflection = KMapUtils.alignAngleDifference(leg.bearing - aheadDirection)
			addRoad(roads, classifySector(leg, legDeflection, frontLeg), leg.road)
		}
		var maxCost = 0.0
		for (road in roads) {
			if (road.sector !in sectors) {
				continue
			}
			val cost = router.evaluateTurnCost(road.road, attribute)
			if (cost.isInfinite()) {
				return cost
			}
			if (cost > maxCost) {
				maxCost = cost
			}
		}
		return maxCost
	}

	private fun selectFrontLeg(
		incomingRoad: RouteDataObject, aheadDirection: Double, legs: List<Leg>
	): Leg? {
		val candidates = legs.filter {
			abs(KMapUtils.alignAngleDifference(it.bearing - aheadDirection)) <= STRAIGHT_ANGLE + ANGLE_EPS
		}
		if (candidates.isEmpty()) {
			return null
		}
		val incomingName = incomingRoad.getValue("name")
		val namedCandidates = if (!incomingName.isNullOrEmpty()) {
			candidates.filter { incomingName == it.road.getValue("name") }
		} else {
			emptyList()
		}
		val pool = if (namedCandidates.isNotEmpty()) namedCandidates else candidates
		var best: Leg? = null
		var bestDeflection = 0.0
		for (candidate in pool) {
			val current = best
			val candidateDeflection = abs(
				KMapUtils.alignAngleDifference(candidate.bearing - aheadDirection)
			)
			if (current == null || candidateDeflection < bestDeflection - ANGLE_EPS ||
				(abs(candidateDeflection - bestDeflection) <= ANGLE_EPS &&
					isDeterministicTieBreakWinner(candidate, current))
			) {
				best = candidate
				bestDeflection = candidateDeflection
			}
		}
		return best
	}

	private fun isDeterministicTieBreakWinner(candidate: Leg, current: Leg): Boolean {
		if (candidate.road.getId() != current.road.getId()) {
			return candidate.road.getId() < current.road.getId()
		}
		if (candidate.nodePoint != current.nodePoint) {
			return candidate.nodePoint < current.nodePoint
		}
		return candidate.otherPoint < current.otherPoint
	}

	private fun classifySector(leg: Leg, deflection: Double, frontLeg: Leg?): Sector {
		if (leg === frontLeg) {
			return Sector.FRONT
		}
		val absDeflection = abs(deflection)
		if (absDeflection >= UTURN_ANGLE - ANGLE_EPS) {
			return Sector.BACK
		}
		return if (deflection < 0) Sector.INNER else Sector.OUTER
	}

	private fun movementTypeForSector(sector: Sector): MovementType = when (sector) {
		Sector.FRONT -> MovementType.STRAIGHT
		Sector.INNER -> MovementType.LEFT
		Sector.OUTER -> MovementType.RIGHT
		Sector.BACK -> MovementType.UTURN
	}

	private fun addRoad(roads: MutableList<SectorRoad>, sector: Sector, road: RouteDataObject) {
		roads.add(SectorRoad(sector, road))
	}

	private fun getSectors(
		movementType: MovementType, protectedApproach: Boolean, leftSideNavigation: Boolean
	): Set<Sector> {
		val sectors: Set<Sector> = when (movementType) {
			MovementType.STRAIGHT -> if (protectedApproach) {
				setOf(Sector.BACK, Sector.FRONT, Sector.OUTER)
			} else {
				ALL_SECTORS
			}
			MovementType.LEFT -> if (protectedApproach) {
				setOf(Sector.BACK, Sector.FRONT, Sector.INNER)
			} else {
				ALL_SECTORS
			}
			MovementType.RIGHT -> if (protectedApproach) {
				setOf(Sector.BACK)
			} else {
				setOf(Sector.BACK, Sector.FRONT, Sector.INNER)
			}
			MovementType.UTURN -> if (protectedApproach) {
				setOf(Sector.BACK, Sector.FRONT, Sector.OUTER)
			} else {
				ALL_SECTORS
			}
		}
		if (!leftSideNavigation) {
			return sectors
		}
		return sectors.map { mirrorSector(it) }.toSet()
	}

	private fun mirrorSector(sector: Sector): Sector = when (sector) {
		Sector.INNER -> Sector.OUTER
		Sector.OUTER -> Sector.INNER
		else -> sector
	}

	private fun getTurnCostAttribute(
		movementType: MovementType, protectedApproach: Boolean
	): GeneralRouter.RouteDataObjectAttribute = when (movementType) {
		MovementType.LEFT -> if (protectedApproach) {
			GeneralRouter.RouteDataObjectAttribute.PROTECTED_LEFT_TURN_COST
		} else {
			GeneralRouter.RouteDataObjectAttribute.UNPROTECTED_LEFT_TURN_COST
		}
		MovementType.RIGHT -> if (protectedApproach) {
			GeneralRouter.RouteDataObjectAttribute.PROTECTED_RIGHT_TURN_COST
		} else {
			GeneralRouter.RouteDataObjectAttribute.UNPROTECTED_RIGHT_TURN_COST
		}
		MovementType.STRAIGHT -> if (protectedApproach) {
			GeneralRouter.RouteDataObjectAttribute.PROTECTED_STRAIGHT_COST
		} else {
			GeneralRouter.RouteDataObjectAttribute.UNPROTECTED_STRAIGHT_COST
		}
		MovementType.UTURN -> if (protectedApproach) {
			GeneralRouter.RouteDataObjectAttribute.PROTECTED_UTURN_COST
		} else {
			GeneralRouter.RouteDataObjectAttribute.UNPROTECTED_UTURN_COST
		}
	}

	private fun isProtectedApproach(road: RouteDataObject, point: Int, travelPositiveWay: Boolean): Boolean {
		val signal = getApplicableTrafficSignal(road, point, travelPositiveWay)
		return signal.vehicleSignal || signal.crossingSignal
	}

	private fun getApplicableTrafficSignal(
		road: RouteDataObject, point: Int, travelPositiveWay: Boolean
	): SignalInfo {
		val signal = SignalInfo()
		val pointTypes = road.getPointTypes(point)
		var signalDirection: String? = null
		var direction: String? = null
		val region = road.region
		if (pointTypes != null && region != null) {
			for (type in pointTypes) {
				val rule = region.quickGetEncodingRule(type) ?: continue
				val tag = rule.getTag()
				val value = rule.getValue()
				if (value != null) {
					val lower = value.lowercase()
					if (lower.startsWith("traffic_signals")) {
						if ("crossing".equals(tag, ignoreCase = true) ||
							"crossing:signals".equals(tag, ignoreCase = true)
						) {
							signal.crossingSignal = true
						} else {
							signal.vehicleSignal = true
						}
					} else if ("crossing:signals".equals(tag, ignoreCase = true) &&
						"yes".equals(value.trim(), ignoreCase = true)
					) {
						signal.crossingSignal = true
					}
				}
				if ("traffic_signals:direction".equals(tag, ignoreCase = true) && value != null) {
					signalDirection = value
				} else if ("direction".equals(tag, ignoreCase = true) && value != null) {
					direction = value
				}
			}
		}
		if (!signal.vehicleSignal && !signal.crossingSignal) {
			return signal
		}
		if (region != null) {
			if (signalDirection == null) {
				signalDirection = road.getValue(point, "traffic_signals:direction")
			}
			if (direction == null) {
				direction = road.getValue(point, "direction")
			}
		}
		val applicableDirection = signalDirection ?: direction
		if (applicableDirection.isNullOrBlank()) {
			return signal
		}
		val trimmed = applicableDirection.trim()
		val applies = when {
			"forward".equals(trimmed, ignoreCase = true) -> travelPositiveWay
			"backward".equals(trimmed, ignoreCase = true) -> !travelPositiveWay
			else -> true
		}
		return if (applies) signal else SignalInfo()
	}

	private fun bearing(x1: Int, y1: Int, x2: Int, y2: Int): Double {
		val dx = (x2 - x1).toDouble()
		val dy = (y1 - y2).toDouble()
		if (dx == 0.0 && dy == 0.0) {
			return 0.0
		}
		return atan2(dx, dy)
	}

	private enum class MovementType {
		LEFT,
		RIGHT,
		STRAIGHT,
		UTURN
	}

	private enum class Sector {
		BACK,
		FRONT,
		INNER,
		OUTER
	}

	class NodeContext internal constructor() {
		internal val legs = mutableListOf<Leg>()

		fun isConflictNode(): Boolean {
			return legs.size > 2
		}
	}

	internal class Leg internal constructor(
		internal val road: RouteDataObject,
		internal val nodePoint: Int,
		internal val otherPoint: Int,
		internal val bearing: Double
	)

	private class SectorRoad(
		val sector: Sector,
		val road: RouteDataObject
	)

	private class SignalInfo {
		var vehicleSignal: Boolean = false
		var crossingSignal: Boolean = false
	}

	companion object {
		private const val STRAIGHT_ANGLE = PI / 6.0
		private const val UTURN_ANGLE = PI * 5.0 / 6.0
		private const val ANGLE_EPS = 1e-9
		private val ALL_SECTORS = setOf(Sector.BACK, Sector.FRONT, Sector.INNER, Sector.OUTER)
	}
}
