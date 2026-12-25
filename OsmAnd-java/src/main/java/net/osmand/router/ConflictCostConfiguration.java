package net.osmand.router;

import java.util.Collections;
import java.util.Set;

public class ConflictCostConfiguration extends JunctionConflictConfiguration {

	public ConflictCostConfiguration(double laneConflictTimeSeconds, double laneMergeTimeSeconds,
			Set<String> exemptHighways) {
		super(laneConflictTimeSeconds, laneMergeTimeSeconds, exemptHighways);
	}

	public ConflictCostConfiguration(double laneConflictTimeSeconds, double laneMergeTimeSeconds,
			Set<String> exemptHighways, boolean vulnerableUser, boolean implicitBicycleLane) {
		super(laneConflictTimeSeconds, laneMergeTimeSeconds, exemptHighways, vulnerableUser, implicitBicycleLane);
	}

	public ConflictCostConfiguration(double laneConflictTimeSeconds, double laneMergeTimeSeconds,
			Set<String> exemptHighways, boolean vulnerableUser, boolean implicitBicycleLane,
			double signalizedCrossingFactor, double mergeLaneFactor,
			double permissiveTurnFactor, double oncomingFactor) {
		super(laneConflictTimeSeconds, laneMergeTimeSeconds, exemptHighways, vulnerableUser, implicitBicycleLane,
				signalizedCrossingFactor, mergeLaneFactor, permissiveTurnFactor, oncomingFactor);
	}

	public static ConflictCostConfiguration disabled() {
		return new ConflictCostConfiguration(0, 0, Collections.emptySet());
	}

	public static Set<String> parseExemptHighways(String value) {
		return JunctionConflictConfiguration.parseExemptHighways(value);
	}
}
