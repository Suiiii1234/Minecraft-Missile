package dev.zircon;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Cow;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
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

    private static void expect(GameTestHelper helper, Component message, String key) {
        helper.assertTrue(message != null && message.getContents() instanceof TranslatableContents c
                && c.getKey().equals(key), "expected " + key + ", got " + (message == null ? "null" : message.getString()));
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

    /** No launcher linked: one appears beside the player, fires, reloads and fires again from the same spot. */
    @GameTest(template = "empty", batch = "deploy", skyAccess = true, timeoutTicks = 1200)
    public static void designatorDeploysAndReloads(GameTestHelper helper) {
        for (BlockPos p : BlockPos.betweenClosed(new BlockPos(0, 0, 0), new BlockPos(8, 0, 8))) {
            helper.setBlock(p, Blocks.STONE);
        }
        ServerLevel level = helper.getLevel();
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        Vec3 stand = Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(4, 1, 4)));
        player.moveTo(stand.x, stand.y, stand.z, 0, 0);
        ItemStack designator = new ItemStack(Zircon.DESIGNATOR.get());
        Vec3 target = stand.add(0, 0, 150);

        expect(helper, Designation.strike(level, player, designator, stand.add(20, 0, 0)), "zircon.msg.too_close");
        helper.assertTrue(Designation.linked(designator) == null, "placed a launcher for a refused shot");

        expect(helper, Designation.strike(level, player, designator, target), "zircon.msg.launched");
        BlockPos launcher = Designation.linked(designator);
        helper.assertTrue(launcher != null, "no launcher placed");
        helper.assertTrue(level.getBlockState(launcher).getValue(LauncherBlock.SUMMONED), "not marked as summoned");
        helper.assertTrue(launcher.getCenter().distanceTo(stand) < 14, "launcher not beside the player");
        expect(helper, Designation.strike(level, player, designator, target), "zircon.msg.reloading");

        helper.runAfterDelay(130, () -> {
            helper.assertTrue(level.getBlockState(launcher).getValue(LauncherBlock.LOADED), "did not reload");
            expect(helper, Designation.strike(level, player, designator, target), "zircon.msg.launched");
            helper.assertTrue(launcher.equals(Designation.linked(designator)), "placed a second launcher");
            helper.succeed();
        });
    }

    /** The warhead itself must dig into the ground and hurt what stands nearby. */
    @GameTest(template = "empty", batch = "warhead", skyAccess = true)
    public static void warheadCratersAndHurts(GameTestHelper helper) {
        for (BlockPos p : BlockPos.betweenClosed(new BlockPos(0, 0, 0), new BlockPos(8, 2, 8))) {
            helper.setBlock(p, Blocks.DIRT);
        }
        Cow cow = helper.spawnWithNoFreeWill(EntityType.COW, new BlockPos(7, 3, 4));
        Warhead.detonate(helper.getLevel(), null, Vec3.atBottomCenterOf(helper.absolutePos(new BlockPos(4, 3, 4))));
        helper.assertTrue(!helper.getBlockState(new BlockPos(4, 2, 4)).is(Blocks.DIRT), "no crater");
        helper.assertTrue(!cow.isAlive() || cow.getHealth() < cow.getMaxHealth(), "cow not hurt");
        helper.succeed();
    }

    private ZirconGameTests() {
    }
}
