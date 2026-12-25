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
	public static final double DEFAULT_HIGHWAY_COST_MULTIPLIER = 1.0;
	public static final double PROTECTED_BIKE_LANE_COST_BONUS = 1.0;

	private final double laneConflictTimeSeconds;
	private final double laneMergeTimeSeconds;
	private final Set<String> exemptHighways;
	private final Set<String> exemptHighwaysLowerCase;
	private final boolean vulnerableUser;
	private final boolean implicitBicycleLane;
	private final double signalizedCrossingFactor;
	private final double mergeLaneFactor;
	private final double permissiveTurnFactor;
	private final double oncomingFactor;

	public JunctionConflictConfiguration(double laneConflictTimeSeconds, double laneMergeTimeSeconds,
			Set<String> exemptHighways) {
		this(laneConflictTimeSeconds, laneMergeTimeSeconds, exemptHighways, false, false);
	}

	public JunctionConflictConfiguration(double laneConflictTimeSeconds, double laneMergeTimeSeconds,
			Set<String> exemptHighways, boolean vulnerableUser, boolean implicitBicycleLane) {
		this(laneConflictTimeSeconds, laneMergeTimeSeconds, exemptHighways, vulnerableUser, implicitBicycleLane,
				DEFAULT_SIGNALIZED_CROSSING_FACTOR, DEFAULT_MERGE_LANE_FACTOR,
				DEFAULT_PERMISSIVE_TURN_FACTOR, DEFAULT_ONCOMING_FACTOR);
	}

	public JunctionConflictConfiguration(double laneConflictTimeSeconds, double laneMergeTimeSeconds,
			Set<String> exemptHighways, boolean vulnerableUser, boolean implicitBicycleLane,
			double signalizedCrossingFactor, double mergeLaneFactor,
			double permissiveTurnFactor, double oncomingFactor) {
		this.laneConflictTimeSeconds = sanitizeWeight(laneConflictTimeSeconds);
		this.laneMergeTimeSeconds = sanitizeWeight(laneMergeTimeSeconds);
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

	public double getLaneConflictTimeSeconds() {
		return laneConflictTimeSeconds;
	}

	public double getLaneMergeTimeSeconds() {
		return laneMergeTimeSeconds;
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

	public boolean isEnabled() {
		return laneConflictTimeSeconds > 0 || laneMergeTimeSeconds > 0;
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
				return 20.0;
			case "primary":
			case "primary_link":
				return 10.0;
			case "secondary":
			case "secondary_link":
				return 5.0;
			case "tertiary":
			case "tertiary_link":
				return 3.0;
			default:
				return DEFAULT_HIGHWAY_COST_MULTIPLIER;
		}
	}

	public double getHighwayCostMultiplier(String highway, boolean protectedBikeLane) {
		double base = getHighwayCostMultiplier(highway);
		return protectedBikeLane ? base + PROTECTED_BIKE_LANE_COST_BONUS : base;
	}

	public boolean isAllowedUnprotectedCrossingTurnHighway(String highway) {
		if (highway == null) {
			return false;
		}
		switch (highway.trim().toLowerCase(Locale.ROOT)) {
			case "residential":
			case "service":
			case "living_street":
				return true;
			default:
				return false;
		}
	}
}
