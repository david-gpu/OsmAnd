package net.osmand.shared.routing

import net.osmand.shared.util.KMapUtils
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2

private fun normalizeConflictAngle360(angle: Double): Double {
	var result = angle
	while (result < 0) {
		result += 2 * PI
	}
	while (result >= 2 * PI) {
		result -= 2 * PI
	}
	return result
}

open class JunctionConflictConfiguration(
	laneTimeSeconds: Double,
	laneChangeTimeSeconds: Double,
	exemptHighways: Set<String>?
) {

	private val laneTimeSecondsValue: Double = sanitizeWeight(laneTimeSeconds)
	private val laneChangeTimeSecondsValue: Double = sanitizeWeight(laneChangeTimeSeconds)
	private val exemptHighwaysValue: Set<String>
	private val exemptHighwaysLowerCase: Set<String>

	init {
		val copy = LinkedHashSet<String>()
		exemptHighways?.forEach {
			val trimmed = it.trim()
			if (trimmed.isNotEmpty()) {
				copy.add(trimmed)
			}
		}
		this.exemptHighwaysValue = copy
		val lower = LinkedHashSet<String>()
		copy.forEach { lower.add(it.lowercase()) }
		this.exemptHighwaysLowerCase = lower
	}

	fun getLaneTimeSeconds(): Double = laneTimeSecondsValue

	fun getLaneChangeTimeSeconds(): Double = laneChangeTimeSecondsValue

	fun getLaneTime(): Double = laneTimeSecondsValue

	fun getLaneChangeTime(): Double = laneChangeTimeSecondsValue

	fun getConflictLaneTimeSeconds(): Double = laneTimeSecondsValue

	fun getConflictLaneChangeTimeSeconds(): Double = laneChangeTimeSecondsValue

	fun getExemptHighways(): Set<String> = exemptHighwaysValue

	fun isEnabled(): Boolean = laneTimeSecondsValue > 0 || laneChangeTimeSecondsValue > 0

	fun isExemptHighway(highway: String?): Boolean =
		highway != null && exemptHighwaysLowerCase.contains(highway.trim().lowercase())

	fun isExempt(highway: String?): Boolean = isExemptHighway(highway)

	companion object {
		fun disabled(): JunctionConflictConfiguration = JunctionConflictConfiguration(0.0, 0.0, emptySet())

		fun parseExemptHighways(value: String?): Set<String> {
			val result = LinkedHashSet<String>()
			value?.split(",")?.forEach {
				val trimmed = it.trim()
				if (trimmed.isNotEmpty()) {
					result.add(trimmed)
				}
			}
			return result
		}

		private fun sanitizeWeight(value: Double): Double =
			if (value.isNaN() || value.isInfinite() || value < 0) 0.0 else value
	}
}

class ConflictCostConfiguration(
	laneTimeSeconds: Double,
	laneChangeTimeSeconds: Double,
	exemptHighways: Set<String>?
) : JunctionConflictConfiguration(laneTimeSeconds, laneChangeTimeSeconds, exemptHighways) {

	companion object {
		fun disabled(): ConflictCostConfiguration = ConflictCostConfiguration(0.0, 0.0, emptySet())

		fun parseExemptHighways(value: String?): Set<String> =
			JunctionConflictConfiguration.parseExemptHighways(value)
	}
}

class JunctionConflictModel(private val configuration: JunctionConflictConfiguration) {

	private companion object {
		private val STRAIGHT_ANGLE = PI / 6.0
		private val UTURN_ANGLE = PI * 5.0 / 6.0
		private val HALF_PI = PI / 2.0
		private val HALF_PI_LIMIT = HALF_PI - 1e-7
		private val ANGLE_EPS = 1e-9
	}

	enum class MovementType {
		STRAIGHT,
		INNER_TURN,
		OUTER_TURN,
		UTURN
	}

	class Leg(
		val roadId: Long,
		val nodePointIndex: Int,
		val otherPointIndex: Int,
		bearing: Double,
		incomingLanes: Int,
		outgoingLanes: Int,
		val motor: Boolean,
		val incomingTurnLanes: String?,
		val protectedApproach: Boolean
	) {
		val bearing: Double = KMapUtils.alignAngleDifference(bearing)
		val incomingLanes: Int = maxOf(0, incomingLanes)
		val outgoingLanes: Int = maxOf(0, outgoingLanes)

		constructor(
			bearing: Double, incomingLanes: Int, outgoingLanes: Int, motor: Boolean,
			incomingTurnLanes: String?, protectedApproach: Boolean
		) : this(0L, 0, 0, bearing, incomingLanes, outgoingLanes, motor, incomingTurnLanes, protectedApproach)

		val conflictIncomingLanes: Int
			get() = if (motor) incomingLanes else 0

		fun matches(roadId: Long, nodePointIndex: Int, otherPointIndex: Int): Boolean =
			this.roadId == roadId && this.nodePointIndex == nodePointIndex && this.otherPointIndex == otherPointIndex
	}

	class NodeContext(legs: List<Leg>, val leftSideNavigation: Boolean) {
		val legs: List<Leg> = legs.sortedBy { normalizeConflictAngle360(it.bearing) }

		fun isConflictNode(): Boolean = legs.size > 2

		fun findLeg(roadId: Long, nodePointIndex: Int, otherPointIndex: Int): Leg? =
			legs.firstOrNull { it.matches(roadId, nodePointIndex, otherPointIndex) }
	}

	class MovementCost(
		val movementType: MovementType,
		val conflictLanes: Int,
		val approachLaneChanges: Int,
		val outgoingLaneChanges: Int,
		val conflictSeconds: Double,
		val laneChangeSeconds: Double,
		val totalSeconds: Double
	) {
		val laneChanges: Int
			get() = approachLaneChanges + outgoingLaneChanges

		fun getTotalCost(): Double = totalSeconds

		fun getConflictLaneCount(): Int = conflictLanes

		fun getLaneChangeCount(): Int = laneChanges

		companion object {
			fun zero(movementType: MovementType): MovementCost =
				MovementCost(movementType, 0, 0, 0, 0.0, 0.0, 0.0)
		}
	}

	private class DirectionalLanes(val forward: Int, val backward: Int)

	fun getConfiguration(): JunctionConflictConfiguration = configuration

	fun isEnabled(): Boolean = configuration.isEnabled()

	fun buildNodeContext(
		ctx: RoutingContext, currentSegment: RouteSegment, connectedNextSegment: RouteSegment?,
		nodeX: Int, nodeY: Int, reverseWaySearch: Boolean
	): NodeContext {
		val legs = ArrayList<Leg>()
		var iter = connectedNextSegment
		while (iter != null) {
			addLeg(legs, iter.initRouteSegment(true), nodeX, nodeY)
			addLeg(legs, iter.initRouteSegment(false), nodeX, nodeY)
			iter = iter.getNext()
		}
		return NodeContext(legs, ctx.leftSideNavigation)
	}

	private fun addLeg(legs: MutableList<Leg>, out: RouteSegment?, nodeX: Int, nodeY: Int) {
		if (out == null) {
			return
		}
		val road = out.getRoad()
		val nodePoint = out.segStart.toInt()
		val otherPoint = out.segEnd.toInt()
		if (legs.any { it.matches(road.id, nodePoint, otherPoint) }) {
			return
		}
		val otherX = road.getPoint31XTile(otherPoint)
		val otherY = road.getPoint31YTile(otherPoint)
		val bearing = bearing(nodeX, nodeY, otherX, otherY)
		val oneway = getRoadOneway(road)
		val lanes = getDirectionalLanes(road, oneway)
		val rayPositive = out.isPositive()
		val outgoingLanes = if (rayPositive) lanes.forward else lanes.backward
		val incomingLanes = if (rayPositive) lanes.backward else lanes.forward
		val motor = isMotorLeg(road, configuration)
		val incomingPositive = !rayPositive
		val turnLanes = getTurnLanes(road, oneway, incomingPositive)
		val protectedApproach = hasApplicableTrafficSignal(road, nodePoint, incomingPositive)
		legs.add(
			Leg(
				road.id, nodePoint, otherPoint, bearing, incomingLanes, outgoingLanes,
				motor, turnLanes, protectedApproach
			)
		)
	}

	fun calculateMovementCost(
		node: NodeContext?, incomingSegment: RouteSegment?, outgoingSegment: RouteSegment?,
		reverseWaySearch: Boolean
	): MovementCost {
		if (node == null || incomingSegment == null || outgoingSegment == null) {
			return MovementCost.zero(MovementType.STRAIGHT)
		}
		val incomingNodePoint = if (reverseWaySearch) incomingSegment.segStart.toInt()
		else incomingSegment.segEnd.toInt()
		val incomingOtherPoint = if (reverseWaySearch) incomingSegment.segEnd.toInt()
		else incomingSegment.segStart.toInt()
		val outgoingNodePoint = if (reverseWaySearch) outgoingSegment.segEnd.toInt()
		else outgoingSegment.segStart.toInt()
		val outgoingOtherPoint = if (reverseWaySearch) outgoingSegment.segStart.toInt()
		else outgoingSegment.segEnd.toInt()
		val incoming = node.findLeg(incomingSegment.getRoad().id, incomingNodePoint, incomingOtherPoint)
		val outgoing = node.findLeg(outgoingSegment.getRoad().id, outgoingNodePoint, outgoingOtherPoint)
		if (incoming == null || outgoing == null) {
			return MovementCost.zero(MovementType.STRAIGHT)
		}
		return calculateMovementCost(node, incoming, outgoing)
	}

	fun calculateCost(node: NodeContext?, incoming: Leg?, outgoing: Leg?): MovementCost =
		calculateMovementCost(node, incoming, outgoing)

	fun calculateMovementCost(node: NodeContext?, incoming: Leg?, outgoing: Leg?): MovementCost {
		if (node == null || incoming == null || outgoing == null) {
			return MovementCost.zero(MovementType.STRAIGHT)
		}
		val aheadDirection = KMapUtils.alignAngleDifference(incoming.bearing + PI)
		val outgoingDirection = outgoing.bearing
		val deflection = KMapUtils.alignAngleDifference(outgoingDirection - aheadDirection)
		val movementType = classifyMovement(deflection, node.leftSideNavigation)
		val aheadLeg = findAheadLeg(node, aheadDirection)
		val mergeLeg = findMergeLeg(node, outgoingDirection, outgoing)
		val protectedApproach = incoming.protectedApproach
		var conflictLanes = 0
		var approachChanges = 0
		var outgoingChanges = 0
		when (movementType) {
			MovementType.INNER_TURN -> {
				if (protectedApproach) {
					if (aheadLeg != null) {
						conflictLanes += aheadLeg.conflictIncomingLanes
					}
				} else {
					val sector = getInnerSectorLegs(node, aheadDirection, deflection, aheadLeg, incoming, outgoing)
					for (leg in sector) {
						conflictLanes += leg.conflictIncomingLanes
					}
					if (mergeLeg != null && !containsLeg(sector, mergeLeg) && mergeLeg !== outgoing
						&& mergeLeg !== incoming && mergeLeg.conflictIncomingLanes > 0
					) {
						conflictLanes += 1
					}
				}
				approachChanges = calculateApproachLaneChanges(incoming, movementType, node.leftSideNavigation)
				outgoingChanges = maxOf(0, outgoing.outgoingLanes - 1)
			}
			MovementType.STRAIGHT -> {
				if (!protectedApproach) {
					for (leg in node.legs) {
						if (leg === incoming || leg === outgoing || leg === aheadLeg) {
							continue
						}
						conflictLanes += leg.conflictIncomingLanes
					}
				}
				approachChanges = calculateApproachLaneChanges(incoming, movementType, node.leftSideNavigation)
			}
			MovementType.OUTER_TURN -> {
				if (!protectedApproach && mergeLeg != null && mergeLeg !== incoming && mergeLeg !== outgoing
					&& mergeLeg.conflictIncomingLanes > 0
				) {
					conflictLanes += 1
				}
				approachChanges = calculateApproachLaneChanges(incoming, movementType, node.leftSideNavigation)
			}
			MovementType.UTURN -> {
				val oncomingIncomingRoad = if (incoming.motor) incoming.outgoingLanes else 0
				if (protectedApproach) {
					conflictLanes += oncomingIncomingRoad
				} else {
					for (leg in node.legs) {
						if (leg === incoming) {
							continue
						}
						conflictLanes += leg.conflictIncomingLanes
					}
					conflictLanes += oncomingIncomingRoad
				}
				approachChanges = calculateApproachLaneChanges(incoming, movementType, node.leftSideNavigation)
			}
		}
		val onlyMotorLegs = incoming.motor && outgoing.motor
		if (!onlyMotorLegs) {
			val motorToNonMotorOuterTurn = incoming.motor && !outgoing.motor &&
				movementType == MovementType.OUTER_TURN
			conflictLanes = if (motorToNonMotorOuterTurn) 0 else getTotalIncomingMotorLanes(node)
		}
		val laneChanges = approachChanges + outgoingChanges
		val conflictSeconds = conflictLanes * configuration.getLaneTimeSeconds()
		val laneChangeSeconds = laneChanges * configuration.getLaneChangeTimeSeconds()
		return MovementCost(
			movementType, conflictLanes, approachChanges, outgoingChanges,
			conflictSeconds, laneChangeSeconds, conflictSeconds + laneChangeSeconds
		)
	}

	private fun getTotalIncomingMotorLanes(node: NodeContext): Int {
		var total = 0
		for (leg in node.legs) {
			total += leg.conflictIncomingLanes
		}
		return total
	}

	private fun classifyMovement(deflection: Double, leftSideNavigation: Boolean): MovementType {
		val abs = abs(deflection)
		if (abs <= STRAIGHT_ANGLE + ANGLE_EPS) {
			return MovementType.STRAIGHT
		}
		if (abs >= UTURN_ANGLE - ANGLE_EPS) {
			return MovementType.UTURN
		}
		val inner = if (leftSideNavigation) deflection > 0 else deflection < 0
		return if (inner) MovementType.INNER_TURN else MovementType.OUTER_TURN
	}

	private fun findAheadLeg(node: NodeContext, aheadDirection: Double): Leg? {
		var best: Leg? = null
		var bestDistance = Double.MAX_VALUE
		for (leg in node.legs) {
			val distance = abs(KMapUtils.alignAngleDifference(leg.bearing - aheadDirection))
			if (distance < bestDistance - ANGLE_EPS) {
				bestDistance = distance
				best = leg
			}
		}
		return if (bestDistance < HALF_PI_LIMIT) best else null
	}

	private fun findMergeLeg(node: NodeContext, outgoingDirection: Double, outgoing: Leg): Leg? {
		val oppositeOutgoing = KMapUtils.alignAngleDifference(outgoingDirection + PI)
		var best: Leg? = null
		var bestDistance = Double.MAX_VALUE
		for (leg in node.legs) {
			if (leg === outgoing) {
				continue
			}
			val distance = abs(KMapUtils.alignAngleDifference(leg.bearing - oppositeOutgoing))
			if (distance < bestDistance - ANGLE_EPS) {
				bestDistance = distance
				best = leg
			}
		}
		return if (bestDistance < HALF_PI_LIMIT) best else null
	}

	private fun getInnerSectorLegs(
		node: NodeContext, aheadDirection: Double, deflection: Double,
		aheadLeg: Leg?, incoming: Leg, outgoing: Leg
	): List<Leg> {
		val result = ArrayList<Leg>()
		for (leg in node.legs) {
			if (leg === incoming || leg === outgoing) {
				continue
			}
			var include = leg === aheadLeg
			if (!include) {
				val delta = KMapUtils.alignAngleDifference(leg.bearing - aheadDirection)
				include = if (deflection > 0) {
					delta > ANGLE_EPS && delta < deflection - ANGLE_EPS
				} else {
					delta < -ANGLE_EPS && delta > deflection + ANGLE_EPS
				}
			}
			if (include) {
				result.add(leg)
			}
		}
		return result
	}

	private fun containsLeg(legs: List<Leg>, target: Leg): Boolean = legs.any { it === target }

	private fun calculateApproachLaneChanges(
		incoming: Leg, movementType: MovementType, leftSideNavigation: Boolean
	): Int {
		val turnLanes = incoming.incomingTurnLanes
		val tokens = if (!turnLanes.isNullOrBlank()) turnLanes.split("|").toTypedArray() else null
		val laneCount = if (tokens != null && tokens.isNotEmpty()) tokens.size else incoming.incomingLanes
		if (laneCount <= 1) {
			return 0
		}
		val outermost = if (leftSideNavigation) 0 else laneCount - 1
		if (tokens != null && tokens.size > 1) {
			val matching = findClosestMatchingLane(tokens, movementType, leftSideNavigation)
			if (matching >= 0) {
				return abs(matching - outermost)
			}
		}
		if (movementType == MovementType.INNER_TURN) {
			val innermost = if (leftSideNavigation) laneCount - 1 else 0
			return abs(innermost - outermost)
		}
		return 0
	}

	private fun findClosestMatchingLane(
		tokens: Array<String>, movementType: MovementType, leftSideNavigation: Boolean
	): Int {
		val count = tokens.size
		for (distance in 0 until count) {
			val index = if (leftSideNavigation) distance else count - 1 - distance
			if (laneServes(tokens[index], movementType, leftSideNavigation)) {
				return index
			}
		}
		return -1
	}

	private fun laneServes(token: String?, movementType: MovementType, leftSideNavigation: Boolean): Boolean {
		if (token == null) {
			return false
		}
		for (raw in token.split(";")) {
			val part = raw.trim().lowercase()
			if (part.isEmpty()) {
				continue
			}
			when (movementType) {
				MovementType.STRAIGHT -> if (isStraightLane(part)) return true
				MovementType.UTURN -> if (isUTurnLane(part)) return true
				MovementType.INNER_TURN -> {
					val side = if (leftSideNavigation) "right" else "left"
					if (isTurnLane(part, side)) return true
				}
				MovementType.OUTER_TURN -> {
					val side = if (leftSideNavigation) "left" else "right"
					if (isTurnLane(part, side)) return true
				}
			}
		}
		return false
	}

	private fun isStraightLane(part: String): Boolean =
		part == "none" || part.contains("through") || part.contains("straight") ||
			part == "merge_to_left" || part == "merge_to_right"

	private fun isUTurnLane(part: String): Boolean =
		part.contains("reverse") || part.contains("uturn") || part.contains("u_turn") ||
			part.contains("u-turn")

	private fun isTurnLane(part: String, side: String): Boolean {
		if (isUTurnLane(part) || part.contains("merge_to")) {
			return false
		}
		return part.contains(side)
	}

	private fun isMotorLeg(road: RouteDataObject, configuration: JunctionConflictConfiguration): Boolean {
		var highway: String? = null
		if (road.region != null && road.types != null) {
			highway = road.getHighway()
			if (highway == null) {
				highway = road.getValue("highway")
			}
		}
		if (configuration.isExemptHighway(highway)) {
			return false
		}
		if (equalsNo(getRoadValue(road, "motor_vehicle"))) {
			return false
		}
		if (equalsNo(getRoadValue(road, "access"))) {
			return false
		}
		return true
	}

	private fun equalsNo(value: String?): Boolean = value != null && "no".equals(value.trim(), ignoreCase = true)

	private fun getRoadValue(road: RouteDataObject, tag: String): String? {
		if (road.region == null || road.types == null) {
			return null
		}
		return road.getValue(tag)
	}

	private fun getDirectionalLanes(road: RouteDataObject, oneway: Int): DirectionalLanes {
		var lanes = parsePositiveInt(getRoadValue(road, "lanes"))
		if (lanes == null && road.region != null && road.types != null) {
			val parsed = road.getLanes()
			if (parsed > 0) {
				lanes = parsed
			}
		}
		val forward = parsePositiveInt(getRoadValue(road, "lanes:forward"))
		val backward = parsePositiveInt(getRoadValue(road, "lanes:backward"))
		var forwardLanes: Int
		var backwardLanes: Int
		if (oneway > 0) {
			forwardLanes = forward ?: lanes ?: 1
			backwardLanes = 0
		} else if (oneway < 0) {
			backwardLanes = backward ?: lanes ?: 1
			forwardLanes = 0
		} else if (forward != null || backward != null) {
			if (forward != null && backward != null) {
				forwardLanes = forward
				backwardLanes = backward
			} else if (forward != null) {
				forwardLanes = forward
				backwardLanes = if (lanes != null && lanes > forward) lanes - forward else 1
			} else {
				backwardLanes = backward!!
				forwardLanes = if (lanes != null && lanes > backward) lanes - backward else 1
			}
		} else if (lanes != null) {
			if (lanes <= 1) {
				forwardLanes = 1
				backwardLanes = 1
			} else {
				forwardLanes = (lanes + 1) / 2
				backwardLanes = lanes / 2
			}
		} else {
			forwardLanes = 1
			backwardLanes = 1
		}
		return DirectionalLanes(forwardLanes, backwardLanes)
	}

	private fun parsePositiveInt(value: String?): Int? {
		if (value == null) {
			return null
		}
		val trimmed = value.trim()
		if (trimmed.isEmpty()) {
			return null
		}
		var index = 0
		while (index < trimmed.length && trimmed[index].isDigit()) {
			index++
		}
		if (index == 0) {
			return null
		}
		val parsed = trimmed.substring(0, index).toIntOrNull() ?: return null
		return if (parsed > 0) parsed else null
	}

	private fun getTurnLanes(road: RouteDataObject, oneway: Int, travelPositive: Boolean): String? {
		val plain = getRoadValue(road, "turn:lanes")
		val forward = getRoadValue(road, "turn:lanes:forward")
		val backward = getRoadValue(road, "turn:lanes:backward")
		var result: String?
		if (oneway == 0) {
			result = if (travelPositive) forward else backward
			if (result == null) {
				result = plain
			}
		} else {
			result = plain
			if (result == null) {
				result = if (travelPositive) forward else backward
			}
		}
		return result
	}

	private fun hasApplicableTrafficSignal(
		road: RouteDataObject, point: Int, travelPositiveWay: Boolean
	): Boolean {
		val pointTypes = road.getPointTypes(point)
		var hasSignal = false
		var signalDirection: String? = null
		var direction: String? = null
		val region = road.region
		if (pointTypes != null && region != null) {
			for (type in pointTypes) {
				val rule = region.quickGetEncodingRule(type) ?: continue
				val tag = rule.getTag()
				val value = rule.getValue()
				if (value != null && value.lowercase().startsWith("traffic_signals")) {
					hasSignal = true
				}
				if ("traffic_signals:direction".equals(tag, ignoreCase = true) && value != null) {
					signalDirection = value
				} else if ("direction".equals(tag, ignoreCase = true) && value != null) {
					direction = value
				}
			}
		}
		if (!hasSignal) {
			return false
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
			return true
		}
		val trimmed = applicableDirection.trim()
		if ("forward".equals(trimmed, ignoreCase = true)) {
			return travelPositiveWay
		}
		if ("backward".equals(trimmed, ignoreCase = true)) {
			return !travelPositiveWay
		}
		return true
	}

	private fun getRoadOneway(road: RouteDataObject): Int {
		if (road.region == null || road.types == null) {
			return 0
		}
		return normalizeOneway(road.getOneway())
	}

	private fun normalizeOneway(oneway: Int): Int = if (oneway > 0) 1 else if (oneway < 0) -1 else 0

	private fun bearing(x1: Int, y1: Int, x2: Int, y2: Int): Double {
		val dx = (x2 - x1).toDouble()
		val dy = (y1 - y2).toDouble()
		if (dx == 0.0 && dy == 0.0) {
			return 0.0
		}
		return atan2(dx, dy)
	}

}
