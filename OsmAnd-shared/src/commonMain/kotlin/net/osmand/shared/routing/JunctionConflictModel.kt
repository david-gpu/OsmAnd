package net.osmand.shared.routing

import net.osmand.shared.util.KMapUtils
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.sqrt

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

open class JunctionConflictConfiguration @JvmOverloads constructor(
	laneConflictTimeSeconds: Double,
	laneMergeTimeSeconds: Double,
	exemptHighways: Set<String>?,
	vulnerableUser: Boolean = false,
	implicitBicycleLane: Boolean = false,
	signalizedCrossingFactor: Double = DEFAULT_SIGNALIZED_CROSSING_FACTOR,
	mergeLaneFactor: Double = DEFAULT_MERGE_LANE_FACTOR,
	permissiveTurnFactor: Double = DEFAULT_PERMISSIVE_TURN_FACTOR,
	oncomingFactor: Double = DEFAULT_ONCOMING_FACTOR,
	highwayCostMultipliers: Map<String, Double>? = null,
	defaultHighwayCostMultiplier: Double = DEFAULT_HIGHWAY_COST_MULTIPLIER,
	protectedBikeLaneCostBonus: Double = PROTECTED_BIKE_LANE_COST_BONUS
) {

	private val laneConflictTimeSecondsValue: Double = sanitizeWeight(laneConflictTimeSeconds)
	private val laneMergeTimeSecondsValue: Double = sanitizeWeight(laneMergeTimeSeconds)
	private val exemptHighwaysValue: Set<String>
	private val exemptHighwaysLowerCase: Set<String>
	private val vulnerableUserValue: Boolean = vulnerableUser
	private val implicitBicycleLaneValue: Boolean = vulnerableUser && implicitBicycleLane
	private val signalizedCrossingFactorValue: Double =
		sanitizeFactor(signalizedCrossingFactor, DEFAULT_SIGNALIZED_CROSSING_FACTOR)
	private val mergeLaneFactorValue: Double = sanitizeFactor(mergeLaneFactor, DEFAULT_MERGE_LANE_FACTOR)
	private val permissiveTurnFactorValue: Double =
		sanitizeFactor(permissiveTurnFactor, DEFAULT_PERMISSIVE_TURN_FACTOR)
	private val oncomingFactorValue: Double = sanitizeNonNegative(oncomingFactor, DEFAULT_ONCOMING_FACTOR)
	private val highwayCostMultipliersValue: Map<String, Double> =
		sanitizeHighwayCostMultipliers(highwayCostMultipliers)
	private val defaultHighwayCostMultiplierValue: Double =
		validateNonNegativeFinite(defaultHighwayCostMultiplier, "default highway cost multiplier")
	private val protectedBikeLaneCostBonusValue: Double =
		validateNonNegativeFinite(protectedBikeLaneCostBonus, "protected bike lane cost bonus")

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

	constructor(
		laneConflictTimeSeconds: Double,
		laneMergeTimeSeconds: Double,
		exemptHighways: Set<String>?,
		vulnerableUser: Boolean,
		implicitBicycleLane: Boolean,
		highwayCostMultipliers: Map<String, Double>?,
		defaultHighwayCostMultiplier: Double,
		protectedBikeLaneCostBonus: Double
	) : this(laneConflictTimeSeconds, laneMergeTimeSeconds, exemptHighways, vulnerableUser, implicitBicycleLane,
		DEFAULT_SIGNALIZED_CROSSING_FACTOR, DEFAULT_MERGE_LANE_FACTOR, DEFAULT_PERMISSIVE_TURN_FACTOR,
		DEFAULT_ONCOMING_FACTOR, highwayCostMultipliers, defaultHighwayCostMultiplier, protectedBikeLaneCostBonus)

	fun getLaneConflictTimeSeconds(): Double = laneConflictTimeSecondsValue

	fun getLaneMergeTimeSeconds(): Double = laneMergeTimeSecondsValue

	fun getExemptHighways(): Set<String> = exemptHighwaysValue

	fun isVulnerableUser(): Boolean = vulnerableUserValue

	fun isImplicitBicycleLane(): Boolean = implicitBicycleLaneValue

	fun getSignalizedCrossingFactor(): Double = signalizedCrossingFactorValue

	fun getMergeLaneFactor(): Double = mergeLaneFactorValue

	fun getPermissiveTurnFactor(): Double = permissiveTurnFactorValue

	fun getOncomingFactor(): Double = oncomingFactorValue

	fun getHighwayCostMultipliers(): Map<String, Double> = highwayCostMultipliersValue

	fun getDefaultHighwayCostMultiplier(): Double = defaultHighwayCostMultiplierValue

	fun getProtectedBikeLaneCostBonus(): Double = protectedBikeLaneCostBonusValue

	fun isEnabled(): Boolean = laneConflictTimeSecondsValue > 0 || laneMergeTimeSecondsValue > 0

	fun isExemptHighway(highway: String?): Boolean =
		highway != null && exemptHighwaysLowerCase.contains(highway.trim().lowercase())

	fun isExempt(highway: String?): Boolean = isExemptHighway(highway)

	fun getHighwayCostMultiplier(highway: String?): Double {
		val normalized = highway?.trim()?.lowercase() ?: return defaultHighwayCostMultiplierValue
		highwayCostMultipliersValue[normalized]?.let { return it }
		return when (normalized) {
			"motorway", "motorway_link" -> 500.0
			"trunk", "trunk_link", "primary", "primary_link" -> 250.0
			"secondary", "secondary_link" -> 125.0
			"tertiary", "tertiary_link" -> 5.0
			else -> defaultHighwayCostMultiplierValue
		}
	}

	fun getHighwayCostMultiplier(highway: String?, protectedBikeLane: Boolean): Double {
		val base = getHighwayCostMultiplier(highway)
		return if (protectedBikeLane) base + protectedBikeLaneCostBonusValue else base
	}

	fun isAllowedUnprotectedCrossingTurnHighway(highway: String?): Boolean =
		when (highway?.trim()?.lowercase()) {
			"residential", "service", "living_street", "tertiary" -> true
			else -> false
		}

	companion object {
		const val DEFAULT_SIGNALIZED_CROSSING_FACTOR = 0.4
		const val DEFAULT_MERGE_LANE_FACTOR = 0.75
		const val DEFAULT_PERMISSIVE_TURN_FACTOR = 0.75
		const val DEFAULT_ONCOMING_FACTOR = 1.0
		const val DEFAULT_HIGHWAY_COST_MULTIPLIER = 1.0
		const val PROTECTED_BIKE_LANE_COST_BONUS = 10.0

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

		private fun sanitizeFactor(value: Double, fallback: Double): Double =
			if (value.isNaN() || value.isInfinite()) fallback
			else maxOf(0.0, minOf(1.0, value))

		private fun sanitizeNonNegative(value: Double, fallback: Double): Double =
			if (value.isNaN() || value.isInfinite() || value < 0) fallback else value

		private fun validateNonNegativeFinite(value: Double, name: String): Double {
			if (value.isNaN() || value.isInfinite() || value < 0) {
				throw IllegalArgumentException("$name must be a finite non-negative number: $value")
			}
			return value
		}

		private fun sanitizeHighwayCostMultipliers(overrides: Map<String, Double>?): Map<String, Double> {
			val copy = LinkedHashMap<String, Double>()
			if (overrides != null) {
				for ((key, value) in overrides) {
					val normalized = key.trim().lowercase()
					if (normalized.isEmpty()) {
						throw IllegalArgumentException("Highway cost multiplier key must not be empty")
					}
					validateNonNegativeFinite(value, "highway cost multiplier for '$normalized'")
					if (copy.containsKey(normalized)) {
						throw IllegalArgumentException("Duplicate highway cost multiplier for '$normalized'")
					}
					copy[normalized] = value
				}
			}
			return copy
		}
	}
}

class ConflictCostConfiguration @JvmOverloads constructor(
	laneConflictTimeSeconds: Double,
	laneMergeTimeSeconds: Double,
	exemptHighways: Set<String>?,
	vulnerableUser: Boolean = false,
	implicitBicycleLane: Boolean = false,
	signalizedCrossingFactor: Double = JunctionConflictConfiguration.DEFAULT_SIGNALIZED_CROSSING_FACTOR,
	mergeLaneFactor: Double = JunctionConflictConfiguration.DEFAULT_MERGE_LANE_FACTOR,
	permissiveTurnFactor: Double = JunctionConflictConfiguration.DEFAULT_PERMISSIVE_TURN_FACTOR,
	oncomingFactor: Double = JunctionConflictConfiguration.DEFAULT_ONCOMING_FACTOR,
	highwayCostMultipliers: Map<String, Double>? = null,
	defaultHighwayCostMultiplier: Double = JunctionConflictConfiguration.DEFAULT_HIGHWAY_COST_MULTIPLIER,
	protectedBikeLaneCostBonus: Double = JunctionConflictConfiguration.PROTECTED_BIKE_LANE_COST_BONUS
) : JunctionConflictConfiguration(laneConflictTimeSeconds, laneMergeTimeSeconds, exemptHighways, vulnerableUser,
	implicitBicycleLane, signalizedCrossingFactor, mergeLaneFactor,
	permissiveTurnFactor, oncomingFactor, highwayCostMultipliers,
	defaultHighwayCostMultiplier, protectedBikeLaneCostBonus) {

	constructor(
		laneConflictTimeSeconds: Double,
		laneMergeTimeSeconds: Double,
		exemptHighways: Set<String>?,
		vulnerableUser: Boolean,
		implicitBicycleLane: Boolean,
		highwayCostMultipliers: Map<String, Double>?,
		defaultHighwayCostMultiplier: Double,
		protectedBikeLaneCostBonus: Double
	) : this(laneConflictTimeSeconds, laneMergeTimeSeconds, exemptHighways, vulnerableUser, implicitBicycleLane,
		JunctionConflictConfiguration.DEFAULT_SIGNALIZED_CROSSING_FACTOR,
		JunctionConflictConfiguration.DEFAULT_MERGE_LANE_FACTOR,
		JunctionConflictConfiguration.DEFAULT_PERMISSIVE_TURN_FACTOR,
		JunctionConflictConfiguration.DEFAULT_ONCOMING_FACTOR,
		highwayCostMultipliers, defaultHighwayCostMultiplier, protectedBikeLaneCostBonus)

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
		val vehicleSignal: Boolean,
		val crossingSignal: Boolean,
		val highway: String?,
		val protectedBikeLane: Boolean = false
	) {
		val bearing: Double = KMapUtils.alignAngleDifference(bearing)
		val incomingLanes: Int = maxOf(0, incomingLanes)
		val outgoingLanes: Int = maxOf(0, outgoingLanes)
		val protectedApproach: Boolean = vehicleSignal || crossingSignal

		constructor(
			roadId: Long, nodePointIndex: Int, otherPointIndex: Int, bearing: Double,
			incomingLanes: Int, outgoingLanes: Int, motor: Boolean, incomingTurnLanes: String?,
			protectedApproach: Boolean
		) : this(roadId, nodePointIndex, otherPointIndex, bearing, incomingLanes, outgoingLanes, motor,
			incomingTurnLanes, protectedApproach, protectedApproach, null)

		constructor(
			roadId: Long, nodePointIndex: Int, otherPointIndex: Int, bearing: Double,
			incomingLanes: Int, outgoingLanes: Int, motor: Boolean, incomingTurnLanes: String?,
			protectedApproach: Boolean, highway: String?
		) : this(roadId, nodePointIndex, otherPointIndex, bearing, incomingLanes, outgoingLanes, motor,
			incomingTurnLanes, protectedApproach, protectedApproach, highway)

		constructor(
			roadId: Long, nodePointIndex: Int, otherPointIndex: Int, bearing: Double,
			incomingLanes: Int, outgoingLanes: Int, motor: Boolean, incomingTurnLanes: String?,
			vehicleSignal: Boolean, crossingSignal: Boolean
		) : this(roadId, nodePointIndex, otherPointIndex, bearing, incomingLanes, outgoingLanes, motor,
			incomingTurnLanes, vehicleSignal, crossingSignal, null)

		constructor(
			bearing: Double, incomingLanes: Int, outgoingLanes: Int, motor: Boolean,
			incomingTurnLanes: String?, protectedApproach: Boolean
		) : this(0L, 0, 0, bearing, incomingLanes, outgoingLanes, motor, incomingTurnLanes, protectedApproach,
			null)

		constructor(
			bearing: Double, incomingLanes: Int, outgoingLanes: Int, motor: Boolean,
			incomingTurnLanes: String?, protectedApproach: Boolean, highway: String?
		) : this(0L, 0, 0, bearing, incomingLanes, outgoingLanes, motor, incomingTurnLanes, protectedApproach,
			highway)

		constructor(
			bearing: Double, incomingLanes: Int, outgoingLanes: Int, motor: Boolean,
			incomingTurnLanes: String?, protectedApproach: Boolean, highway: String?,
			protectedBikeLane: Boolean
		) : this(0L, 0, 0, bearing, incomingLanes, outgoingLanes, motor, incomingTurnLanes, protectedApproach,
			protectedApproach, highway, protectedBikeLane)

		constructor(
			bearing: Double, incomingLanes: Int, outgoingLanes: Int, motor: Boolean,
			incomingTurnLanes: String?, vehicleSignal: Boolean, crossingSignal: Boolean
		) : this(0L, 0, 0, bearing, incomingLanes, outgoingLanes, motor, incomingTurnLanes, vehicleSignal,
			crossingSignal, null)

		constructor(
			bearing: Double, incomingLanes: Int, outgoingLanes: Int, motor: Boolean,
			incomingTurnLanes: String?, vehicleSignal: Boolean, crossingSignal: Boolean, highway: String?
		) : this(0L, 0, 0, bearing, incomingLanes, outgoingLanes, motor, incomingTurnLanes, vehicleSignal,
			crossingSignal, highway)

		val incomingLaneConflicts: Int
			get() = if (motor) incomingLanes else 0

		fun isVehicleSignal(): Boolean = vehicleSignal

		fun isCrossingSignal(): Boolean = crossingSignal

		fun isProtectedApproach(): Boolean = protectedApproach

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
		val laneConflicts: Int,
		val approachLaneMerges: Int,
		val outgoingLaneMerges: Int,
		val effectiveLaneConflicts: Double,
		val laneConflictSeconds: Double,
		val laneMergeSeconds: Double,
		val totalSeconds: Double
	) {
		constructor(
			movementType: MovementType,
			laneConflicts: Int,
			approachLaneMerges: Int,
			outgoingLaneMerges: Int,
			laneConflictSeconds: Double,
			laneMergeSeconds: Double,
			totalSeconds: Double
		) : this(movementType, laneConflicts, approachLaneMerges, outgoingLaneMerges,
			laneConflicts.toDouble(), laneConflictSeconds, laneMergeSeconds, totalSeconds)

		val laneMerges: Int
			get() = approachLaneMerges + outgoingLaneMerges

		fun getTotalCost(): Double = totalSeconds

		fun getLaneConflictCount(): Int = laneConflicts

		fun getLaneMergeCount(): Int = laneMerges

		companion object {
			fun zero(movementType: MovementType): MovementCost =
				MovementCost(movementType, 0, 0, 0, 0.0, 0.0, 0.0)

			fun forbidden(movementType: MovementType): MovementCost =
				MovementCost(movementType, 0, 0, 0, 0.0, 0.0, 0.0, Double.POSITIVE_INFINITY)
		}
	}

	private class DirectionalLanes(val forward: Int, val backward: Int)

	private class SignalInfo(var vehicleSignal: Boolean = false, var crossingSignal: Boolean = false)

	private class LaneConflictCount {
		var laneConflicts: Int = 0
		var weightedLaneConflicts: Double = 0.0

		fun add(multiplier: Double) {
			laneConflicts++
			weightedLaneConflicts += multiplier
		}

		fun add(other: LaneConflictCount) {
			laneConflicts += other.laneConflicts
			weightedLaneConflicts += other.weightedLaneConflicts
		}
	}

	private enum class RelDir {
		FRONT,
		INNER,
		OUTER,
		BACK
	}

	private enum class Turn {
		LEFT,
		STRAIGHT,
		RIGHT,
		UTURN
	}

	private class MovementQuery(val source: RelDir, val turn: Turn, val dest: RelDir)

	private class Lane(val index: Int, val turns: Set<Turn>)

	private val queriesStraightProtected = listOf(
		MovementQuery(RelDir.FRONT, Turn.LEFT, RelDir.OUTER),
		MovementQuery(RelDir.OUTER, Turn.RIGHT, RelDir.FRONT)
	)

	private val queriesStraightProtectedNonMotor = listOf(
		MovementQuery(RelDir.FRONT, Turn.LEFT, RelDir.OUTER),
		MovementQuery(RelDir.OUTER, Turn.RIGHT, RelDir.FRONT),
		MovementQuery(RelDir.INNER, Turn.STRAIGHT, RelDir.OUTER),
		MovementQuery(RelDir.OUTER, Turn.STRAIGHT, RelDir.INNER)
	)

	private val queriesStraightUnprotected = listOf(
		MovementQuery(RelDir.FRONT, Turn.LEFT, RelDir.OUTER),
		MovementQuery(RelDir.OUTER, Turn.RIGHT, RelDir.FRONT),
		MovementQuery(RelDir.INNER, Turn.STRAIGHT, RelDir.OUTER),
		MovementQuery(RelDir.OUTER, Turn.STRAIGHT, RelDir.INNER),
		MovementQuery(RelDir.OUTER, Turn.LEFT, RelDir.BACK)
	)

	private val queriesInnerProtected = listOf(
		MovementQuery(RelDir.FRONT, Turn.STRAIGHT, RelDir.BACK)
	)

	private val queriesInnerUnprotected = listOf(
		MovementQuery(RelDir.FRONT, Turn.STRAIGHT, RelDir.BACK),
		MovementQuery(RelDir.FRONT, Turn.RIGHT, RelDir.INNER),
		MovementQuery(RelDir.OUTER, Turn.STRAIGHT, RelDir.INNER)
	)

	private val queriesOuter = emptyList<MovementQuery>()

	private val queriesUTurnProtected = listOf(
		MovementQuery(RelDir.FRONT, Turn.STRAIGHT, RelDir.BACK),
		MovementQuery(RelDir.OUTER, Turn.LEFT, RelDir.BACK)
	)

	private val queriesUTurnUnprotected = listOf(
		MovementQuery(RelDir.FRONT, Turn.STRAIGHT, RelDir.BACK),
		MovementQuery(RelDir.OUTER, Turn.LEFT, RelDir.BACK),
		MovementQuery(RelDir.INNER, Turn.STRAIGHT, RelDir.OUTER)
	)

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
		val signal = getApplicableTrafficSignal(road, nodePoint, incomingPositive)
		val highway = getHighway(road)
		val protectedBikeLane = hasProtectedBikeLane(road)
		legs.add(
			Leg(
				road.id, nodePoint, otherPoint, bearing, incomingLanes, outgoingLanes,
				motor, turnLanes, signal.vehicleSignal, signal.crossingSignal, highway, protectedBikeLane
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
		return if (configuration.isVulnerableUser()) {
			calculateVulnerableQueryCost(node, incoming, outgoing, movementType)
		} else {
			calculateLegacyMovementCost(node, incoming, outgoing, movementType, aheadDirection, deflection,
				aheadLeg, mergeLeg)
		}
	}

	private fun calculateLegacyMovementCost(
		node: NodeContext, incoming: Leg, outgoing: Leg, movementType: MovementType,
		aheadDirection: Double, deflection: Double, aheadLeg: Leg?, mergeLeg: Leg?
	): MovementCost {
		var laneConflicts = calculateBaseMotorLaneConflicts(node, incoming, outgoing, movementType,
			aheadDirection, deflection, aheadLeg, mergeLeg, incoming.protectedApproach)
		val approachMerges = calculateApproachLaneMerges(incoming, movementType, node.leftSideNavigation)
		val outgoingMerges = calculateLegacyOutgoingLaneMerges(outgoing, movementType)
		val onlyMotorLegs = incoming.motor && outgoing.motor
		if (!onlyMotorLegs) {
			val motorToNonMotorOuterTurn = incoming.motor && !outgoing.motor &&
				movementType == MovementType.OUTER_TURN
			laneConflicts = if (motorToNonMotorOuterTurn) 0 else getTotalIncomingMotorLanes(node)
		}
		val laneMerges = approachMerges + outgoingMerges
		val laneConflictSeconds = laneConflicts * configuration.getLaneConflictTimeSeconds()
		val laneMergeSeconds = laneMerges * configuration.getLaneMergeTimeSeconds()
		return MovementCost(
			movementType, laneConflicts, approachMerges, outgoingMerges,
			laneConflictSeconds, laneMergeSeconds, laneConflictSeconds + laneMergeSeconds
		)
	}

	private fun calculateVulnerableQueryCost(
		node: NodeContext, incoming: Leg, outgoing: Leg, movementType: MovementType
	): MovementCost {
		val leftSide = node.leftSideNavigation
		val sectors = buildSectors(node, incoming)
		if (isForbiddenCrossingTurn(sectors, incoming, outgoing, movementType)) {
			return MovementCost.forbidden(movementType)
		}
		val laneCache = HashMap<Leg, List<Lane>>()
		val nonMotorStraightCrossing = !incoming.motor && !outgoing.motor
		val laneConflictCounts = laneConflictCount(sectors, leftSide, laneCache, movementType,
			incoming.isProtectedApproach(), nonMotorStraightCrossing)
		val laneConflicts = laneConflictCounts.laneConflicts
		val weightedLaneConflicts = laneConflictCounts.weightedLaneConflicts
		val mergeCounts = movementMergeCounts(incoming, outgoing, movementType, leftSide, laneCache)
		val approachMerges = mergeCounts[0]
		val outgoingMerges = mergeCounts[1]
		val incomingMergeMultiplier = configuration.getHighwayCostMultiplier(incoming.highway, incoming.protectedBikeLane)
		val outgoingMergeMultiplier = configuration.getHighwayCostMultiplier(outgoing.highway, outgoing.protectedBikeLane)
		val weightedLaneMerges = approachMerges * incomingMergeMultiplier +
			outgoingMerges * outgoingMergeMultiplier
		val laneConflictSeconds = weightedLaneConflicts * configuration.getLaneConflictTimeSeconds()
		val laneMergeSeconds = weightedLaneMerges * configuration.getLaneMergeTimeSeconds()
		return MovementCost(
			movementType, laneConflicts, approachMerges, outgoingMerges, weightedLaneConflicts,
			laneConflictSeconds, laneMergeSeconds, laneConflictSeconds + laneMergeSeconds
		)
	}

	private fun isForbiddenCrossingTurn(
		sectors: Map<RelDir, MutableList<Leg>>, incoming: Leg, outgoing: Leg, movementType: MovementType
	): Boolean {
		if (movementType != MovementType.INNER_TURN && movementType != MovementType.OUTER_TURN) {
			return false
		}
		if (incoming.motor || !outgoing.motor) {
			return false
		}
		if (incoming.isProtectedApproach()) {
			return true
		}
		var hasMotorLeg = false
		for (dir in listOf(RelDir.INNER, RelDir.OUTER)) {
			for (leg in sectors[dir].orEmpty()) {
				if (leg.motor) {
					hasMotorLeg = true
					if (!configuration.isAllowedUnprotectedCrossingTurnHighway(leg.highway)) {
						return true
					}
				}
			}
		}
		return !hasMotorLeg
	}

	private fun getConflictQueries(
		movementType: MovementType, protectedApproach: Boolean, nonMotorStraightCrossing: Boolean
	): List<MovementQuery> = when (movementType) {
		MovementType.STRAIGHT -> when {
			!protectedApproach -> queriesStraightUnprotected
			nonMotorStraightCrossing -> queriesStraightProtectedNonMotor
			else -> queriesStraightProtected
		}
		MovementType.INNER_TURN -> if (protectedApproach) queriesInnerProtected else queriesInnerUnprotected
		MovementType.UTURN -> if (protectedApproach) queriesUTurnProtected else queriesUTurnUnprotected
		MovementType.OUTER_TURN -> queriesOuter
	}

	private fun buildSectors(node: NodeContext, incoming: Leg): Map<RelDir, MutableList<Leg>> {
		val sectors = HashMap<RelDir, MutableList<Leg>>()
		for (dir in RelDir.values()) {
			sectors[dir] = ArrayList()
		}
		val aheadDirection = KMapUtils.alignAngleDifference(incoming.bearing + PI)
		for (leg in node.legs) {
			val deflection = KMapUtils.alignAngleDifference(leg.bearing - aheadDirection)
			val dir = classifyRelDir(deflection, node.leftSideNavigation)
			sectors.getValue(dir).add(leg)
		}
		return sectors
	}

	private fun classifyRelDir(deflection: Double, leftSideNavigation: Boolean): RelDir {
		val absDeflection = abs(deflection)
		if (absDeflection <= STRAIGHT_ANGLE + ANGLE_EPS) {
			return RelDir.FRONT
		}
		if (absDeflection >= UTURN_ANGLE - ANGLE_EPS) {
			return RelDir.BACK
		}
		val inner = if (leftSideNavigation) deflection > 0 else deflection < 0
		return if (inner) RelDir.INNER else RelDir.OUTER
	}

	private fun laneConflictCount(
		sectors: Map<RelDir, MutableList<Leg>>, leftSide: Boolean,
		laneCache: MutableMap<Leg, List<Lane>>, movementType: MovementType, protectedApproach: Boolean,
		nonMotorStraightCrossing: Boolean
	): LaneConflictCount {
		val count = LaneConflictCount()
		if (movementType == MovementType.OUTER_TURN) {
			if (!protectedApproach) {
				count.add(outerTurnLaneConflictCount(sectors))
			}
			return count
		}
		if (movementType == MovementType.UTURN) {
			val back = sectors[RelDir.BACK]
			if (back == null || !hasMotorDestination(back)) {
				return count
			}
		}
		for (query in getConflictQueries(movementType, protectedApproach, nonMotorStraightCrossing)) {
			count.add(countLaneConflictsForQuery(sectors, leftSide, laneCache, query))
		}
		return count
	}

	private fun outerTurnLaneConflictCount(sectors: Map<RelDir, MutableList<Leg>>): LaneConflictCount {
		val count = LaneConflictCount()
		val dest = sectors[RelDir.OUTER]
		val destMultiplier = getMotorDestinationMultiplier(dest)
		if (destMultiplier <= 0.0) {
			return count
		}
		val source = sectors[RelDir.INNER] ?: return count
		for (leg in source) {
			if (leg.motor && leg.incomingLanes > 0) {
				val sourceMultiplier = configuration.getHighwayCostMultiplier(leg.highway, leg.protectedBikeLane)
				count.add(sqrt(sourceMultiplier * destMultiplier))
			}
		}
		return count
	}

	private fun countLaneConflictsForQuery(
		sectors: Map<RelDir, MutableList<Leg>>, leftSide: Boolean,
		laneCache: MutableMap<Leg, List<Lane>>, query: MovementQuery
	): LaneConflictCount {
		val count = LaneConflictCount()
		val source = sectors[query.source]
		val dest = sectors[query.dest]
		if (source == null || dest == null || source.isEmpty()) {
			return count
		}
		val destMultiplier = getMotorDestinationMultiplier(dest)
		if (destMultiplier <= 0.0) {
			return count
		}
		val turn = if (leftSide) mirrorTurn(query.turn) else query.turn
		for (leg in source) {
			val sourceMultiplier = configuration.getHighwayCostMultiplier(leg.highway, leg.protectedBikeLane)
			for (lane in getMotorLanes(leg, leftSide, laneCache)) {
				if (lane.turns.contains(turn)) {
					count.add(sqrt(sourceMultiplier * destMultiplier))
				}
			}
		}
		return count
	}

	private fun getMotorDestinationMultiplier(legs: List<Leg>?): Double {
		if (legs == null) {
			return 0.0
		}
		var max = 0.0
		for (leg in legs) {
			if (leg.motor && leg.outgoingLanes > 0) {
				val multiplier = configuration.getHighwayCostMultiplier(leg.highway, leg.protectedBikeLane)
				if (multiplier > max) {
					max = multiplier
				}
			}
		}
		return max
	}

	private fun hasMotorDestination(legs: List<Leg>): Boolean =
		legs.any { it.motor && it.outgoingLanes > 0 }

	private fun mirrorTurn(turn: Turn): Turn =
		when (turn) {
			Turn.LEFT -> Turn.RIGHT
			Turn.RIGHT -> Turn.LEFT
			else -> turn
		}

	private fun getMotorLanes(
		leg: Leg, leftSide: Boolean, laneCache: MutableMap<Leg, List<Lane>>
	): List<Lane> {
		val cached = laneCache[leg]
		if (cached != null) {
			return cached
		}
		val result: List<Lane> = if (!leg.motor || leg.incomingLanes <= 0) {
			emptyList()
		} else {
			val turnLanes = leg.incomingTurnLanes
			if (!turnLanes.isNullOrBlank()) {
				val tokens = turnLanes.split("|")
				val count = tokens.size
				val lanes = ArrayList<Lane>(count)
				for (i in 0 until count) {
					val tokenIndex = if (leftSide) count - 1 - i else i
					val turns = parseTurnTokens(tokens[tokenIndex])
					if (turns.isEmpty()) {
						turns.add(Turn.STRAIGHT)
					}
					lanes.add(Lane(i, turns))
				}
				lanes
			} else {
				val count = leg.incomingLanes
				val lanes = ArrayList<Lane>(count)
				for (i in 0 until count) {
					lanes.add(Lane(i, defaultTurns(i, count, leftSide)))
				}
				lanes
			}
		}
		laneCache[leg] = result
		return result
	}

	private fun parseTurnTokens(token: String?): MutableSet<Turn> {
		val turns = mutableSetOf<Turn>()
		if (token == null) {
			return turns
		}
		for (raw in token.split(";")) {
			val part = raw.trim().lowercase()
			if (part.isEmpty()) {
				continue
			}
			if (part == "none" || part.contains("through") || part.contains("straight") ||
				part == "merge_to_left" || part == "merge_to_right"
			) {
				turns.add(Turn.STRAIGHT)
			} else if (isUTurnToken(part)) {
				turns.add(Turn.UTURN)
			} else if (part.contains("left")) {
				turns.add(Turn.LEFT)
			} else if (part.contains("right")) {
				turns.add(Turn.RIGHT)
			}
		}
		return turns
	}

	private fun isUTurnToken(part: String): Boolean =
		part.contains("reverse") || part.contains("uturn") || part.contains("u_turn") ||
			part.contains("u-turn")

	private fun defaultTurns(index: Int, count: Int, leftSide: Boolean): Set<Turn> {
		val turns = mutableSetOf<Turn>()
		val innerTurn = if (leftSide) Turn.RIGHT else Turn.LEFT
		val outerTurn = if (leftSide) Turn.LEFT else Turn.RIGHT
		if (count <= 1) {
			turns.add(innerTurn)
			turns.add(Turn.STRAIGHT)
			turns.add(outerTurn)
		} else if (count == 2) {
			if (index == 0) {
				turns.add(innerTurn)
				turns.add(Turn.STRAIGHT)
			} else {
				turns.add(Turn.STRAIGHT)
				turns.add(outerTurn)
			}
		} else if (index == 0) {
			turns.add(innerTurn)
		} else if (index == count - 1) {
			turns.add(outerTurn)
		} else {
			turns.add(Turn.STRAIGHT)
		}
		return turns
	}

	private fun movementMergeCounts(
		incoming: Leg, outgoing: Leg, movementType: MovementType, leftSide: Boolean,
		laneCache: MutableMap<Leg, List<Lane>>
	): IntArray {
		if (movementType == MovementType.OUTER_TURN) {
			val incomingMerges = if (getMotorLanes(incoming, leftSide, laneCache).isEmpty()) 0 else 1
			return intArrayOf(incomingMerges, 0, incomingMerges)
		}
		var incomingMerges = 0
		val incomingLanes = getMotorLanes(incoming, leftSide, laneCache)
		if (incomingLanes.isNotEmpty()) {
			val laneCount = incomingLanes.size
			var target: Int
			if (movementType == MovementType.STRAIGHT) {
				target = findLaneServing(incomingLanes, Turn.STRAIGHT, true)
				if (target < 0) {
					target = laneCount - 1
				}
			} else {
				val innerTurn = if (leftSide) Turn.RIGHT else Turn.LEFT
				target = findLaneServing(incomingLanes, innerTurn, false)
				if (target < 0) {
					target = 0
				}
			}
			incomingMerges = laneCount - target
		}
		var outgoingMerges = 0
		if (outgoing.motor && outgoing.outgoingLanes > 0) {
			val laneCount = outgoing.outgoingLanes
			val outermost = laneCount - 1
			var entry: Int
			if (movementType == MovementType.STRAIGHT) {
				entry = findDefaultLaneServing(laneCount, Turn.STRAIGHT, leftSide, true)
				if (entry < 0) {
					entry = outermost
				}
			} else {
				entry = 0
			}
			outgoingMerges = outermost - entry
		}
		return intArrayOf(incomingMerges, outgoingMerges, incomingMerges + outgoingMerges)
	}

	private fun findLaneServing(lanes: List<Lane>, turn: Turn, preferOutermost: Boolean): Int {
		if (preferOutermost) {
			for (i in lanes.size - 1 downTo 0) {
				if (lanes[i].turns.contains(turn)) {
					return i
				}
			}
		} else {
			for (i in lanes.indices) {
				if (lanes[i].turns.contains(turn)) {
					return i
				}
			}
		}
		return -1
	}

	private fun findDefaultLaneServing(
		count: Int, turn: Turn, leftSide: Boolean, preferOutermost: Boolean
	): Int {
		if (preferOutermost) {
			for (i in count - 1 downTo 0) {
				if (defaultTurns(i, count, leftSide).contains(turn)) {
					return i
				}
			}
		} else {
			for (i in 0 until count) {
				if (defaultTurns(i, count, leftSide).contains(turn)) {
					return i
				}
			}
		}
		return -1
	}

	private fun calculateBaseMotorLaneConflicts(
		node: NodeContext, incoming: Leg, outgoing: Leg, movementType: MovementType,
		aheadDirection: Double, deflection: Double, aheadLeg: Leg?, mergeLeg: Leg?, protectedApproach: Boolean
	): Int {
		var laneConflicts = 0
		when (movementType) {
			MovementType.INNER_TURN -> {
				if (protectedApproach) {
					if (aheadLeg != null) {
						laneConflicts += aheadLeg.incomingLaneConflicts
					}
				} else {
					val sector = getInnerSectorLegs(node, aheadDirection, deflection, aheadLeg, incoming, outgoing)
					for (leg in sector) {
						laneConflicts += leg.incomingLaneConflicts
					}
					if (mergeLeg != null && !containsLeg(sector, mergeLeg) && mergeLeg !== outgoing
						&& mergeLeg !== incoming && mergeLeg.incomingLaneConflicts > 0
					) {
						laneConflicts += 1
					}
				}
			}
			MovementType.STRAIGHT -> {
				if (!protectedApproach) {
					for (leg in node.legs) {
						if (leg === incoming || leg === outgoing || leg === aheadLeg) {
							continue
						}
						laneConflicts += leg.incomingLaneConflicts
					}
				}
			}
			MovementType.OUTER_TURN -> {
				if (!protectedApproach && mergeLeg != null && mergeLeg !== incoming && mergeLeg !== outgoing
					&& mergeLeg.incomingLaneConflicts > 0
				) {
					laneConflicts += 1
				}
			}
			MovementType.UTURN -> {
				val oncomingIncomingRoad = if (incoming.motor) incoming.outgoingLanes else 0
				if (protectedApproach) {
					laneConflicts += oncomingIncomingRoad
				} else {
					for (leg in node.legs) {
						if (leg === incoming) {
							continue
						}
						laneConflicts += leg.incomingLaneConflicts
					}
					laneConflicts += oncomingIncomingRoad
				}
			}
		}
		return laneConflicts
	}

	private fun getTotalIncomingMotorLanes(node: NodeContext): Int {
		var total = 0
		for (leg in node.legs) {
			total += leg.incomingLaneConflicts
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

	private fun calculateApproachLaneMerges(
		incoming: Leg, movementType: MovementType, leftSideNavigation: Boolean
	): Int {
		val turnLanes = incoming.incomingTurnLanes
		val tokens = if (!turnLanes.isNullOrBlank()) turnLanes.split("|").toTypedArray() else null
		if (configuration.isVulnerableUser() && configuration.isImplicitBicycleLane() && incoming.motor) {
			if (movementType == MovementType.STRAIGHT || movementType == MovementType.OUTER_TURN) {
				return 0
			}
			var laneCount = if (tokens != null && tokens.isNotEmpty()) tokens.size else incoming.incomingLanes
			if (laneCount <= 0) {
				laneCount = 1
			}
			var matching = -1
			if (tokens != null && tokens.size > 1) {
				matching = findClosestMatchingLane(tokens, movementType, leftSideNavigation)
			}
			val targetLane = if (matching >= 0) matching else if (leftSideNavigation) laneCount - 1 else 0
			return if (leftSideNavigation) targetLane + 1 else laneCount - targetLane
		}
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

	private fun calculateLegacyOutgoingLaneMerges(outgoing: Leg, movementType: MovementType): Int {
		if (movementType == MovementType.INNER_TURN) {
			return maxOf(0, outgoing.outgoingLanes - 1)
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
		val highway = getHighway(road)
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

	fun hasProtectedBikeLane(road: RouteDataObject): Boolean =
		isProtectedBikeLaneValue(getRoadValue(road, "cycleway")) ||
			isProtectedBikeLaneValue(getRoadValue(road, "cycleway:both")) ||
			isProtectedBikeLaneValue(getRoadValue(road, "cycleway:left")) ||
			isProtectedBikeLaneValue(getRoadValue(road, "cycleway:right"))

	private fun isProtectedBikeLaneValue(value: String?): Boolean {
		if (value == null) {
			return false
		}
		val normalized = value.trim().lowercase()
		return normalized == "track" || normalized == "opposite_track"
	}

	private fun getHighway(road: RouteDataObject): String? {
		if (road.region == null || road.types == null) {
			return null
		}
		var highway = road.getHighway()
		if (highway == null) {
			highway = road.getValue("highway")
		}
		return highway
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
