package dev.zircon;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

/** Run by ./gradlew runGameTestServer. */
@GameTestHolder(Zircon.ID)
@PrefixGameTestTemplate(false)
public final class ZirconGameTests {
    private static final BlockPos LAUNCHER = new BlockPos(4, 1, 4);

    private static BlockPos place(GameTestHelper helper, boolean loaded) {
        helper.setBlock(LAUNCHER, Zircon.LAUNCHER.get().defaultBlockState().setValue(LauncherBlock.LOADED, loaded));
        return helper.absolutePos(LAUNCHER);
    }

    private static void expect(GameTestHelper helper, Component error, String key) {
        String got = error == null ? "launched" : error.getString();
        helper.assertTrue(error != null && error.equals(Component.translatable(key, error.getContents() instanceof
                net.minecraft.network.chat.contents.TranslatableContents c ? c.getArgs() : new Object[0])),
                "expected " + key + ", got " + got);
    }

    @GameTest(template = "empty", batch = "refusals", skyAccess = true)
    public static void refusesBadShots(GameTestHelper helper) {
        BlockPos at = place(helper, false);
        Vec3 far = Vec3.atCenterOf(at.offset(100, 0, 0));
        expect(helper, Launching.fire(helper.getLevel(), at, far), "zircon.msg.empty");
        place(helper, true);
        expect(helper, Launching.fire(helper.getLevel(), at, Vec3.atCenterOf(at.offset(5, 0, 0))), "zircon.msg.too_close");
        helper.setBlock(LAUNCHER.above(8), Blocks.STONE);
        expect(helper, Launching.fire(helper.getLevel(), at, far), "zircon.msg.blocked");
        helper.setBlock(LAUNCHER.above(8), Blocks.AIR);
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "strike", skyAccess = true, timeoutTicks = 800)
    public static void strikesTheTarget(GameTestHelper helper) {
        BlockPos at = place(helper, true);
        BlockPos target = at.offset(0, 0, 160);
        helper.getLevel().getChunkAt(target);
        for (BlockPos p : BlockPos.betweenClosed(target.offset(-1, 0, -1), target.offset(1, 2, 1))) {
            helper.getLevel().setBlockAndUpdate(p, Blocks.STONE.defaultBlockState());
        }
        Component error = Launching.fire(helper.getLevel(), at, Vec3.atCenterOf(target.above(2)));
        helper.assertTrue(error == null, "did not launch: " + (error == null ? "" : error.getString()));
        helper.assertBlockProperty(LAUNCHER, LauncherBlock.LOADED, false);
        helper.succeedWhen(() -> {
            helper.assertTrue(helper.getLevel().getBlockState(target.above(1)).isAir()
                    || helper.getLevel().getBlockState(target.above(1)).is(Blocks.FIRE), "target still standing");
            helper.assertTrue(helper.getLevel().getEntities(Zircon.MISSILE.get(),
                    new AABB(at).inflate(400), e -> true).isEmpty(), "missile still flying");
        });
    }

    /** The launcher is thousands of blocks from anything that keeps chunks loaded. */
    @GameTest(template = "empty", batch = "remote", skyAccess = true, timeoutTicks = 1200)
    public static void firesFromAnUnloadedLauncher(GameTestHelper helper) {
        BlockPos launcher = helper.absolutePos(LAUNCHER).offset(5000, 0, 0);
        BlockPos target = launcher.offset(0, 0, 120);
        helper.getLevel().setBlockAndUpdate(launcher,
                Zircon.LAUNCHER.get().defaultBlockState().setValue(LauncherBlock.LOADED, true));
        helper.getLevel().setBlockAndUpdate(target, Blocks.GOLD_BLOCK.defaultBlockState());
        helper.runAfterDelay(100, () -> {   // let the chunk unload again
            Component error = Launching.fire(helper.getLevel(), launcher, Vec3.atCenterOf(target));
            helper.assertTrue(error == null, "did not launch: " + (error == null ? "" : error.getString()));
            helper.succeedWhen(() -> helper.assertTrue(
                    !helper.getLevel().getBlockState(target).is(Blocks.GOLD_BLOCK), "target still standing"));
        });
    }

    private ZirconGameTests() {
    }
}
