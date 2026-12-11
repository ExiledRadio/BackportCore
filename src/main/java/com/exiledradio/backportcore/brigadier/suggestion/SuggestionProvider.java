// Copyright (c) Microsoft Corporation. All rights reserved.
// Licensed under the MIT license.

package com.exiledradio.backportcore.brigadier.suggestion;

import com.exiledradio.backportcore.brigadier.context.CommandContext;
import com.exiledradio.backportcore.brigadier.exceptions.CommandSyntaxException;

import java.util.concurrent.CompletableFuture;

@FunctionalInterface
public interface SuggestionProvider<S> {
    CompletableFuture<Suggestions> getSuggestions(final CommandContext<S> context, final SuggestionsBuilder builder) throws CommandSyntaxException;
}
