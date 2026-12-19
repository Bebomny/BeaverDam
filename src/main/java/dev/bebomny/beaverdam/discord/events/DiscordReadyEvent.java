package dev.bebomny.beaverdam.discord.events;

import net.dv8tion.jda.api.JDA;

public record DiscordReadyEvent(JDA jda) {
}
