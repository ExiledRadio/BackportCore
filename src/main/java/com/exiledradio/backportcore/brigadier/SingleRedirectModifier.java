// Copyright (c) Microsoft Corporation. All rights reserved.
// Licensed under the MIT license.

package com.exiledradio.backportcore.brigadier;

import com.exiledradio.backportcore.brigadier.context.CommandContext;
import com.exiledradio.backportcore.brigadier.exceptions.CommandSyntaxException;

@FunctionalInterface
public interface SingleRedirectModifier<S> {
    S apply(CommandContext<S> context) throws CommandSyntaxException;
}
