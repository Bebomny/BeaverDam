package dev.bebomny.beaverdam.discord.services;

import dev.bebomny.beaverdam.discord.JdaProvider;
import dev.bebomny.beaverdam.discord.TargetChannel;
import dev.bebomny.beaverdam.discord.config.DiscordProperties;
import dev.bebomny.beaverdam.discord.entities.DiscordUiMessage;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import net.dv8tion.jda.api.JDA;
import net.dv8tion.jda.api.components.actionrow.ActionRow;
import net.dv8tion.jda.api.entities.Guild;
import net.dv8tion.jda.api.entities.Message;
import net.dv8tion.jda.api.entities.MessageEmbed;
import net.dv8tion.jda.api.entities.channel.concrete.TextChannel;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Optional;

@Service
@RequiredArgsConstructor
@Slf4j
public class DiscordMessagingService {

    private final JdaProvider jdaProvider;
    private final DiscordActionService discordActionService;
    private final DiscordProperties discordProperties;

    /**
     * Sends an embed with components(buttons, menus) to the targetChannel.
     * Saves the message id to the DiscordUiMessage database for button interactions
     *
     * @param targetChannel  the channel to send the embed to
     * @param embed          the embed message
     * @param actionRows     actionRows with buttons to attach to the embed. Limit 5 buttons or 1 menu per ActionRow
     * @param partialMapping the partially formed discordUiMessage entity to be saved to the database with the received message id
     */
    public void sendEmbedWithActions(TargetChannel targetChannel, MessageEmbed embed, List<ActionRow> actionRows, DiscordUiMessage partialMapping) {
        if (actionRows.stream().anyMatch(row -> row.getComponents().size() > 5)) {
            log.atError().log("Too many action components in one ActionRow! > 5");
            throw new IllegalArgumentException(String.format("Too many action components! For embed %s", embed.getTitle()));
        }

        if (discordActionService.hasUiMessageMapping(
                partialMapping.getTargetModule(),
                partialMapping.getTargetItemType(),
                partialMapping.getTargetItemId())) {
            log.atInfo().log("Discord UI message mapping already exists for {}:{}:{}; skipping duplicate send",
                    partialMapping.getTargetModule(), partialMapping.getTargetItemType(), partialMapping.getTargetItemId());
            return;
        }

        TextChannel channel = resolveChannel(targetChannel);
        if (channel == null) {
            throw new IllegalStateException("Could not resolve Discord text channel for target: " + targetChannel);
        }

        Message sentMessage = channel.sendMessageEmbeds(embed)
                .addComponents(actionRows)
                .complete();

        partialMapping.setDiscordMessageId(sentMessage.getIdLong());
        partialMapping.setDiscordChannelId(channel.getIdLong());

        discordActionService.saveMappingAndPublishAnimeDisplayed(partialMapping);
    }

    /**
     * Sends a standard message to the specified targetChannel
     *
     * @param targetChannel the channel to which to send the message
     * @param text          the message to be sent
     */
    public void sendTextMessage(TargetChannel targetChannel, String text) {
        TextChannel channel = resolveChannel(targetChannel);
        if (channel == null) return;

        channel.sendMessage(text).queue();
    }

    /**
     * Sends a standard message to the specified channelId
     *
     * @param channelId the channel id to which to send the message
     * @param text      the message to be sent
     */
    public void sendTextMessage(String channelId, String text) {
        TextChannel channel = resolveChannel(channelId);
        if (channel == null) return;

        channel.sendMessage(text).queue();
    }

    /**
     * Resolves a TextChannel based on the TargetChannel enum
     *
     * @param targetChannel the TargetChannel to resolve
     * @return TextChannel instance or null when the resolution failed
     */
    private TextChannel resolveChannel(TargetChannel targetChannel) {
        DiscordProperties.Alert alert = discordProperties.alert();
        String channelId = switch (targetChannel) {
            case CONTROL_PANEL -> alert.anime().controlPanelChannel();
            case ANIME_INTERESTING_FEED -> alert.anime().interestingAnimeChannel();
            case ANIME_SILENT_FEED -> alert.anime().silentChannel();
            case DEBUG_LOG -> alert.logChannel();
        };

        return resolveChannel(channelId);
    }

    /**
     * Resolves a TextChannel based on the channelId
     *
     * @param channelId the id of the channel to resolve
     * @return TextChannel instance or null when the resolution failed
     */
    private TextChannel resolveChannel(String channelId) {
        Optional<JDA> jdaOpt = jdaProvider.getJda();
        if (jdaOpt.isEmpty()) {
            log.atWarn().log("Discord JDA is not initialized yet; cannot resolve text channel {}", channelId);
            return null;
        }

        TextChannel textChannel = jdaOpt.get().getTextChannelById(channelId);
        if (textChannel == null) {
            log.atError().log("Could not resolve text channel with id {}", channelId);
        }
        return textChannel;
    }

    public Guild resolveGuild(Long guildId) {
        return jdaProvider.getJda()
                .map(jda -> jda.getGuildById(guildId))
                .orElse(null);
    }
}
