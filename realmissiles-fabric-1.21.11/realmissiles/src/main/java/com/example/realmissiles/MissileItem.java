package com.example.realmissiles;

import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.CustomModelDataComponent;
import net.minecraft.component.type.NbtComponent;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.nbt.NbtCompound;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Hand;
import net.minecraft.util.hit.BlockHitResult;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.RaycastContext;
import net.minecraft.world.World;

import java.util.List;

public class MissileItem extends Item {
	public MissileItem(Settings settings) {
		super(settings);
	}

	public static ItemStack stackOf(MissileDef def) {
		ItemStack stack = new ItemStack(RealMissiles.MISSILE);
		NbtCompound nbt = new NbtCompound();
		nbt.putString("missile", def.id);
		stack.set(DataComponentTypes.CUSTOM_DATA, NbtComponent.of(nbt));
		stack.set(DataComponentTypes.ITEM_NAME, Text.literal(def.name));
		stack.set(DataComponentTypes.CUSTOM_MODEL_DATA,
				new CustomModelDataComponent(List.of(), List.of(), List.of(def.icon), List.of()));
		return stack;
	}

	@Override
	public ActionResult use(World world, PlayerEntity player, Hand hand) {
		if (!(world instanceof ServerWorld serverWorld)) return ActionResult.SUCCESS;

		ItemStack stack = player.getStackInHand(hand);
		NbtComponent data = stack.get(DataComponentTypes.CUSTOM_DATA);
		String id = data == null ? "" : data.copyNbt().getString("missile", "");
		MissileDef def = MissileConfig.get().find(id);
		if (def == null) {
			player.sendMessage(Text.literal("Unknown missile. Use the creative tab or /missile give."), true);
			return ActionResult.FAIL;
		}

		Vec3d eye = player.getEyePos();
		Vec3d look = player.getRotationVec(1.0f);
		BlockHitResult hit = world.raycast(new RaycastContext(eye,
				eye.add(look.multiply(MissileConfig.get().maxRange)),
				RaycastContext.ShapeType.COLLIDER, RaycastContext.FluidHandling.ANY, player));
		if (hit.getType() == HitResult.Type.MISS) {
			player.sendMessage(Text.literal("No target in range."), true);
			return ActionResult.FAIL;
		}
		MissileConfig config = MissileConfig.get();
		Vec3d aim = hit.getPos();
		if (eye.distanceTo(aim) < def.blastRadius * 2) {
			player.sendMessage(Text.literal("Target is too close for this missile."), true);
			return ActionResult.FAIL;
		}

		int count = 1;
		if (player.isSneaking()) {
			count = player.isCreative() ? config.barrageCount : Math.min(config.barrageCount, stack.getCount());
		}
		Vec3d heading = new Vec3d(look.x, 0, look.z).normalize();
		var random = world.getRandom();
		for (int i = 0; i < count; i++) {
			Vec3d target = aim;
			if (i > 0) {
				double angle = random.nextDouble() * Math.PI * 2;
				double scatter = Math.sqrt(random.nextDouble()) * def.blastRadius * config.barrageSpread;
				target = aim.add(Math.cos(angle) * scatter, 0, Math.sin(angle) * scatter);
			}
			Vec3d start = eye.add(look.multiply(1.5));
			if (config.strikeFromSky) {
				// They come in from over your head. Later ones start higher, so they land one by one.
				double height = 130;
				double back = 45;
				if (def.flight.equals("cruise")) {
					height = 60;
					back = 100;
				} else if (def.flight.equals("direct")) {
					height = 100;
					back = 70;
				}
				double later = 1 + i * 0.22;
				start = target.add(-heading.x * back * later, height * later, -heading.z * back * later);
			}
			MissileEntity missile = new MissileEntity(RealMissiles.MISSILE_ENTITY, world);
			missile.launch(def, player, start, target, config.strikeFromSky);
			serverWorld.spawnEntity(missile);
		}
		player.sendMessage(Text.literal("Strike inbound: " + count + " x " + def.name), true);
		world.playSound(null, player.getX(), player.getY(), player.getZ(),
				SoundEvents.ENTITY_FIREWORK_ROCKET_LAUNCH, SoundCategory.PLAYERS, 3.0f, 0.6f);
		player.getItemCooldownManager().set(stack, (int) Math.max(0, def.cooldownSeconds * 20));
		if (!player.isCreative()) stack.decrement(count);
		return ActionResult.SUCCESS;
	}
}
