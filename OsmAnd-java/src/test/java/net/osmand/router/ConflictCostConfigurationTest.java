package net.osmand.router;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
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

		RoutingParameter laneTime = bicycle.getParameters().get(GeneralRouter.CONFLICT_LANE_TIME);
		RoutingParameter laneChange = bicycle.getParameters().get(GeneralRouter.CONFLICT_LANE_CHANGE_TIME);
		assertNotNull(laneTime);
		assertNotNull(laneChange);
		assertEquals(RoutingParameterType.NUMERIC, laneTime.getType());
		assertEquals(RoutingParameterType.NUMERIC, laneChange.getType());
		assertEquals(30, laneTime.getDefaultNumeric(), 1e-6);
		assertEquals(20, laneChange.getDefaultNumeric(), 1e-6);
		assertNotNull(laneTime.getName());
		assertNotNull(laneTime.getDescription());
		assertNotNull(laneTime.getPossibleValues());
		assertNotNull(laneTime.getPossibleValueDescriptions());
		assertEquals(laneTime.getPossibleValues().length, laneTime.getPossibleValueDescriptions().length);

		Set<String> expectedExempt = new HashSet<>(Arrays.asList(
				"footway", "cycleway", "path", "pedestrian", "steps", "bridleway"));
		assertEquals(expectedExempt, bicycle.getConflictExemptHighways());
	}

	@Test
	public void testCarProfileDefaultsToDisabled() {
		RoutingConfiguration.Builder builder = RoutingConfiguration.getDefault();
		GeneralRouter car = builder.getRouter("car");
		RoutingParameter laneTime = car.getParameters().get(GeneralRouter.CONFLICT_LANE_TIME);
		RoutingParameter laneChange = car.getParameters().get(GeneralRouter.CONFLICT_LANE_CHANGE_TIME);
		assertEquals(0, laneTime.getDefaultNumeric(), 1e-6);
		assertEquals(0, laneChange.getDefaultNumeric(), 1e-6);
		assertTrue(car.getConflictExemptHighways().isEmpty());
		assertFalse(car.getJunctionConflictConfiguration().isEnabled());
	}

	@Test
	public void testParameterOverridesReachCostModel() {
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
	}
}
