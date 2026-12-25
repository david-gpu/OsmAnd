package net.osmand.router;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public class JunctionConflictOverrides {

	public static final List<String> REQUIRED_KEYS = Collections.unmodifiableList(Arrays.asList(
			GeneralRouter.DEFAULT_LANE_CONFLICT_TIME_PARAM,
			GeneralRouter.DEFAULT_LANE_MERGE_TIME_PARAM,
			GeneralRouter.PROTECTED_BIKE_LANE_COST_BONUS_PARAM,
			highwayKey("motorway"),
			highwayKey("motorway_link"),
			highwayKey("trunk"),
			highwayKey("trunk_link"),
			highwayKey("primary"),
			highwayKey("primary_link"),
			highwayKey("secondary"),
			highwayKey("secondary_link"),
			highwayKey("tertiary"),
			highwayKey("tertiary_link"),
			GeneralRouter.HIGHWAY_COST_MULTIPLIER_PREFIX + GeneralRouter.HIGHWAY_COST_MULTIPLIER_DEFAULT_SUFFIX));

	public static final Set<String> REQUIRED_KEY_SET =
			Collections.unmodifiableSet(new LinkedHashSet<>(REQUIRED_KEYS));

	private static String highwayKey(String highway) {
		return GeneralRouter.HIGHWAY_COST_MULTIPLIER_PREFIX + highway;
	}

	public static Map<String, String> load(File file) throws IOException {
		if (file == null || !file.exists()) {
			return Collections.emptyMap();
		}
		try (Reader reader = new InputStreamReader(new FileInputStream(file), StandardCharsets.UTF_8)) {
			return parse(reader, file.getAbsolutePath());
		}
	}

	public static Map<String, String> parse(Reader reader) throws IOException {
		return parse(reader, "<junction_conflict.properties>");
	}

	private static Map<String, String> parse(Reader reader, String source) throws IOException {
		Map<String, String> values = new LinkedHashMap<>();
		List<String> errors = new ArrayList<>();
		BufferedReader bufferedReader = reader instanceof BufferedReader
				? (BufferedReader) reader
				: new BufferedReader(reader);
		String line;
		int lineNumber = 0;
		while ((line = bufferedReader.readLine()) != null) {
			lineNumber++;
			String trimmed = line.trim();
			if (trimmed.isEmpty() || trimmed.startsWith("#")) {
				continue;
			}
			int separator = trimmed.indexOf('=');
			if (separator <= 0) {
				errors.add("malformed line " + lineNumber + ": " + trimmed);
				continue;
			}
			String key = trimmed.substring(0, separator).trim();
			String value = trimmed.substring(separator + 1).trim();
			if (key.isEmpty()) {
				errors.add("malformed line " + lineNumber + ": " + trimmed);
				continue;
			}
			if (!REQUIRED_KEY_SET.contains(key)) {
				errors.add("unknown key '" + key + "' on line " + lineNumber);
				continue;
			}
			if (!isValidValue(value)) {
				errors.add("invalid value for '" + key + "': '" + value + "'");
			}
			if (values.containsKey(key)) {
				errors.add("duplicate key '" + key + "' on line " + lineNumber);
			} else {
				values.put(key, value);
			}
		}
		for (String requiredKey : REQUIRED_KEYS) {
			if (!values.containsKey(requiredKey)) {
				errors.add("missing key '" + requiredKey + "'");
			}
		}
		if (!errors.isEmpty()) {
			throw new IllegalArgumentException(
					"Invalid junction conflict override file " + source + ": " + String.join("; ", errors));
		}
		return Collections.unmodifiableMap(new LinkedHashMap<>(values));
	}

	private static boolean isValidValue(String value) {
		if (value == null) {
			return false;
		}
		String trimmed = value.trim();
		if (trimmed.isEmpty()) {
			return false;
		}
		try {
			double parsed = Double.parseDouble(trimmed);
			return !Double.isNaN(parsed) && !Double.isInfinite(parsed) && parsed >= 0;
		} catch (NumberFormatException e) {
			return false;
		}
	}
}
