package dev.bebomny.beaverdam.discord;

import net.dv8tion.jda.api.JDA;

import java.util.Optional;

public interface JdaProvider {
    Optional<JDA> getJda();

    boolean isReady();

    Optional<String> getLastStartupError();
}
