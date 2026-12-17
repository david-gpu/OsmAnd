package net.osmand.router;

import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Set;

public class JunctionConflictConfiguration {

	private final double laneTimeSeconds;
	private final double laneChangeTimeSeconds;
	private final Set<String> exemptHighways;
	private final Set<String> exemptHighwaysLowerCase;

	public JunctionConflictConfiguration(double laneTimeSeconds, double laneChangeTimeSeconds,
			Set<String> exemptHighways) {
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

	public boolean isEnabled() {
		return laneTimeSeconds > 0 || laneChangeTimeSeconds > 0;
	}

	public boolean isExemptHighway(String highway) {
		return highway != null && exemptHighwaysLowerCase.contains(highway.trim().toLowerCase(Locale.ROOT));
	}

	public boolean isExempt(String highway) {
		return isExemptHighway(highway);
	}
}
