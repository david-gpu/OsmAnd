package net.osmand.router;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;

import java.io.File;
import java.io.RandomAccessFile;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;

import org.junit.Test;

import net.osmand.binary.BinaryMapIndexReader;
import net.osmand.binary.BinaryMapRouteReaderAdapter.RouteRegion;
import net.osmand.binary.RouteDataObject;
import net.osmand.data.LatLon;
import net.osmand.router.RoutingConfiguration.RoutingMemoryLimits;
import net.osmand.shared.data.KLatLon;
import net.osmand.shared.routing.RouteCalcResult;
import net.osmand.shared.routing.RouteCalculationMode;

public class JunctionConflictRoutingTest {

	private static final String MAP = "src/test/resources/routing/junction_conflict_test.obf";
	private static final RoutingMemoryLimits MEMORY_LIMITS = new RoutingMemoryLimits(64, 64);

	private float calculateRoutingTime(LatLon start, LatLon end, boolean conflictEnabled,
			int planRoadDirection, boolean hhOnly) throws Exception {
		RandomAccessFile raf = new RandomAccessFile(MAP, "r");
		try {
			BinaryMapIndexReader[] maps = new BinaryMapIndexReader[] {
					new BinaryMapIndexReader(raf, new File(MAP))
			};
			Map<String, String> params = new HashMap<>();
			params.put(GeneralRouter.CONFLICT_LANE_TIME, conflictEnabled ? "30" : "0");
			params.put(GeneralRouter.CONFLICT_LANE_CHANGE_TIME, conflictEnabled ? "20" : "0");
			RoutingConfiguration config = RoutingConfiguration.getDefault().build("bicycle", MEMORY_LIMITS, params);
			config.planRoadDirection = planRoadDirection;
			RoutePlannerFrontEnd fe = new RoutePlannerFrontEnd();
			fe.CALCULATE_MISSING_MAPS = false;
			if (hhOnly) {
				fe.setDefaultHHRoutingConfig();
				fe.setUseOnlyHHRouting(true);
			}
			RoutingContext ctx = fe.buildRoutingContext(config, null, maps,
					RoutePlannerFrontEnd.RouteCalculationMode.NORMAL);
			ctx.leftSideNavigation = false;
			fe.searchRoute(ctx, start, end, Collections.emptyList());
			return ctx.routingTime;
		} finally {
			raf.close();
		}
	}

	private float delta(LatLon start, LatLon end) throws Exception {
		float baseline = calculateRoutingTime(start, end, false, 0, false);
		float enabled = calculateRoutingTime(start, end, true, 0, false);
		return enabled - baseline;
	}

	@Test
	public void testSameWayStraightAcrossCrossingRoadIsCharged() throws Exception {
		LatLon start = new LatLon(51.9998, 13.0);
		LatLon end = new LatLon(52.0002, 13.0);
		assertEquals(200, delta(start, end), 1.0);
	}

	@Test
	public void testPlanRoadDirectionIsReversible() throws Exception {
		LatLon start = new LatLon(51.9998, 13.0);
		LatLon end = new LatLon(52.0002, 13.0);
		float baseline = calculateRoutingTime(start, end, false, 0, false);
		for (int direction = -1; direction <= 1; direction++) {
			float enabled = calculateRoutingTime(start, end, true, direction, false);
			assertEquals(200, enabled - baseline, 1.0);
		}
	}

	@Test
	public void testTrafficSignalDiscountsStraightMovementButKeepsPermissiveRisk() throws Exception {
		LatLon start = new LatLon(52.0098, 13.0);
		LatLon end = new LatLon(52.0102, 13.0);
		assertEquals(80, delta(start, end), 1.0);
	}

	@Test
	public void testTJunctionChargesMergeLaneAndOutgoingMerge() throws Exception {
		LatLon start = new LatLon(52.0198, 13.0);
		LatLon end = new LatLon(52.02, 12.9998);
		assertEquals(130, delta(start, end), 1.0);
	}

	@Test
	public void testCrossingFootwayChargesOnlyStraightMerge() throws Exception {
		LatLon start = new LatLon(52.0298, 13.0);
		LatLon end = new LatLon(52.0302, 13.0);
		assertEquals(20, delta(start, end), 0.5);
	}

	@Test
	public void testWayTransitionIsNotAConflictNode() throws Exception {
		LatLon start = new LatLon(52.04, 12.9998);
		LatLon end = new LatLon(52.04, 13.0002);
		assertEquals(0, delta(start, end), 0.5);
	}

	@Test
	public void testShapePointsDoNotAddConflictCost() throws Exception {
		LatLon start = new LatLon(52.05, 12.9997);
		LatLon end = new LatLon(52.05, 13.0003);
		assertEquals(0, delta(start, end), 0.5);
	}

	@Test
	public void testConflictCostEnabledForcesJavaPathOverHH() throws Exception {
		LatLon start = new LatLon(51.9998, 13.0);
		LatLon end = new LatLon(52.0002, 13.0);
		float baseline = calculateRoutingTime(start, end, false, 0, false);
		float enabled = calculateRoutingTime(start, end, true, 0, true);
		assertNotNull(baseline);
		assertEquals(200, enabled - baseline, 1.0);
	}

	@Test
	public void testVulnerableTurnMomentumPenaltyStillApplied() {
		GeneralRouter bicycle = RoutingConfiguration.getDefault().getRouter("bicycle");
		assertNotNull(bicycle);
		RouteRegion region = new RouteRegion();
		RouteDataObject northbound = new RouteDataObject(region);
		northbound.types = new int[0];
		northbound.pointsX = new int[] { 0, 0 };
		northbound.pointsY = new int[] { 0, 1000 };
		RouteDataObject eastbound = new RouteDataObject(region);
		eastbound.types = new int[0];
		eastbound.pointsX = new int[] { 0, 1000 };
		eastbound.pointsY = new int[] { 0, 0 };
		BinaryRoutePlanner.RouteSegment prev = new BinaryRoutePlanner.RouteSegment(northbound, 0, 1);
		BinaryRoutePlanner.RouteSegment straight = new BinaryRoutePlanner.RouteSegment(northbound, 0, 1);
		BinaryRoutePlanner.RouteSegment turn = new BinaryRoutePlanner.RouteSegment(eastbound, 0, 1);
		assertEquals(0, bicycle.calculateTurnTime(straight, prev), 1e-6);
		assertEquals(6, bicycle.calculateTurnTime(turn, prev), 1e-6);
	}

	@Test
	public void testSharedPlannerMatchesJavaWithConflictCost() throws Exception {
		LatLon start = new LatLon(51.9998, 13.0);
		LatLon end = new LatLon(52.0002, 13.0);
		Map<String, String> params = new HashMap<>();
		params.put(GeneralRouter.CONFLICT_LANE_TIME, "30");
		params.put(GeneralRouter.CONFLICT_LANE_CHANGE_TIME, "20");
		File file = new File(MAP);
		RandomAccessFile raf = new RandomAccessFile(file, "r");
		BinaryMapIndexReader javaReader = new BinaryMapIndexReader(raf, file);
		net.osmand.shared.binary.BinaryMapIndexReader sharedReader =
				new net.osmand.shared.binary.BinaryMapIndexReader(file.getPath());
		try {
			RoutingConfiguration javaConfig = RoutingConfiguration.getDefault().build("bicycle", MEMORY_LIMITS, params);
			net.osmand.shared.routing.RoutingConfiguration sharedConfig =
					net.osmand.shared.routing.RoutingConfiguration.getDefault().build("bicycle",
							new net.osmand.shared.routing.RoutingConfiguration.RoutingMemoryLimits(64, 64),
							new HashMap<>(params));
			RoutePlannerFrontEnd fe = new RoutePlannerFrontEnd();
			fe.CALCULATE_MISSING_MAPS = false;
			RoutingContext javaCtx = fe.buildRoutingContext(javaConfig, null,
					new BinaryMapIndexReader[] { javaReader }, RoutePlannerFrontEnd.RouteCalculationMode.NORMAL);
			javaCtx.leftSideNavigation = false;
			fe.searchRoute(javaCtx, start, end, Collections.emptyList());

			net.osmand.shared.routing.RoutePlannerFrontEnd sharedFe =
					new net.osmand.shared.routing.RoutePlannerFrontEnd();
			net.osmand.shared.routing.RoutePlannerFrontEnd.CALCULATE_MISSING_MAPS = false;
			net.osmand.shared.routing.RoutingContext sharedCtx = sharedFe.buildRoutingContext(
					sharedConfig, Collections.singletonList(sharedReader), RouteCalculationMode.NORMAL);
			sharedCtx.leftSideNavigation = false;
			RouteCalcResult sharedResult = sharedFe.searchRoute(sharedCtx, new KLatLon(start.getLatitude(), start.getLongitude()),
					new KLatLon(end.getLatitude(), end.getLongitude()), Collections.emptyList());
			assertNotNull(sharedResult);
			assertEquals(javaCtx.routingTime, sharedCtx.routingTime, 1.0);
			assertEquals(javaCtx.getVisitedSegments(), sharedCtx.getVisitedSegments());
		} finally {
			javaReader.close();
			sharedReader.close();
			raf.close();
		}
	}
}
