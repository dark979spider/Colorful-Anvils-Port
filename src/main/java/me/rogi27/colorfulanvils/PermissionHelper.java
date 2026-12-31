package me.rogi27.colorfulanvils;

import me.lucko.fabric.api.permissions.v0.PermissionCheckEvent;
import net.minecraft.server.level.ServerPlayer;

public class PermissionHelper {

    private static boolean check(ServerPlayer player, String permission) {
        ColorfulAnvilsConfig config = ColorfulAnvilsConfig.get();
        if (!config.usePermissions) return true;
        try {
            return PermissionCheckEvent.EVENT.invoker()
                .onPermissionCheck(player.createCommandSourceStack(), permission)
                .orElse(true);
        } catch (Exception e) {
            return true;
        }
    }

    public static boolean canUseFormatting(ServerPlayer player) {
        return check(player, ColorfulAnvilsConfig.get().usePermission);
    }

    public static boolean canUseLore(ServerPlayer player) {
        return check(player, ColorfulAnvilsConfig.get().lorePermission);
    }

    public static boolean canUseGradient(ServerPlayer player) {
        return check(player, ColorfulAnvilsConfig.get().gradientPermission);
    }

    public static boolean canUseRainbow(ServerPlayer player) {
        return check(player, ColorfulAnvilsConfig.get().rainbowPermission);
    }

    public static String stripDisallowedTags(ServerPlayer player, String text) {
        if (!canUseGradient(player)) text = text.replaceAll("</?gradient[^>]*>", "");
        if (!canUseRainbow(player)) text = text.replaceAll("</?rainbow[^>]*>", "");
        return text;
    }
}
