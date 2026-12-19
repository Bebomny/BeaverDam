package dev.bebomny.beaverdam.discord.services;

import dev.bebomny.beaverdam.analytics.AnalyticsCommandApi;
import dev.bebomny.beaverdam.analytics.AnalyticsQueryApi;
import dev.bebomny.beaverdam.discord.events.DiscordReadyEvent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.dv8tion.jda.api.JDA;
import net.dv8tion.jda.api.entities.Guild;
import net.dv8tion.jda.api.entities.Member;
import net.dv8tion.jda.api.entities.User;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

@Slf4j
@Service
@RequiredArgsConstructor
public class DiscordMetadataSyncService {

    private final AnalyticsQueryApi analyticsQueryApi;
    private final AnalyticsCommandApi analyticsCommandApi;

    @Async
    @EventListener
    public void onDiscordReady(DiscordReadyEvent event) {
        syncMetadata(event.jda());
    }

    public void syncMetadata(JDA jda) {
        Set<Long> monitoredGuilds = analyticsQueryApi.getMonitoredGuildIds();
        Set<Long> syncedUserIds = new HashSet<>();

        for (Long guildId : monitoredGuilds) {
            Guild guild = jda.getGuildById(guildId);
            if (guild == null) {
                log.atWarn().log("Could not resolve monitored guild {} during Discord metadata sync", guildId);
                continue;
            }

            analyticsCommandApi.upsertGuildMetadata(
                    guild.getIdLong(),
                    guild.getName(),
                    guild.getIconUrl()
            );

            for (Member member : guild.getMembers()) {
                User user = member.getUser();
                if (syncedUserIds.add(user.getIdLong())) {
                    analyticsCommandApi.upsertUserMetadata(
                            user.getIdLong(),
                            user.getName(),
                            user.getEffectiveAvatarUrl()
                    );
                }
            }
        }

        List<Long> missingUserIds = analyticsQueryApi.getUserIdsMissingMetadata();
        List<Long> toBackfill = missingUserIds.stream()
                .filter(id -> !syncedUserIds.contains(id))
                .toList();

        if (!toBackfill.isEmpty()) {
            log.atInfo().log("Backfilling Discord user metadata for {} historical users", toBackfill.size());
            for (Long userId : toBackfill) {
                jda.retrieveUserById(userId).queue(
                        user -> analyticsCommandApi.upsertUserMetadata(
                                user.getIdLong(),
                                user.getName(),
                                user.getEffectiveAvatarUrl()
                        ),
                        failure -> log.atDebug().log("Failed to backfill Discord metadata for user {}: {}",
                                userId, failure.getMessage())
                );
            }
        }
    }
}
