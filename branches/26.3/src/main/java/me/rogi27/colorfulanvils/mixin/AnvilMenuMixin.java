package me.rogi27.colorfulanvils.mixin;

import me.rogi27.colorfulanvils.ColorfulAnvilsConfig;
import me.rogi27.colorfulanvils.TextFormatter;
import me.rogi27.colorfulanvils.PermissionHelper;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.AnvilMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.ItemLore;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(AnvilMenu.class)
public abstract class AnvilMenuMixin extends AbstractContainerMenu {

    @Shadow
    private String itemName;

    @Unique
    private String colorfulanvils$originalName;

    protected AnvilMenuMixin() {
        super(null, 0);
    }

    @Inject(method = "setItemName", at = @At("HEAD"), cancellable = true)
    private void colorfulanvils$handleSetName(String name, CallbackInfoReturnable<Boolean> cir) {
        String sanitized = name == null ? "" : net.minecraft.util.StringUtil.filterText(name);
        ItemStack input = this.slots.get(0).getItem();
        if (name != null && !input.isEmpty()) {
            String current = input.getHoverName().getString();
            if (name.equals(current) || sanitized.equals(net.minecraft.util.StringUtil.filterText(current))) {
                sanitized = current;
            }
        }
        this.colorfulanvils$originalName = sanitized;
        if (sanitized.length() > Short.MAX_VALUE) {
            cir.setReturnValue(false);
            return;
        }
        this.itemName = sanitized;
        ((AnvilMenu)(Object)this).createResult();
        cir.setReturnValue(true);
    }

    @Inject(method = "createResult", at = @At("RETURN"))
    private void colorfulanvils$applyFormatting(CallbackInfo ci) {
        Slot outputSlot = this.slots.get(AnvilMenu.RESULT_SLOT);
        ItemStack output = outputSlot.getItem();
        if (output.isEmpty()) return;

        String nameToFormat = this.colorfulanvils$originalName;
        if (nameToFormat == null || nameToFormat.isEmpty()) nameToFormat = this.itemName;
        if (nameToFormat == null || nameToFormat.isEmpty()) {
            this.colorfulanvils$originalName = null;
            return;
        }
        this.colorfulanvils$originalName = null;

        ItemStack input = this.slots.get(0).getItem();
        if (!input.isEmpty() && nameToFormat.equals(input.getHoverName().getString())) {
            return;
        }

        ColorfulAnvilsConfig config = ColorfulAnvilsConfig.get();
        String loreSep = config.loreSeparator;
        boolean hasLoreSyntax = config.enableLore && loreSep != null && !loreSep.isEmpty()
            && nameToFormat.contains(loreSep);

        if (!hasLoreSyntax && !TextFormatter.hasFormatting(nameToFormat)) {
            return;
        }
        Player player = this.colorfulanvils$getPlayer();
        if (player instanceof ServerPlayer serverPlayer) {
            if (!PermissionHelper.canUseFormatting(serverPlayer)) return;
            if (!PermissionHelper.canUseGradient(serverPlayer))
                nameToFormat = nameToFormat.replaceAll("</?gradient[^>]*>", "");
            if (!PermissionHelper.canUseRainbow(serverPlayer))
                nameToFormat = nameToFormat.replaceAll("</?rainbow[^>]*>", "");
        }

        String sep = config.loreSeparator;
        if (config.enableLore && sep != null && !sep.isEmpty() && nameToFormat.contains(sep)) {
            if (player instanceof ServerPlayer sp && !PermissionHelper.canUseLore(sp)) {
                colorfulanvils$setName(output, TextFormatter.formatName(TextFormatter.extractName(nameToFormat)));
                return;
            }
            TextFormatter.LoreResult result = TextFormatter.parseLore(nameToFormat);
            colorfulanvils$setName(output, TextFormatter.formatName(result.name()));
            if (result.hasLore()) {
                output.set(DataComponents.LORE, new ItemLore(result.loreLines()));
            }
        } else {
            colorfulanvils$setName(output, TextFormatter.formatName(nameToFormat));
        }
    }

    @Unique
    private static void colorfulanvils$setName(ItemStack stack, Component name) {
        if (TextFormatter.isBlank(name)) {
            stack.remove(DataComponents.CUSTOM_NAME);
        } else {
            stack.set(DataComponents.CUSTOM_NAME, name);
        }
    }

    @Unique
    private Player colorfulanvils$getPlayer() {
        for (Slot slot : this.slots) {
            if (slot.container instanceof Inventory playerInv) return playerInv.player;
        }
        return null;
    }
}
