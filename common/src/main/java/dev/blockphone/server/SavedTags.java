package dev.blockphone.server;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;

import java.util.UUID;

/** Liest dieselben gespeicherten Schluessel mit der NBT-API der jeweiligen Spielversion. */
public final class SavedTags {
    private SavedTags() {}

    public static ListTag getList(CompoundTag tag, String key, int type) {
//? if >=26.4 {
/*        return tag.getListOrEmpty(key);
*///?} else {
        return tag.getList(key, type);
//?}
    }

    public static CompoundTag getCompound(ListTag tag, int index) {
//? if >=26.4 {
/*        return tag.getCompoundOrEmpty(index);
*///?} else {
        return tag.getCompound(index);
//?}
    }

    public static boolean hasUUID(CompoundTag tag, String key) {
//? if >=26.4 {
/*        return tag.read(key, net.minecraft.core.UUIDUtil.CODEC).isPresent();
*///?} else {
        return tag.hasUUID(key);
//?}
    }

    public static UUID getUUID(CompoundTag tag, String key) {
//? if >=26.4 {
/*        return tag.read(key, net.minecraft.core.UUIDUtil.CODEC).orElseThrow();
*///?} else {
        return tag.getUUID(key);
//?}
    }

    public static void putUUID(CompoundTag tag, String key, UUID value) {
//? if >=26.4 {
/*        tag.store(key, net.minecraft.core.UUIDUtil.CODEC, value);
*///?} else {
        tag.putUUID(key, value);
//?}
    }

    public static int getInt(CompoundTag tag, String key) {
//? if >=26.4 {
/*        return tag.getIntOr(key, 0);
*///?} else {
        return tag.getInt(key);
//?}
    }

    public static long getLong(CompoundTag tag, String key) {
//? if >=26.4 {
/*        return tag.getLongOr(key, 0L);
*///?} else {
        return tag.getLong(key);
//?}
    }

    public static double getDouble(CompoundTag tag, String key) {
//? if >=26.4 {
/*        return tag.getDoubleOr(key, 0.0);
*///?} else {
        return tag.getDouble(key);
//?}
    }

    public static float getFloat(CompoundTag tag, String key) {
//? if >=26.4 {
/*        return tag.getFloatOr(key, 0.0F);
*///?} else {
        return tag.getFloat(key);
//?}
    }

    public static boolean getBoolean(CompoundTag tag, String key) {
//? if >=26.4 {
/*        return tag.getBooleanOr(key, false);
*///?} else {
        return tag.getBoolean(key);
//?}
    }

    public static String getString(CompoundTag tag, String key) {
//? if >=26.4 {
/*        return tag.getStringOr(key, "");
*///?} else {
        return tag.getString(key);
//?}
    }

}
