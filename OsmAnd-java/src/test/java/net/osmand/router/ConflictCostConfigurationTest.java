package net.osmand.router;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

import org.junit.Test;

import net.osmand.router.GeneralRouter.RoutingParameter;
import net.osmand.router.GeneralRouter.RoutingParameterType;
import net.osmand.router.RoutingConfiguration.RoutingMemoryLimits;

public class ConflictCostConfigurationTest {

	private static final RoutingMemoryLimits LIMITS = new RoutingMemoryLimits(1, 1);

	@Test
	public void testBicycleProfileExposesDefaultsAndExemptions() {
		RoutingConfiguration.Builder builder = RoutingConfiguration.getDefault();
		GeneralRouter bicycle = builder.getRouter("bicycle");
		assertNotNull(bicycle);

		RoutingParameter option = bicycle.getParameters().get(GeneralRouter.LOW_TRAFFIC_STRESS_TOLERANCE);
		assertNotNull(option);
		assertEquals(RoutingParameterType.BOOLEAN, option.getType());
		assertNull(option.getGroup());
		assertNotNull(option.getName());
		assertNotNull(option.getDescription());
		assertTrue(option.getDefaultBoolean());
		assertNull(bicycle.getParameters().get("traffic_stress_tolerance"));
		assertNull(bicycle.getParameters().get("traffic_stress_tolerance_low_stress"));
		assertNull(bicycle.getParameters().get("traffic_stress_tolerance_direct"));
		assertNull(bicycle.getParameters().get(GeneralRouter.LANE_CONFLICT_TIME));
		assertNull(bicycle.getParameters().get(GeneralRouter.LANE_MERGE_TIME));

		Set<String> expectedExempt = new HashSet<>(Arrays.asList(
				"footway", "cycleway", "path", "pedestrian", "steps", "bridleway"));
		assertEquals(expectedExempt, bicycle.getConflictExemptHighways());
	}

	@Test
	public void testCarProfileDefaultsToDisabled() {
		RoutingConfiguration.Builder builder = RoutingConfiguration.getDefault();
		GeneralRouter car = builder.getRouter("car");
		assertNull(car.getParameters().get(GeneralRouter.LANE_CONFLICT_TIME));
		assertNull(car.getParameters().get(GeneralRouter.LANE_MERGE_TIME));
		assertNull(car.getParameters().get(GeneralRouter.LOW_TRAFFIC_STRESS_TOLERANCE));
		assertTrue(car.getConflictExemptHighways().isEmpty());
		assertFalse(car.getJunctionConflictConfiguration().isEnabled());
	}

	@Test
	public void testLowTrafficStressToleranceReachesCostModel() {
		RoutingConfiguration.Builder builder = RoutingConfiguration.getDefault();

		Map<String, String> lowStressParams = new HashMap<>();
		lowStressParams.put(GeneralRouter.LOW_TRAFFIC_STRESS_TOLERANCE, "true");
		ConflictCostConfiguration low = builder.build("bicycle", LIMITS, lowStressParams).router
				.getConflictCostConfiguration();
		assertNotNull(low);
		assertEquals(50, low.getLaneConflictTimeSeconds(), 1e-6);
		assertEquals(10, low.getLaneMergeTimeSeconds(), 1e-6);
		assertTrue(low.isEnabled());
		assertTrue(low.isVulnerableUser());
		assertTrue(low.isImplicitBicycleLane());
		assertTrue(low.isExemptHighway("cycleway"));

		Map<String, String> disabledParams = new HashMap<>();
		disabledParams.put(GeneralRouter.LOW_TRAFFIC_STRESS_TOLERANCE, "false");
		ConflictCostConfiguration disabled = builder.build("bicycle", LIMITS, disabledParams).router
				.getConflictCostConfiguration();
		assertEquals(0, disabled.getLaneConflictTimeSeconds(), 1e-6);
		assertEquals(0, disabled.getLaneMergeTimeSeconds(), 1e-6);
		assertFalse(disabled.isEnabled());

		ConflictCostConfiguration absent = builder.build("bicycle", LIMITS, new HashMap<>()).router
				.getConflictCostConfiguration();
		assertEquals(0, absent.getLaneConflictTimeSeconds(), 1e-6);
		assertEquals(0, absent.getLaneMergeTimeSeconds(), 1e-6);
		assertFalse(absent.isEnabled());

		Map<String, String> numericTolerance = new HashMap<>();
		numericTolerance.put("traffic_stress_tolerance", "50");
		ConflictCostConfiguration numeric = builder.build("bicycle", LIMITS, numericTolerance).router
				.getConflictCostConfiguration();
		assertEquals(0, numeric.getLaneConflictTimeSeconds(), 1e-6);
		assertEquals(0, numeric.getLaneMergeTimeSeconds(), 1e-6);
		assertFalse(numeric.isEnabled());
	}

	@Test
	public void testInternalParameterOverridesStillReachCostModel() {
		RoutingConfiguration.Builder builder = RoutingConfiguration.getDefault();
		Map<String, String> params = new HashMap<>();
		params.put(GeneralRouter.LANE_CONFLICT_TIME, "40");
		params.put(GeneralRouter.LANE_MERGE_TIME, "5");
		RoutingConfiguration config = builder.build("bicycle", LIMITS, params);
		GeneralRouter router = config.router;
		ConflictCostConfiguration conflictConfig = router.getConflictCostConfiguration();
		assertNotNull(conflictConfig);
		assertEquals(40, conflictConfig.getLaneConflictTimeSeconds(), 1e-6);
		assertEquals(5, conflictConfig.getLaneMergeTimeSeconds(), 1e-6);
		assertTrue(conflictConfig.isEnabled());
		assertTrue(conflictConfig.isExemptHighway("cycleway"));
	}

	@Test
	public void testMissingParametersMeanZeroAndMissingListMeansNoExemptions() {
		RoutingConfiguration.Builder builder = RoutingConfiguration.getDefault();
		GeneralRouter car = builder.build("car", LIMITS, new HashMap<>()).router;
		assertEquals(0, car.getLaneConflictTimeSeconds(), 1e-6);
		assertEquals(0, car.getLaneMergeTimeSeconds(), 1e-6);
		assertTrue(car.getConflictExemptHighways().isEmpty());
		assertFalse(car.getJunctionConflictConfiguration().isEnabled());
	}

	@Test
	public void testInvalidNumericValuesFallBackSafely() {
		RoutingConfiguration.Builder builder = RoutingConfiguration.getDefault();
		Map<String, String> params = new HashMap<>();
		params.put(GeneralRouter.LANE_CONFLICT_TIME, "not-a-number");
		params.put(GeneralRouter.LANE_MERGE_TIME, "-5");
		GeneralRouter router = builder.build("bicycle", LIMITS, params).router;
		assertEquals(0, router.getLaneConflictTimeSeconds(), 1e-6);
		assertEquals(0, router.getLaneMergeTimeSeconds(), 1e-6);
		assertFalse(router.getJunctionConflictConfiguration().isEnabled());

		Map<String, String> toleranceParams = new HashMap<>();
		toleranceParams.put(GeneralRouter.LOW_TRAFFIC_STRESS_TOLERANCE, "not-a-number");
		GeneralRouter toleranceRouter = builder.build("bicycle", LIMITS, toleranceParams).router;
		assertEquals(0, toleranceRouter.getLaneConflictTimeSeconds(), 1e-6);
		assertEquals(0, toleranceRouter.getLaneMergeTimeSeconds(), 1e-6);
		assertFalse(toleranceRouter.getJunctionConflictConfiguration().isEnabled());
	}

	@Test
	public void testExemptListIsTrimmedAndEmptyEntriesIgnored() {
		GeneralRouter router = RoutingConfiguration.getDefault().getRouter("car").build(new HashMap<>());
		router.addAttribute(GeneralRouter.CONFLICT_EXEMPT_HIGHWAYS, " footway , , cycleway ");
		assertEquals(new HashSet<>(Arrays.asList("footway", "cycleway")), router.getConflictExemptHighways());
		assertTrue(router.getConflictCostConfiguration().isExemptHighway("footway"));
	}

	@Test
	public void testConfigurationSanitizesNegativeWeights() {
		ConflictCostConfiguration config = new ConflictCostConfiguration(-1, Double.NaN,
				new HashSet<>(Arrays.asList(" footway ", "", " ")));
		assertEquals(0, config.getLaneConflictTimeSeconds(), 1e-6);
		assertEquals(0, config.getLaneMergeTimeSeconds(), 1e-6);
		assertFalse(config.isEnabled());
		assertEquals(new HashSet<>(Arrays.asList("footway")), config.getExemptHighways());
		assertFalse(config.isVulnerableUser());
		assertFalse(config.isImplicitBicycleLane());
	}

	@Test
	public void testConfigurationClampsVulnerableFactors() {
		ConflictCostConfiguration config = new ConflictCostConfiguration(30, 20, new HashSet<>(),
				true, true, -1, 2, 0.5, -3);
		assertEquals(0, config.getSignalizedCrossingFactor(), 1e-6);
		assertEquals(1, config.getMergeLaneFactor(), 1e-6);
		assertEquals(0.5, config.getPermissiveTurnFactor(), 1e-6);
		assertEquals(1.0, config.getOncomingFactor(), 1e-6);
		assertTrue(config.isVulnerableUser());
		assertTrue(config.isImplicitBicycleLane());
	}

	@Test
	public void testHighwayCostMultipliers() {
		ConflictCostConfiguration config = new ConflictCostConfiguration(30, 20, new HashSet<>());
		assertEquals(1.0, config.getHighwayCostMultiplier(null), 1e-6);
		assertEquals(1.0, config.getHighwayCostMultiplier("residential"), 1e-6);
		assertEquals(1.0, config.getHighwayCostMultiplier("unclassified"), 1e-6);
		assertEquals(3.0, config.getHighwayCostMultiplier("tertiary"), 1e-6);
		assertEquals(3.0, config.getHighwayCostMultiplier("tertiary_link"), 1e-6);
		assertEquals(5.0, config.getHighwayCostMultiplier("secondary"), 1e-6);
		assertEquals(5.0, config.getHighwayCostMultiplier("secondary_link"), 1e-6);
		assertEquals(10.0, config.getHighwayCostMultiplier("primary"), 1e-6);
		assertEquals(10.0, config.getHighwayCostMultiplier("primary_link"), 1e-6);
		assertEquals(20.0, config.getHighwayCostMultiplier("trunk"), 1e-6);
		assertEquals(20.0, config.getHighwayCostMultiplier("trunk_link"), 1e-6);
		assertEquals(20.0, config.getHighwayCostMultiplier("motorway"), 1e-6);
		assertEquals(20.0, config.getHighwayCostMultiplier("motorway_link"), 1e-6);
		assertEquals(10.0, config.getHighwayCostMultiplier(" PRIMARY "), 1e-6);
		assertEquals(2.0, config.getHighwayCostMultiplier("residential", true), 1e-6);
		assertEquals(4.0, config.getHighwayCostMultiplier("tertiary", true), 1e-6);
		assertEquals(6.0, config.getHighwayCostMultiplier("secondary", true), 1e-6);
		assertEquals(3.0, config.getHighwayCostMultiplier("tertiary", false), 1e-6);
	}
}
