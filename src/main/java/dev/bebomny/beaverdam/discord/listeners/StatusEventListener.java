package dev.bebomny.beaverdam.discord.listeners;

import dev.bebomny.beaverdam.discord.JdaProvider;
import dev.bebomny.beaverdam.discord.entities.DiscordUiMessage;
import dev.bebomny.beaverdam.discord.repos.DiscordUiMessageRepository;
import dev.bebomny.beaverdam.downloader.events.TorrentDownloadFinishedEvent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.dv8tion.jda.api.EmbedBuilder;
import net.dv8tion.jda.api.JDA;
import net.dv8tion.jda.api.entities.Message;
import net.dv8tion.jda.api.entities.MessageEmbed;
import net.dv8tion.jda.api.entities.channel.concrete.TextChannel;
import net.dv8tion.jda.api.exceptions.ErrorResponseException;
import net.dv8tion.jda.api.requests.ErrorResponse;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;

import java.awt.*;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Optional;

@Component
@RequiredArgsConstructor
@Slf4j
public class StatusEventListener {

    private static final String WATCHPOST_MODULE = "watchpost";
    private static final String ANIME_RSS_ITEM_TYPE = "anime_rss_item";
    private static final String DOWNLOADED_AT_FIELD = "Downloaded at";

    private final JdaProvider jdaProvider;
    private final DiscordUiMessageRepository uiMsgRepository;

    @Async
    @TransactionalEventListener
    public void onAnimeItemDownloadFinish(TorrentDownloadFinishedEvent event) {
        Optional<DiscordUiMessage> mappingOpt = uiMsgRepository
                .findFirstByTargetModuleAndTargetItemTypeAndTargetItemId(
                        WATCHPOST_MODULE, ANIME_RSS_ITEM_TYPE, event.referenceId());

        if (mappingOpt.isEmpty()) {
            log.atInfo().log("No Discord UI message mapping found for anime item {}; skipping embed update", event.referenceId());
            return;
        }

        DiscordUiMessage mapping = mappingOpt.get();

        JDA jda = jdaProvider.getJda()
                .orElseThrow(() -> new IllegalStateException("JDA is not initialized yet for item id " + event.referenceId()));

        TextChannel channel = jda.getTextChannelById(mapping.getDiscordChannelId());
        if (channel == null) {
            log.atWarn().log("Channel resolution failed for channel id {} from item id {}",
                    mapping.getDiscordChannelId(), event.referenceId());
            throw new IllegalStateException("Channel resolution failed for channel id "
                    + mapping.getDiscordChannelId() + " from item id " + event.referenceId());
        }

        Message message;
        try {
            message = channel.retrieveMessageById(mapping.getDiscordMessageId()).complete();
        } catch (ErrorResponseException e) {
            if (e.getErrorResponse() == ErrorResponse.UNKNOWN_MESSAGE) {
                log.atWarn().log("Discord message {} no longer exists for item {}; skipping embed update",
                        mapping.getDiscordMessageId(), event.referenceId());
                return;
            }
            throw e;
        }

        if (message.getEmbeds().isEmpty()) {
            return;
        }

        MessageEmbed existingEmbed = message.getEmbeds().getFirst();
        boolean alreadyMarkedDownloaded = existingEmbed.getFields().stream()
                .anyMatch(field -> DOWNLOADED_AT_FIELD.equals(field.getName()));
        if (alreadyMarkedDownloaded) {
            log.atInfo().log("Discord message {} for item {} is already marked downloaded; skipping duplicate edit",
                    mapping.getDiscordMessageId(), event.referenceId());
            return;
        }

        //Edit the embed with a new "Downloaded At" Field
        EmbedBuilder newEmbed = new EmbedBuilder(existingEmbed);
        String timeNow = LocalDateTime.now().format(DateTimeFormatter.ofPattern("HH:mm dd.MM.yyyy"));
        newEmbed.addField(DOWNLOADED_AT_FIELD, timeNow, true);
        newEmbed.setColor(Color.GREEN);

        message.editMessageEmbeds(newEmbed.build()).complete();
    }

}
