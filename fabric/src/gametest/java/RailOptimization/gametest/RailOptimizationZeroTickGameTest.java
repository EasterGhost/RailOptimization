package RailOptimization.gametest;

import RailOptimization.RailLogicTestAccess;
import RailOptimization.gametest.RailZeroTickTestCases.Layout;
import net.fabricmc.fabric.api.gametest.v1.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;

public class RailOptimizationZeroTickGameTest {
	@GameTest(environment = "railoptimization-gametest:serial_203", structure = "railoptimization-gametest:batch_write_empty", maxTicks = 60)
	public void zeroTickPowerBlock(GameTestHelper helper) {
		RailZeroTickTestCases.run(helper, Layout.POWER_BLOCK, RailLogicTestAccess::forceVanillaAt);
	}

	@GameTest(environment = "railoptimization-gametest:serial_204", structure = "railoptimization-gametest:batch_write_empty", maxTicks = 60)
	public void zeroTickAligned(GameTestHelper helper) {
		RailZeroTickTestCases.run(helper, Layout.ALIGNED, RailLogicTestAccess::forceVanillaAt);
	}

	@GameTest(environment = "railoptimization-gametest:serial_205", structure = "railoptimization-gametest:batch_write_empty", maxTicks = 60)
	public void zeroTickPerpendicular(GameTestHelper helper) {
		RailZeroTickTestCases.run(helper, Layout.PERPENDICULAR, RailLogicTestAccess::forceVanillaAt);
	}

	@GameTest(environment = "railoptimization-gametest:serial_206", structure = "railoptimization-gametest:batch_write_empty", maxTicks = 60)
	public void zeroTickGap(GameTestHelper helper) {
		RailZeroTickTestCases.run(helper, Layout.GAP, RailLogicTestAccess::forceVanillaAt);
	}

	@GameTest(environment = "railoptimization-gametest:serial_207", structure = "railoptimization-gametest:batch_write_empty", maxTicks = 60)
	public void zeroTickRelay(GameTestHelper helper) {
		RailZeroTickTestCases.run(helper, Layout.RELAY, RailLogicTestAccess::forceVanillaAt);
	}

	@GameTest(environment = "railoptimization-gametest:serial_208", structure = "railoptimization-gametest:batch_write_empty", maxTicks = 60)
	public void zeroTickCutFirst(GameTestHelper helper) {
		RailZeroTickTestCases.run(helper, Layout.CUT_FIRST, RailLogicTestAccess::forceVanillaAt);
	}
}
