package com.example.realmissiles;

import com.mojang.brigadier.arguments.StringArgumentType;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.itemgroup.v1.FabricItemGroup;
import net.minecraft.command.CommandSource;
import net.minecraft.entity.EntityType;
import net.minecraft.entity.SpawnGroup;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.server.command.CommandManager;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class RealMissiles implements ModInitializer {
	public static final String MOD_ID = "realmissiles";
	public static final Logger LOGGER = LoggerFactory.getLogger(MOD_ID);

	public static Item MISSILE;
	public static EntityType<MissileEntity> MISSILE_ENTITY;

	public static EntityType<BlastEntity> BLAST_ENTITY;

	@Override
	public void onInitialize() {
		MissileConfig.load();

		RegistryKey<Item> itemKey = RegistryKey.of(RegistryKeys.ITEM, id("missile"));
		MISSILE = Registry.register(Registries.ITEM, itemKey,
				new MissileItem(new Item.Settings().registryKey(itemKey).maxCount(16)));

		RegistryKey<EntityType<?>> entityKey = RegistryKey.of(RegistryKeys.ENTITY_TYPE, id("missile"));
		MISSILE_ENTITY = Registry.register(Registries.ENTITY_TYPE, entityKey,
				EntityType.Builder.<MissileEntity>create(MissileEntity::new, SpawnGroup.MISC)
						.dimensions(0.8f, 0.8f)
						.maxTrackingRange(16)
						.trackingTickInterval(1)
						.disableSaving()
						.build(entityKey));

		RegistryKey<EntityType<?>> blastKey = RegistryKey.of(RegistryKeys.ENTITY_TYPE, id("blast"));
		BLAST_ENTITY = Registry.register(Registries.ENTITY_TYPE, blastKey,
				EntityType.Builder.<BlastEntity>create(BlastEntity::new, SpawnGroup.MISC)
						.dimensions(0.5f, 0.5f)
						.maxTrackingRange(16)
						.trackingTickInterval(20)
						.disableSaving()
						.build(blastKey));

		Registry.register(Registries.ITEM_GROUP, id("missiles"), FabricItemGroup.builder()
				.displayName(Text.translatable("itemGroup.realmissiles"))
				.icon(() -> new ItemStack(MISSILE))
				.entries((context, entries) -> {
					for (MissileDef def : MissileConfig.get().missiles) entries.add(MissileItem.stackOf(def));
				})
				.build());

		ServerTickEvents.END_SERVER_TICK.register(server -> Craters.tick());
		ServerLifecycleEvents.SERVER_STOPPING.register(server -> Craters.clear());
		registerCommands();
	}

	private static void registerCommands() {
		CommandRegistrationCallback.EVENT.register((dispatcher, registries, environment) -> dispatcher.register(
				CommandManager.literal("missile")
						.requires(CommandManager.requirePermissionLevel(CommandManager.GAMEMASTERS_CHECK))
						.then(CommandManager.literal("reload").executes(ctx -> {
							if (!MissileConfig.load()) {
								ctx.getSource().sendError(Text.literal("Config has an error, kept the old one. See the log."));
								return 0;
							}
							ctx.getSource().sendFeedback(() -> Text.literal("Missile config reloaded."), true);
							return 1;
						}))
						.then(CommandManager.literal("list").executes(ctx -> {
							for (MissileDef d : MissileConfig.get().missiles) {
								ctx.getSource().sendFeedback(() -> Text.literal(
										d.id + " - " + d.name + " (radius " + d.blastRadius + ")"), false);
							}
							return MissileConfig.get().missiles.size();
						}))
						.then(CommandManager.literal("give")
								.then(CommandManager.argument("id", StringArgumentType.word())
										.suggests((ctx, builder) -> CommandSource.suggestMatching(
												MissileConfig.get().missiles.stream().map(d -> d.id), builder))
										.executes(ctx -> {
											ServerPlayerEntity player = ctx.getSource().getPlayerOrThrow();
											MissileDef def = MissileConfig.get().find(StringArgumentType.getString(ctx, "id"));
											if (def == null) {
												ctx.getSource().sendError(Text.literal("Unknown missile. Try /missile list"));
												return 0;
											}
											player.giveItemStack(MissileItem.stackOf(def));
											return 1;
										})))));
	}

	public static Identifier id(String path) {
		return Identifier.of(MOD_ID, path);
	}
}
