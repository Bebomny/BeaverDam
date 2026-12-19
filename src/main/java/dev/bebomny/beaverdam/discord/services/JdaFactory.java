package dev.bebomny.beaverdam.discord.services;

import net.dv8tion.jda.api.JDA;

import java.util.function.Consumer;

@FunctionalInterface
public interface JdaFactory {
    JDA create(Consumer<JDA> onReady);
}
