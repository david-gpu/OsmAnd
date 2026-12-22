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

		String[] optionIds = {
				GeneralRouter.TRAFFIC_STRESS_TOLERANCE_LOW_STRESS,
				GeneralRouter.TRAFFIC_STRESS_TOLERANCE_LEAN_LOW_STRESS,
				GeneralRouter.TRAFFIC_STRESS_TOLERANCE_BALANCED,
				GeneralRouter.TRAFFIC_STRESS_TOLERANCE_LEAN_DIRECT,
				GeneralRouter.TRAFFIC_STRESS_TOLERANCE_DIRECT
		};
		for (String optionId : optionIds) {
			RoutingParameter option = bicycle.getParameters().get(optionId);
			assertNotNull(optionId, option);
			assertEquals(RoutingParameterType.BOOLEAN, option.getType());
			assertEquals(GeneralRouter.TRAFFIC_STRESS_TOLERANCE, option.getGroup());
			assertNotNull(option.getName());
			assertNotNull(option.getDescription());
			assertEquals(GeneralRouter.TRAFFIC_STRESS_TOLERANCE_BALANCED.equals(optionId),
					option.getDefaultBoolean());
		}
		assertNull(bicycle.getParameters().get(GeneralRouter.TRAFFIC_STRESS_TOLERANCE));
		assertNull(bicycle.getParameters().get(GeneralRouter.CONFLICT_LANE_TIME));
		assertNull(bicycle.getParameters().get(GeneralRouter.CONFLICT_LANE_CHANGE_TIME));

		Set<String> expectedExempt = new HashSet<>(Arrays.asList(
				"footway", "cycleway", "path", "pedestrian", "steps", "bridleway"));
		assertEquals(expectedExempt, bicycle.getConflictExemptHighways());
	}

	@Test
	public void testCarProfileDefaultsToDisabled() {
		RoutingConfiguration.Builder builder = RoutingConfiguration.getDefault();
		GeneralRouter car = builder.getRouter("car");
		assertNull(car.getParameters().get(GeneralRouter.CONFLICT_LANE_TIME));
		assertNull(car.getParameters().get(GeneralRouter.CONFLICT_LANE_CHANGE_TIME));
		assertNull(car.getParameters().get(GeneralRouter.TRAFFIC_STRESS_TOLERANCE));
		assertNull(car.getParameters().get(GeneralRouter.TRAFFIC_STRESS_TOLERANCE_BALANCED));
		assertTrue(car.getConflictExemptHighways().isEmpty());
		assertFalse(car.getJunctionConflictConfiguration().isEnabled());
	}

	@Test
	public void testTrafficStressToleranceReachesCostModel() {
		RoutingConfiguration.Builder builder = RoutingConfiguration.getDefault();
		Map<String, String> params = new HashMap<>();
		params.put(GeneralRouter.TRAFFIC_STRESS_TOLERANCE, "50");
		RoutingConfiguration config = builder.build("bicycle", LIMITS, params);
		GeneralRouter router = config.router;
		ConflictCostConfiguration conflictConfig = router.getConflictCostConfiguration();
		assertNotNull(conflictConfig);
		assertEquals(30, conflictConfig.getLaneTimeSeconds(), 1e-6);
		assertEquals(20, conflictConfig.getLaneChangeTimeSeconds(), 1e-6);
		assertEquals(50, conflictConfig.getTrafficStressTolerance(), 1e-6);
		assertEquals(1.0, conflictConfig.getVulnerableDangerMultiplier(), 1e-6);
		assertTrue(conflictConfig.isEnabled());
		assertTrue(conflictConfig.isVulnerableUser());
		assertTrue(conflictConfig.isImplicitBicycleLane());
		assertTrue(conflictConfig.isExemptHighway("cycleway"));

		Map<String, String> lowStress = new HashMap<>();
		lowStress.put(GeneralRouter.TRAFFIC_STRESS_TOLERANCE, "0");
		ConflictCostConfiguration low = builder.build("bicycle", LIMITS, lowStress).router
				.getConflictCostConfiguration();
		assertEquals(2.0, low.getVulnerableDangerMultiplier(), 1e-6);

		Map<String, String> direct = new HashMap<>();
		direct.put(GeneralRouter.TRAFFIC_STRESS_TOLERANCE, "100");
		ConflictCostConfiguration high = builder.build("bicycle", LIMITS, direct).router
				.getConflictCostConfiguration();
		assertEquals(0.5, high.getVulnerableDangerMultiplier(), 1e-6);

		assertBooleanTolerance(builder, GeneralRouter.TRAFFIC_STRESS_TOLERANCE_LOW_STRESS, 0, 2.0);
		assertBooleanTolerance(builder, GeneralRouter.TRAFFIC_STRESS_TOLERANCE_LEAN_LOW_STRESS, 25, 1.5);
		assertBooleanTolerance(builder, GeneralRouter.TRAFFIC_STRESS_TOLERANCE_BALANCED, 50, 1.0);
		assertBooleanTolerance(builder, GeneralRouter.TRAFFIC_STRESS_TOLERANCE_LEAN_DIRECT, 75, 0.75);
		assertBooleanTolerance(builder, GeneralRouter.TRAFFIC_STRESS_TOLERANCE_DIRECT, 100, 0.5);
	}

	private void assertBooleanTolerance(RoutingConfiguration.Builder builder, String optionId,
			double expectedTolerance, double expectedMultiplier) {
		Map<String, String> params = new HashMap<>();
		params.put(optionId, "true");
		ConflictCostConfiguration config = builder.build("bicycle", LIMITS, params).router
				.getConflictCostConfiguration();
		assertTrue(config.isEnabled());
		assertEquals(expectedTolerance, config.getTrafficStressTolerance(), 1e-6);
		assertEquals(expectedMultiplier, config.getVulnerableDangerMultiplier(), 1e-6);
	}

	@Test
	public void testInternalParameterOverridesStillReachCostModel() {
		RoutingConfiguration.Builder builder = RoutingConfiguration.getDefault();
		Map<String, String> params = new HashMap<>();
		params.put(GeneralRouter.CONFLICT_LANE_TIME, "40");
		params.put(GeneralRouter.CONFLICT_LANE_CHANGE_TIME, "5");
		RoutingConfiguration config = builder.build("bicycle", LIMITS, params);
		GeneralRouter router = config.router;
		ConflictCostConfiguration conflictConfig = router.getConflictCostConfiguration();
		assertNotNull(conflictConfig);
		assertEquals(40, conflictConfig.getLaneTimeSeconds(), 1e-6);
		assertEquals(5, conflictConfig.getLaneChangeTimeSeconds(), 1e-6);
		assertTrue(conflictConfig.isEnabled());
		assertTrue(conflictConfig.isExemptHighway("cycleway"));
	}

	@Test
	public void testMissingParametersMeanZeroAndMissingListMeansNoExemptions() {
		RoutingConfiguration.Builder builder = RoutingConfiguration.getDefault();
		GeneralRouter car = builder.build("car", LIMITS, new HashMap<>()).router;
		assertEquals(0, car.getConflictLaneTimeSeconds(), 1e-6);
		assertEquals(0, car.getConflictLaneChangeTimeSeconds(), 1e-6);
		assertTrue(car.getConflictExemptHighways().isEmpty());
		assertFalse(car.getJunctionConflictConfiguration().isEnabled());
	}

	@Test
	public void testInvalidNumericValuesFallBackSafely() {
		RoutingConfiguration.Builder builder = RoutingConfiguration.getDefault();
		Map<String, String> params = new HashMap<>();
		params.put(GeneralRouter.CONFLICT_LANE_TIME, "not-a-number");
		params.put(GeneralRouter.CONFLICT_LANE_CHANGE_TIME, "-5");
		GeneralRouter router = builder.build("bicycle", LIMITS, params).router;
		assertEquals(0, router.getConflictLaneTimeSeconds(), 1e-6);
		assertEquals(0, router.getConflictLaneChangeTimeSeconds(), 1e-6);
		assertFalse(router.getJunctionConflictConfiguration().isEnabled());

		Map<String, String> toleranceParams = new HashMap<>();
		toleranceParams.put(GeneralRouter.TRAFFIC_STRESS_TOLERANCE, "not-a-number");
		GeneralRouter toleranceRouter = builder.build("bicycle", LIMITS, toleranceParams).router;
		assertEquals(50, toleranceRouter.getTrafficStressTolerance(), 1e-6);
		assertTrue(toleranceRouter.getJunctionConflictConfiguration().isEnabled());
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
		assertEquals(0, config.getLaneTimeSeconds(), 1e-6);
		assertEquals(0, config.getLaneChangeTimeSeconds(), 1e-6);
		assertFalse(config.isEnabled());
		assertEquals(new HashSet<>(Arrays.asList("footway")), config.getExemptHighways());
		assertFalse(config.isVulnerableUser());
		assertFalse(config.isImplicitBicycleLane());
		assertEquals(1.0, config.getVulnerableDangerMultiplier(), 1e-6);
	}

	@Test
	public void testConfigurationClampsVulnerableFactorsAndTolerance() {
		ConflictCostConfiguration config = new ConflictCostConfiguration(30, 20, new HashSet<>(),
				true, true, 150, -1, 2, 0.5, -3);
		assertEquals(100, config.getTrafficStressTolerance(), 1e-6);
		assertEquals(0.5, config.getVulnerableDangerMultiplier(), 1e-6);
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
		assertEquals(1.5, config.getHighwayCostMultiplier("tertiary"), 1e-6);
		assertEquals(1.5, config.getHighwayCostMultiplier("tertiary_link"), 1e-6);
		assertEquals(2.0, config.getHighwayCostMultiplier("secondary"), 1e-6);
		assertEquals(2.0, config.getHighwayCostMultiplier("secondary_link"), 1e-6);
		assertEquals(2.5, config.getHighwayCostMultiplier("primary"), 1e-6);
		assertEquals(2.5, config.getHighwayCostMultiplier("primary_link"), 1e-6);
		assertEquals(3.0, config.getHighwayCostMultiplier("trunk"), 1e-6);
		assertEquals(3.0, config.getHighwayCostMultiplier("trunk_link"), 1e-6);
		assertEquals(3.0, config.getHighwayCostMultiplier("motorway"), 1e-6);
		assertEquals(3.0, config.getHighwayCostMultiplier("motorway_link"), 1e-6);
		assertEquals(2.5, config.getHighwayCostMultiplier(" PRIMARY "), 1e-6);
	}
}
