package net.osmand.router;

import java.util.Collections;
import java.util.Set;

public class ConflictCostConfiguration extends JunctionConflictConfiguration {

	public ConflictCostConfiguration(double laneTimeSeconds, double laneChangeTimeSeconds,
			Set<String> exemptHighways) {
		super(laneTimeSeconds, laneChangeTimeSeconds, exemptHighways);
	}

	public ConflictCostConfiguration(double laneTimeSeconds, double laneChangeTimeSeconds,
			Set<String> exemptHighways, boolean vulnerableUser, boolean implicitBicycleLane,
			double trafficStressTolerance) {
		super(laneTimeSeconds, laneChangeTimeSeconds, exemptHighways, vulnerableUser, implicitBicycleLane,
				trafficStressTolerance);
	}

	public ConflictCostConfiguration(double laneTimeSeconds, double laneChangeTimeSeconds,
			Set<String> exemptHighways, boolean vulnerableUser, boolean implicitBicycleLane,
			double trafficStressTolerance, double signalizedCrossingFactor, double mergeLaneFactor,
			double permissiveTurnFactor, double oncomingFactor) {
		super(laneTimeSeconds, laneChangeTimeSeconds, exemptHighways, vulnerableUser, implicitBicycleLane,
				trafficStressTolerance, signalizedCrossingFactor, mergeLaneFactor, permissiveTurnFactor,
				oncomingFactor);
	}

	public static ConflictCostConfiguration disabled() {
		return new ConflictCostConfiguration(0, 0, Collections.emptySet());
	}

	public static Set<String> parseExemptHighways(String value) {
		return JunctionConflictConfiguration.parseExemptHighways(value);
	}
}
