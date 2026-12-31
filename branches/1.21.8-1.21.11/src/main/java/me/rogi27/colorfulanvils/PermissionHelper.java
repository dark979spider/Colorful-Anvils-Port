package me.rogi27.colorfulanvils;

import me.lucko.fabric.api.permissions.v0.Permissions;
import net.minecraft.server.network.ServerPlayerEntity;

public class PermissionHelper {

    private static boolean check(ServerPlayerEntity player, String permission) {
        ColorfulAnvilsConfig config = ColorfulAnvilsConfig.get();
        if (!config.usePermissions) return true;
        try {
            return Permissions.check(player, permission, true);
        } catch (Exception e) {
            return true;
        }
    }

    public static boolean canUseFormatting(ServerPlayerEntity player) {
        return check(player, ColorfulAnvilsConfig.get().usePermission);
    }

    public static boolean canUseLore(ServerPlayerEntity player) {
        return check(player, ColorfulAnvilsConfig.get().lorePermission);
    }

    public static boolean canUseGradient(ServerPlayerEntity player) {
        return check(player, ColorfulAnvilsConfig.get().gradientPermission);
    }

    public static boolean canUseRainbow(ServerPlayerEntity player) {
        return check(player, ColorfulAnvilsConfig.get().rainbowPermission);
    }

    public static String stripDisallowedTags(ServerPlayerEntity player, String text) {
        if (!canUseGradient(player)) text = text.replaceAll("</?gradient[^>]*>", "");
        if (!canUseRainbow(player)) text = text.replaceAll("</?rainbow[^>]*>", "");
        return text;
    }
}
