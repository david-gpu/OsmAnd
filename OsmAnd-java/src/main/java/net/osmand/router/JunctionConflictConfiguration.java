package net.osmand.router;

import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Set;

public class JunctionConflictConfiguration {

	public static final double DEFAULT_SIGNALIZED_CROSSING_FACTOR = 0.4;
	public static final double DEFAULT_MERGE_LANE_FACTOR = 0.75;
	public static final double DEFAULT_PERMISSIVE_TURN_FACTOR = 0.75;
	public static final double DEFAULT_ONCOMING_FACTOR = 1.0;
	public static final double DEFAULT_TRAFFIC_STRESS_TOLERANCE = 50.0;
	public static final double DEFAULT_HIGHWAY_COST_MULTIPLIER = 1.0;

	private final double laneTimeSeconds;
	private final double laneChangeTimeSeconds;
	private final Set<String> exemptHighways;
	private final Set<String> exemptHighwaysLowerCase;
	private final boolean vulnerableUser;
	private final boolean implicitBicycleLane;
	private final double trafficStressTolerance;
	private final double signalizedCrossingFactor;
	private final double mergeLaneFactor;
	private final double permissiveTurnFactor;
	private final double oncomingFactor;

	public JunctionConflictConfiguration(double laneTimeSeconds, double laneChangeTimeSeconds,
			Set<String> exemptHighways) {
		this(laneTimeSeconds, laneChangeTimeSeconds, exemptHighways, false, false,
				DEFAULT_TRAFFIC_STRESS_TOLERANCE);
	}

	public JunctionConflictConfiguration(double laneTimeSeconds, double laneChangeTimeSeconds,
			Set<String> exemptHighways, boolean vulnerableUser, boolean implicitBicycleLane,
			double trafficStressTolerance) {
		this(laneTimeSeconds, laneChangeTimeSeconds, exemptHighways, vulnerableUser, implicitBicycleLane,
				trafficStressTolerance, DEFAULT_SIGNALIZED_CROSSING_FACTOR, DEFAULT_MERGE_LANE_FACTOR,
				DEFAULT_PERMISSIVE_TURN_FACTOR, DEFAULT_ONCOMING_FACTOR);
	}

	public JunctionConflictConfiguration(double laneTimeSeconds, double laneChangeTimeSeconds,
			Set<String> exemptHighways, boolean vulnerableUser, boolean implicitBicycleLane,
			double trafficStressTolerance, double signalizedCrossingFactor, double mergeLaneFactor,
			double permissiveTurnFactor, double oncomingFactor) {
		this.laneTimeSeconds = sanitizeWeight(laneTimeSeconds);
		this.laneChangeTimeSeconds = sanitizeWeight(laneChangeTimeSeconds);
		Set<String> copy = new LinkedHashSet<>();
		if (exemptHighways != null) {
			for (String highway : exemptHighways) {
				if (highway != null) {
					String trimmed = highway.trim();
					if (!trimmed.isEmpty()) {
						copy.add(trimmed);
					}
				}
			}
		}
		this.exemptHighways = Collections.unmodifiableSet(copy);
		Set<String> lowerCase = new LinkedHashSet<>();
		for (String highway : copy) {
			lowerCase.add(highway.toLowerCase(Locale.ROOT));
		}
		this.exemptHighwaysLowerCase = Collections.unmodifiableSet(lowerCase);
		this.vulnerableUser = vulnerableUser;
		this.implicitBicycleLane = vulnerableUser && implicitBicycleLane;
		this.trafficStressTolerance = sanitizeTolerance(trafficStressTolerance);
		this.signalizedCrossingFactor = sanitizeFactor(signalizedCrossingFactor, DEFAULT_SIGNALIZED_CROSSING_FACTOR);
		this.mergeLaneFactor = sanitizeFactor(mergeLaneFactor, DEFAULT_MERGE_LANE_FACTOR);
		this.permissiveTurnFactor = sanitizeFactor(permissiveTurnFactor, DEFAULT_PERMISSIVE_TURN_FACTOR);
		this.oncomingFactor = sanitizeNonNegative(oncomingFactor, DEFAULT_ONCOMING_FACTOR);
	}

	public static JunctionConflictConfiguration disabled() {
		return new JunctionConflictConfiguration(0, 0, Collections.emptySet());
	}

	public static Set<String> parseExemptHighways(String value) {
		Set<String> result = new LinkedHashSet<>();
		if (value != null) {
			String[] parts = value.split(",");
			for (String part : parts) {
				String trimmed = part.trim();
				if (!trimmed.isEmpty()) {
					result.add(trimmed);
				}
			}
		}
		return result;
	}

	private static double sanitizeWeight(double value) {
		if (Double.isNaN(value) || Double.isInfinite(value) || value < 0) {
			return 0;
		}
		return value;
	}

	private static double sanitizeTolerance(double value) {
		if (Double.isNaN(value) || Double.isInfinite(value)) {
			return DEFAULT_TRAFFIC_STRESS_TOLERANCE;
		}
		return Math.max(0, Math.min(100, value));
	}

	private static double sanitizeFactor(double value, double fallback) {
		if (Double.isNaN(value) || Double.isInfinite(value)) {
			return fallback;
		}
		return Math.max(0, Math.min(1, value));
	}

	private static double sanitizeNonNegative(double value, double fallback) {
		if (Double.isNaN(value) || Double.isInfinite(value) || value < 0) {
			return fallback;
		}
		return value;
	}

	public double getLaneTimeSeconds() {
		return laneTimeSeconds;
	}

	public double getLaneChangeTimeSeconds() {
		return laneChangeTimeSeconds;
	}

	public double getLaneTime() {
		return laneTimeSeconds;
	}

	public double getLaneChangeTime() {
		return laneChangeTimeSeconds;
	}

	public double getConflictLaneTimeSeconds() {
		return laneTimeSeconds;
	}

	public double getConflictLaneChangeTimeSeconds() {
		return laneChangeTimeSeconds;
	}

	public Set<String> getExemptHighways() {
		return exemptHighways;
	}

	public boolean isVulnerableUser() {
		return vulnerableUser;
	}

	public boolean isImplicitBicycleLane() {
		return implicitBicycleLane;
	}

	public double getTrafficStressTolerance() {
		return trafficStressTolerance;
	}

	public double getSignalizedCrossingFactor() {
		return signalizedCrossingFactor;
	}

	public double getMergeLaneFactor() {
		return mergeLaneFactor;
	}

	public double getPermissiveTurnFactor() {
		return permissiveTurnFactor;
	}

	public double getOncomingFactor() {
		return oncomingFactor;
	}

	public double getVulnerableDangerMultiplier() {
		if (!vulnerableUser) {
			return 1.0;
		}
		double tolerance = trafficStressTolerance;
		if (tolerance <= 50.0) {
			return 2.0 - tolerance / 50.0;
		}
		return 1.0 - 0.5 * (tolerance - 50.0) / 50.0;
	}

	public boolean isEnabled() {
		return laneTimeSeconds > 0 || laneChangeTimeSeconds > 0;
	}

	public boolean isExemptHighway(String highway) {
		return highway != null && exemptHighwaysLowerCase.contains(highway.trim().toLowerCase(Locale.ROOT));
	}

	public boolean isExempt(String highway) {
		return isExemptHighway(highway);
	}

	public double getHighwayCostMultiplier(String highway) {
		if (highway == null) {
			return DEFAULT_HIGHWAY_COST_MULTIPLIER;
		}
		String normalized = highway.trim().toLowerCase(Locale.ROOT);
		switch (normalized) {
			case "motorway":
			case "motorway_link":
			case "trunk":
			case "trunk_link":
				return 3.0;
			case "primary":
			case "primary_link":
				return 2.5;
			case "secondary":
			case "secondary_link":
				return 2.0;
			case "tertiary":
			case "tertiary_link":
				return 1.5;
			default:
				return DEFAULT_HIGHWAY_COST_MULTIPLIER;
		}
	}
}
