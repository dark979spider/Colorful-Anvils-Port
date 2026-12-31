package me.rogi27.colorfulanvils.mixin;

import me.rogi27.colorfulanvils.ColorfulAnvilsConfig;
import me.rogi27.colorfulanvils.TextFormatter;
import me.rogi27.colorfulanvils.PermissionHelper;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.LoreComponent;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.screen.AnvilScreenHandler;
import net.minecraft.screen.ScreenHandler;
import net.minecraft.screen.slot.Slot;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.text.Text;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(AnvilScreenHandler.class)
public abstract class AnvilScreenHandlerMixin extends ScreenHandler {

    @Shadow
    private String newItemName;

    @Unique
    private String colorfulanvils$originalName;

    protected AnvilScreenHandlerMixin() {
        super(null, 0);
    }

    @Inject(method = "setNewItemName", at = @At("HEAD"), cancellable = true)
    private void colorfulanvils$handleSetName(String newItemName, CallbackInfoReturnable<Boolean> cir) {
        String sanitized = newItemName == null ? "" : net.minecraft.util.StringHelper.stripInvalidChars(newItemName);
        ItemStack input = this.slots.get(0).getStack();
        if (newItemName != null && !input.isEmpty()) {
            String current = input.getName().getString();
            if (newItemName.equals(current) || sanitized.equals(net.minecraft.util.StringHelper.stripInvalidChars(current))) {
                sanitized = current;
            }
        }
        this.colorfulanvils$originalName = sanitized;
        if (sanitized.length() > Short.MAX_VALUE) {
            cir.setReturnValue(false);
            return;
        }
        this.newItemName = sanitized;
        ((AnvilScreenHandler)(Object)this).updateResult();
        cir.setReturnValue(true);
    }

    @Inject(method = "updateResult", at = @At("RETURN"))
    private void colorfulanvils$applyFormatting(CallbackInfo ci) {
        Slot outputSlot = this.slots.get(AnvilScreenHandler.OUTPUT_ID);
        ItemStack output = outputSlot.getStack();
        if (output.isEmpty()) return;

        String nameToFormat = this.colorfulanvils$originalName;
        if (nameToFormat == null || nameToFormat.isEmpty()) nameToFormat = this.newItemName;
        if (nameToFormat == null || nameToFormat.isEmpty()) {
            this.colorfulanvils$originalName = null;
            return;
        }
        this.colorfulanvils$originalName = null;

        ItemStack input = this.slots.get(0).getStack();
        if (!input.isEmpty() && nameToFormat.equals(input.getName().getString())) {
            return;
        }

        ColorfulAnvilsConfig config = ColorfulAnvilsConfig.get();
        String loreSep = config.loreSeparator;
        boolean hasLoreSyntax = config.enableLore && loreSep != null && !loreSep.isEmpty()
            && nameToFormat.contains(loreSep);

        if (!hasLoreSyntax && !TextFormatter.hasFormatting(nameToFormat)) {
            return;
        }
        PlayerEntity player = this.colorfulanvils$getPlayer();
        if (player instanceof ServerPlayerEntity serverPlayer) {
            if (!PermissionHelper.canUseFormatting(serverPlayer)) return;
            if (!PermissionHelper.canUseGradient(serverPlayer))
                nameToFormat = nameToFormat.replaceAll("</?gradient[^>]*>", "");
            if (!PermissionHelper.canUseRainbow(serverPlayer))
                nameToFormat = nameToFormat.replaceAll("</?rainbow[^>]*>", "");
        }

        String sep = config.loreSeparator;
        if (config.enableLore && sep != null && !sep.isEmpty() && nameToFormat.contains(sep)) {
            if (player instanceof ServerPlayerEntity sp && !PermissionHelper.canUseLore(sp)) {
                colorfulanvils$setName(output, TextFormatter.formatName(TextFormatter.extractName(nameToFormat)));
                return;
            }
            TextFormatter.LoreResult result = TextFormatter.parseLore(nameToFormat);
            colorfulanvils$setName(output, TextFormatter.formatName(result.name()));
            if (result.hasLore()) {
                output.set(DataComponentTypes.LORE, new LoreComponent(result.loreLines()));
            }
        } else {
            colorfulanvils$setName(output, TextFormatter.formatName(nameToFormat));
        }
    }

    @Unique
    private static void colorfulanvils$setName(ItemStack stack, Text name) {
        if (TextFormatter.isBlank(name)) {
            stack.remove(DataComponentTypes.CUSTOM_NAME);
        } else {
            stack.set(DataComponentTypes.CUSTOM_NAME, name);
        }
    }

    @Unique
    private PlayerEntity colorfulanvils$getPlayer() {
        for (Slot slot : this.slots) {
            if (slot.inventory instanceof net.minecraft.entity.player.PlayerInventory playerInv) return playerInv.player;
        }
        return null;
    }
}
