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
		Vec3d start = eye.add(look.multiply(1.5));
		if (start.distanceTo(hit.getPos()) < def.blastRadius * 2) {
			player.sendMessage(Text.literal("Target is too close for this missile."), true);
			return ActionResult.FAIL;
		}

		MissileEntity missile = new MissileEntity(RealMissiles.MISSILE_ENTITY, world);
		missile.launch(def, player, start, hit.getPos());
		serverWorld.spawnEntity(missile);
		world.playSound(null, player.getX(), player.getY(), player.getZ(),
				SoundEvents.ENTITY_FIREWORK_ROCKET_LAUNCH, SoundCategory.PLAYERS, 3.0f, 0.6f);
		player.getItemCooldownManager().set(stack, (int) Math.max(0, def.cooldownSeconds * 20));
		if (!player.isCreative()) stack.decrement(1);
		return ActionResult.SUCCESS;
	}
}
