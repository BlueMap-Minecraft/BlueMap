/*
 * This file is part of BlueMap, licensed under the MIT License (MIT).
 *
 * Copyright (c) Blue (Lukas Rieger) <https://bluecolored.de>
 * Copyright (c) contributors
 *
 * Permission is hereby granted, free of charge, to any person obtaining a copy
 * of this software and associated documentation files (the "Software"), to deal
 * in the Software without restriction, including without limitation the rights
 * to use, copy, modify, merge, publish, distribute, sublicense, and/or sell
 * copies of the Software, and to permit persons to whom the Software is
 * furnished to do so, subject to the following conditions:
 *
 * The above copyright notice and this permission notice shall be included in
 * all copies or substantial portions of the Software.
 *
 * THE SOFTWARE IS PROVIDED "AS IS", WITHOUT WARRANTY OF ANY KIND, EXPRESS OR
 * IMPLIED, INCLUDING BUT NOT LIMITED TO THE WARRANTIES OF MERCHANTABILITY,
 * FITNESS FOR A PARTICULAR PURPOSE AND NONINFRINGEMENT. IN NO EVENT SHALL THE
 * AUTHORS OR COPYRIGHT HOLDERS BE LIABLE FOR ANY CLAIM, DAMAGES OR OTHER
 * LIABILITY, WHETHER IN AN ACTION OF CONTRACT, TORT OR OTHERWISE, ARISING FROM,
 * OUT OF OR IN CONNECTION WITH THE SOFTWARE OR THE USE OR OTHER DEALINGS IN
 * THE SOFTWARE.
 */
package de.bluecolored.bluemap.fabric;

import com.mojang.brigadier.arguments.ArgumentType;
import com.mojang.brigadier.suggestion.SuggestionProvider;
import de.bluecolored.bluecommands.PermissionRequirement;
import de.bluecolored.bluecommands.brigadier.ArgumentKind;
import de.bluecolored.bluecommands.brigadier.BrigadierAdapter;
import de.bluecolored.bluecommands.brigadier.CommandSuggestions;
import de.bluecolored.bluemap.common.serverinterface.CommandSource;
import lombok.RequiredArgsConstructor;
import net.fabricmc.fabric.api.permission.v1.PermissionPredicates;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.arguments.DoubleArgument;
import net.minecraft.commands.arguments.LongArgument;
import net.minecraft.commands.arguments.StringArgument;
import net.minecraft.commands.suggestions.SuggestionProviders;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;

import java.util.function.Function;
import java.util.function.Predicate;

@RequiredArgsConstructor
public class FabricBrigadierAdapter implements BrigadierAdapter<CommandSource, CommandSourceStack> {

    private final Function<CommandSourceStack, CommandSource> contextConverter;

    @Override
    public CommandSource context(CommandSourceStack source) {
        return contextConverter.apply(source);
    }

    @Override
    public Predicate<CommandSourceStack> requirement(PermissionRequirement permissions, Predicate<CommandSource> contextValidator) {
        return PermissionPredicates.custom(context ->
                permissions.test(permission ->
                        context.checkPermission(toIdentifier(permission), FabricCommandSource.DEFAULT_LEVEL)
                ),
                false
        );
    }

    @Override
    public ArgumentType<?> argumentType(ArgumentKind argumentKind) {
        return switch (argumentKind) {
            case INTEGER -> LongArgument.longArg();
            case NUMBER -> DoubleArgument.doubleArg();
            case WORD -> StringArgument.word();
            case STRING -> StringArgument.string();
            case GREEDY -> StringArgument.greedyString();
        };
    }

    @Override
    public SuggestionProvider<CommandSourceStack> suggestionProvider(CommandSuggestions<CommandSource> suggestions) {
        return SuggestionProviders.serverOnly((server, context, builder) -> {
            CommandSourceStack source = context.getSource().entity() instanceof ServerPlayer player ?
                    player.createCommandSourceStack() :
                    server.createCommandSourceStack();
            return suggestions.suggest(context(source), context, builder);
        });
    }

    /**
     * Convert e.g. "bluemap.status" to an {@link Identifier} using the first node as the namespace: "bluemap:status".
     */
     public static Identifier toIdentifier(String permission) {
        int dot = permission.indexOf('.');
        if (dot == -1) return Identifier.fromNamespaceAndPath(permission, "use");
        return Identifier.fromNamespaceAndPath(permission.substring(0, dot), permission.substring(dot + 1));
    }

}
