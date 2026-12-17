package net.osmand.router;

import java.util.Collections;
import java.util.Set;

public class ConflictCostConfiguration extends JunctionConflictConfiguration {

	public ConflictCostConfiguration(double laneTimeSeconds, double laneChangeTimeSeconds,
			Set<String> exemptHighways) {
		super(laneTimeSeconds, laneChangeTimeSeconds, exemptHighways);
	}

	public static ConflictCostConfiguration disabled() {
		return new ConflictCostConfiguration(0, 0, Collections.emptySet());
	}

	public static Set<String> parseExemptHighways(String value) {
		return JunctionConflictConfiguration.parseExemptHighways(value);
	}
}
