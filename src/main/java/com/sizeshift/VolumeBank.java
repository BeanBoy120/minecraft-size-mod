package com.sizeshift;

import net.minecraft.block.Block;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;

import java.util.HashMap;
import java.util.Map;

/**
 * Keeps things fair when blocks are different sizes. One normal block = 1.0 volume.
 * Breaking a 1/8-size piece gives you 0.125 volume "banked"; once you have a whole 1.0
 * you get a real drop. Placing pieces spends banked volume first, then real items.
 * (Kept in memory only: it resets when the server restarts.)
 */
public final class VolumeBank {
	private static final Map<String, Double> BANK = new HashMap<>();

	private VolumeBank() {
	}

	private static String key(PlayerEntity player, Block block) {
		return player.getUuidAsString() + "|" + Registries.BLOCK.getId(block);
	}

	/** Try to pay for placing something of this volume. Returns false if not enough items. */
	public static boolean pay(PlayerEntity player, Block block, double volume, ItemStack stack) {
		String k = key(player, block);
		double bank = BANK.getOrDefault(k, 0.0);
		if (bank + 1e-9 >= volume) {
			bank -= volume;
		} else {
			int need = (int) Math.ceil(volume - bank - 1e-9);
			if (stack.getCount() < need) {
				return false;
			}
			stack.decrement(need);
			bank += need - volume;
		}
		BANK.put(k, Math.max(0.0, bank));
		return true;
	}

	/** Add broken volume to the bank. Returns how many whole items' worth to drop now. */
	public static int collect(PlayerEntity player, Block block, double volume) {
		String k = key(player, block);
		double bank = BANK.getOrDefault(k, 0.0) + volume;
		int whole = (int) Math.floor(bank + 1e-9);
		bank -= whole;
		BANK.put(k, Math.max(0.0, bank));
		return whole;
	}
}
