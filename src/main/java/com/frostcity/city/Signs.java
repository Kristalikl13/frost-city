package com.frostcity.city;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.FloatTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;

/** Висящие таблички над районами и хабами: что это и чей квартал. Текстовые «дисплеи» — видны издалека, поворачиваются к игроку. */
public final class Signs {
    private Signs() {}

    static boolean logged;

    static ListTag floats(float... v) {
        ListTag l = new ListTag();
        for (float f : v) l.add(FloatTag.valueOf(f));
        return l;
    }

    static String text(City c, City.Tile t) {
        City.District d = c.districtOf(t);
        String name = t.hub != null ? t.hub.ru : d != null ? d.name : null;
        if (name == null) return null;
        StringBuilder s = new StringBuilder("§6§l").append(name);
        if (d != null && d.type == DType.EXTRACTION && t.dep != Dep.NONE) s.append("\n§7").append(t.dep.ru.toLowerCase());
        if (t.owner != null) s.append("\n§bквартал «").append(t.owner.ru).append("»");
        City.District dd = c.districtOf(t);
        if (dd != null && !dd.buildings.isEmpty() && t.hub == null) {
            StringBuilder b = new StringBuilder();
            for (String n : dd.buildings) { try { b.append(b.length() > 0 ? " · " : "").append(Building.valueOf(n).ru); } catch (Exception ignored) {} }
            s.append("\n§7").append(b);
        }
        return s.toString();
    }

    public static void update(ServerLevel l, City c, City.Tile t) {
        remove(l, t);
        if (t.state != City.TState.BUILT) return;
        String s = text(c, t);
        if (s == null) return;
        double x = c.center.getX() + Hex.cx(t.q, t.r) + 0.5, z = c.center.getZ() + Hex.cz(t.q, t.r) + 13.5;
        double y = c.center.getY() + (t.district != 0 && c.districtOf(t) != null && c.districtOf(t).type == DType.GENERATOR ? 22 : 4.2);
        if (c.districtOf(t) != null && c.districtOf(t).type == DType.GENERATOR) z = c.center.getZ() + 0.5 + 12;
        CompoundTag tag = new CompoundTag();
        tag.putString("id", "minecraft:text_display");
        tag.putString("text", Component.Serializer.toJson(Component.literal(s)));
        tag.putString("billboard", "center");
        tag.putInt("background", 0xA0101418);
        tag.putBoolean("shadow", true);
        tag.putInt("line_width", 220);
        tag.putFloat("view_range", 2.5F);
        CompoundTag tr = new CompoundTag();
        tr.put("translation", floats(0, 0, 0));
        tr.put("left_rotation", floats(0, 0, 0, 1));
        tr.put("right_rotation", floats(0, 0, 0, 1));
        tr.put("scale", floats(1.6F, 1.6F, 1.6F));
        tag.put("transformation", tr);
        final double fx = x, fy = y, fz = z;
        Entity e = EntityType.loadEntityRecursive(tag, l, en -> { en.moveTo(fx, fy, fz, 0, 0); return en; });
        if (e == null) return;
        e.addTag("frostcity_sign");
        l.addFreshEntity(e);
        t.sign = e.getUUID();
        c.setDirty();
    }

    public static void remove(ServerLevel l, City.Tile t) {
        if (t.sign == null) return;
        Entity e = l.getEntity(t.sign);
        if (e != null) e.discard();
        t.sign = null;
    }
}
