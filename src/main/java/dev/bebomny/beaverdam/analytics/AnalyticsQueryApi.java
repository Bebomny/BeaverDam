package dev.bebomny.beaverdam.analytics;

import dev.bebomny.beaverdam.analytics.api.DiscordGuildVoiceChatDataResult;
import dev.bebomny.beaverdam.analytics.api.DiscordGuildVoiceTimesResult;
import dev.bebomny.beaverdam.analytics.api.DiscordMonitoredGuildResult;
import dev.bebomny.beaverdam.analytics.api.DiscordVoiceTimeResult;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

public interface AnalyticsQueryApi {
    List<DiscordVoiceTimeResult> getTopVoiceTimeUsers(Long guildId, int limit, boolean useLegacyRawQuery);

    Map<Long, List<DiscordVoiceTimeResult>> getVoiceTimesForGuildIds(List<Long> guildIds, int limit, boolean useLegacyRawQuery);

    Set<Long> getMonitoredGuildIds();

    List<DiscordMonitoredGuildResult> getMonitoredGuilds();

    List<DiscordGuildVoiceTimesResult> getVoiceTimesForAllMonitoredGuilds(int limit, boolean useLegacyRawQuery);

    Optional<DiscordGuildVoiceChatDataResult> getGuildVoiceChatData(Long guildId, String sortField, int limit);

    List<Long> getUserIdsMissingMetadata();
}
