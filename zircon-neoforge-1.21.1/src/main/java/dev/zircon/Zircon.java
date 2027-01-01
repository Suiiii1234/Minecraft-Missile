package dev.zircon;

import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.coordinates.BlockPosArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.world.chunk.RegisterTicketControllersEvent;
import net.neoforged.neoforge.common.world.chunk.TicketController;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

@Mod(Zircon.ID)
public class Zircon {
    public static final String ID = "zircon";

    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(ID);
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(ID);
    private static final DeferredRegister<EntityType<?>> ENTITIES = DeferredRegister.create(Registries.ENTITY_TYPE, ID);
    private static final DeferredRegister<SoundEvent> SOUNDS = DeferredRegister.create(Registries.SOUND_EVENT, ID);
    private static final DeferredRegister<CreativeModeTab> TABS = DeferredRegister.create(Registries.CREATIVE_MODE_TAB, ID);

    public static final DeferredBlock<LauncherBlock> LAUNCHER = BLOCKS.register("zircon_launcher",
            () -> new LauncherBlock(BlockBehaviour.Properties.of().strength(4f, 12f).sound(SoundType.METAL)
                    .requiresCorrectToolForDrops().noOcclusion()));
    public static final DeferredItem<BlockItem> LAUNCHER_ITEM = ITEMS.registerSimpleBlockItem(LAUNCHER);
    public static final DeferredItem<Item> MISSILE_ITEM = ITEMS.register("zircon_missile",
            () -> new TipItem(new Item.Properties().stacksTo(4), "zircon.tip.missile"));
    public static final DeferredItem<Item> DESIGNATOR = ITEMS.register("designator",
            () -> new DesignatorItem(new Item.Properties().stacksTo(1)));

    public static final DeferredHolder<EntityType<?>, EntityType<ZirconEntity>> MISSILE = ENTITIES.register("zircon_missile",
            () -> EntityType.Builder.<ZirconEntity>of(ZirconEntity::new, MobCategory.MISC).sized(0.8f, 0.8f)
                    .clientTrackingRange(32).updateInterval(20).fireImmune().setShouldReceiveVelocityUpdates(false)
                    .build("zircon_missile"));
    public static final DeferredHolder<EntityType<?>, EntityType<BoosterEntity>> BOOSTER = ENTITIES.register("spent_booster",
            () -> EntityType.Builder.<BoosterEntity>of(BoosterEntity::new, MobCategory.MISC).sized(0.8f, 0.8f)
                    .clientTrackingRange(16).updateInterval(1).fireImmune().noSave().build("spent_booster"));

    public static final DeferredHolder<SoundEvent, SoundEvent> LAUNCH_SOUND = sound("launch");
    public static final DeferredHolder<SoundEvent, SoundEvent> CRUISE_SOUND = sound("cruise");
    public static final DeferredHolder<SoundEvent, SoundEvent> DIVE_SOUND = sound("dive");
    public static final DeferredHolder<SoundEvent, SoundEvent> EXPLOSION_SOUND = sound("explosion");
    public static final DeferredHolder<SoundEvent, SoundEvent> BOOM_SOUND = sound("sonic_boom");

    public static final TicketController TICKETS = new TicketController(id("flight"));

    static {
        TABS.register("zircon", () -> CreativeModeTab.builder()
                .title(Component.translatable("itemGroup.zircon"))
                .icon(() -> new ItemStack(MISSILE_ITEM.get()))
                .displayItems((params, out) -> {
                    out.accept(LAUNCHER_ITEM.get());
                    out.accept(MISSILE_ITEM.get());
                    out.accept(DESIGNATOR.get());
                }).build());
    }

    public Zircon(IEventBus bus, ModContainer container) {
        BLOCKS.register(bus);
        ITEMS.register(bus);
        ENTITIES.register(bus);
        SOUNDS.register(bus);
        TABS.register(bus);
        bus.addListener((RegisterTicketControllersEvent event) -> event.register(TICKETS));
        container.registerConfig(ModConfig.Type.SERVER, ZirconConfig.SPEC);
        NeoForge.EVENT_BUS.addListener(Zircon::registerCommands);
    }

    public static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(ID, path);
    }

    private static DeferredHolder<SoundEvent, SoundEvent> sound(String name) {
        return SOUNDS.register(name, () -> SoundEvent.createVariableRangeEvent(id(name)));
    }

    /** /zircon fire <launcher> <target>: for operators and command blocks. */
    private static void registerCommands(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal(ID).requires(s -> s.hasPermission(2))
                .then(Commands.literal("fire")
                        .then(Commands.argument("launcher", BlockPosArgument.blockPos())
                                .then(Commands.argument("target", BlockPosArgument.blockPos())
                                        .executes(Zircon::fireCommand)))));
    }

    private static int fireCommand(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        BlockPos launcher = BlockPosArgument.getLoadedBlockPos(ctx, "launcher");
        BlockPos target = BlockPosArgument.getBlockPos(ctx, "target");
        Component error = Launching.fire(ctx.getSource().getLevel(), launcher, Vec3.atCenterOf(target));
        if (error != null) {
            ctx.getSource().sendFailure(error);
            return 0;
        }
        ctx.getSource().sendSuccess(() -> Component.translatable("zircon.msg.launched",
                target.getX(), target.getY(), target.getZ()), true);
        return 1;
    }
}
