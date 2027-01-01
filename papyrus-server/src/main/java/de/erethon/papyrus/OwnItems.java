package de.erethon.papyrus;

import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;

/**
 * Items of the item library only borrow a vanilla item for their look and behavior, so they are no material for vanilla
 * recipes, repairs, fuel and trades.
 */
public final class OwnItems {

    private static final String ID = "hephaestus-id";
    private static final String VANILLA = "minecraft:";

    private OwnItems() {
    }

    /**
     * Whether an item is something else than the vanilla item it is based on. Our version of a vanilla material, like an
     * iron ingot based on an iron ingot, still counts as that material. Gear never does.
     */
    public static boolean isOwn(final ItemStack stack) {
        final CustomData custom = stack.get(DataComponents.CUSTOM_DATA);
        if (custom == null) {
            return false;
        }
        final String id = custom.getUnsafe().getStringOr(ID, "");
        if (id.isEmpty() || id.startsWith(VANILLA)) {
            return false;
        }
        return stack.getMaxStackSize() == 1
            || !id.substring(id.indexOf(':') + 1).equals(BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath());
    }
}
