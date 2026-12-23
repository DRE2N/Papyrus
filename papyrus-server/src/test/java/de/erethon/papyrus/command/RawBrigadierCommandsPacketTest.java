package de.erethon.papyrus.command;

import com.mojang.brigadier.arguments.ArgumentType;
import com.mojang.brigadier.arguments.BoolArgumentType;
import com.mojang.brigadier.arguments.DoubleArgumentType;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;
import com.mojang.brigadier.tree.RootCommandNode;
import java.util.List;
import net.minecraft.commands.SuggestionBox;
import net.minecraft.commands.suggestions.SuggestionContext;
import net.minecraft.network.protocol.game.ClientboundCommandsPacket;
import org.bukkit.support.environment.AllFeatures;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;

@AllFeatures
class RawBrigadierCommandsPacketTest {

    @Test
    void acceptsArgumentsAddedByPluginsWhileSending() {
        RootCommandNode<SuggestionContext> root = new RootCommandNode<>();
        List<ArgumentType<?>> types = List.of(StringArgumentType.string(), StringArgumentType.word(), StringArgumentType.greedyString(),
            BoolArgumentType.bool(), IntegerArgumentType.integer(1), DoubleArgumentType.doubleArg());
        for (int i = 0; i < types.size(); i++) {
            root.addChild(LiteralArgumentBuilder.<SuggestionContext>literal("command" + i)
                .then(RequiredArgumentBuilder.argument("value", types.get(i))).build());
        }

        assertDoesNotThrow(() -> new ClientboundCommandsPacket(root, SuggestionBox.COMMAND_NODE_INSPECTOR));
    }
}
