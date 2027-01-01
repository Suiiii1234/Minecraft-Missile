package com.example.realmissiles.client;

import com.example.realmissiles.MissileDef;
import net.minecraft.client.render.entity.state.EntityRenderState;

public class MissileRenderState extends EntityRenderState {
	public MissileDef.Model model = new MissileDef.Model();
	public float yaw;
	public float pitch;
}
