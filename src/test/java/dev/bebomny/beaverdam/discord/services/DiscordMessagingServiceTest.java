package dev.bebomny.beaverdam.discord.services;

import dev.bebomny.beaverdam.discord.JdaProvider;
import dev.bebomny.beaverdam.discord.TargetChannel;
import dev.bebomny.beaverdam.discord.config.DiscordProperties;
import dev.bebomny.beaverdam.discord.entities.DiscordUiMessage;
import net.dv8tion.jda.api.EmbedBuilder;
import net.dv8tion.jda.api.JDA;
import net.dv8tion.jda.api.components.actionrow.ActionRow;
import net.dv8tion.jda.api.components.buttons.Button;
import net.dv8tion.jda.api.entities.Message;
import net.dv8tion.jda.api.entities.MessageEmbed;
import net.dv8tion.jda.api.entities.channel.concrete.TextChannel;
import net.dv8tion.jda.api.requests.restaction.MessageCreateAction;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class DiscordMessagingServiceTest {

    @Mock
    private JdaProvider jdaProvider;
    @Mock
    private JDA jda;
    @Mock
    private DiscordActionService discordActionService;
    @Mock
    private TextChannel textChannel;
    @Mock
    private MessageCreateAction messageCreateAction;
    @Mock
    private Message sentMessage;

    private DiscordMessagingService service;

    @BeforeEach
    void setUp() {
        DiscordProperties properties = new DiscordProperties(
                new DiscordProperties.Bot("test-token", "owner-1", "guild-1"),
                new DiscordProperties.Alert(
                        new DiscordProperties.Alert.Anime("777888999", "111222333", "444555666"),
                        "101010101"
                ),
                new DiscordProperties.DockerServers("fallback.example.com")
        );
        service = new DiscordMessagingService(jdaProvider, discordActionService, properties);
    }

    @Test
    void sendEmbedWithActionsCompletesSynchronouslyBeforeSavingMapping() {
        MessageEmbed embed = new EmbedBuilder().setTitle("Frieren").build();
        List<ActionRow> actionRows = List.of(ActionRow.of(Button.primary("btn-1", "Download")));
        DiscordUiMessage partialMapping = DiscordUiMessage.builder()
                .targetModule("watchpost")
                .targetItemType("anime_rss_item")
                .targetItemId(42L)
                .build();

        when(discordActionService.hasUiMessageMapping("watchpost", "anime_rss_item", 42L)).thenReturn(false);
        when(jdaProvider.getJda()).thenReturn(Optional.of(jda));
        when(jda.getTextChannelById("111222333")).thenReturn(textChannel);
        when(textChannel.getIdLong()).thenReturn(111222333L);
        when(textChannel.sendMessageEmbeds(embed)).thenReturn(messageCreateAction);
        when(messageCreateAction.addComponents(actionRows)).thenReturn(messageCreateAction);
        when(messageCreateAction.complete()).thenReturn(sentMessage);
        when(sentMessage.getIdLong()).thenReturn(987654321L);

        service.sendEmbedWithActions(TargetChannel.ANIME_INTERESTING_FEED, embed, actionRows, partialMapping);

        InOrder inOrder = inOrder(messageCreateAction, discordActionService);
        inOrder.verify(messageCreateAction).complete();
        inOrder.verify(discordActionService).saveMappingAndPublishAnimeDisplayed(partialMapping);
        verify(messageCreateAction, never()).queue(any(), any());
        assertThat(partialMapping.getDiscordMessageId()).isEqualTo(987654321L);
        assertThat(partialMapping.getDiscordChannelId()).isEqualTo(111222333L);
    }

    @Test
    void sendEmbedWithActionsSkipsDuplicateSendWhenMappingAlreadyExists() {
        MessageEmbed embed = new EmbedBuilder().setTitle("Frieren").build();
        List<ActionRow> actionRows = List.of(ActionRow.of(Button.primary("btn-1", "Download")));
        DiscordUiMessage partialMapping = DiscordUiMessage.builder()
                .targetModule("watchpost")
                .targetItemType("anime_rss_item")
                .targetItemId(42L)
                .build();

        when(discordActionService.hasUiMessageMapping("watchpost", "anime_rss_item", 42L)).thenReturn(true);

        service.sendEmbedWithActions(TargetChannel.ANIME_INTERESTING_FEED, embed, actionRows, partialMapping);

        verifyNoInteractions(jdaProvider, jda);
        verify(discordActionService, never()).saveMappingAndPublishAnimeDisplayed(any());
    }

    @Test
    void sendEmbedWithActionsThrowsWhenJdaNotInitializedYet() {
        MessageEmbed embed = new EmbedBuilder().setTitle("Frieren").build();
        List<ActionRow> actionRows = List.of(ActionRow.of(Button.primary("btn-1", "Download")));
        DiscordUiMessage partialMapping = DiscordUiMessage.builder()
                .targetModule("watchpost")
                .targetItemType("anime_rss_item")
                .targetItemId(42L)
                .build();

        when(discordActionService.hasUiMessageMapping("watchpost", "anime_rss_item", 42L)).thenReturn(false);
        when(jdaProvider.getJda()).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.sendEmbedWithActions(
                TargetChannel.ANIME_INTERESTING_FEED, embed, actionRows, partialMapping))
                .isInstanceOf(IllegalStateException.class);

        verify(discordActionService, never()).saveMappingAndPublishAnimeDisplayed(any());
    }

    @Test
    void sendEmbedWithActionsThrowsWhenChannelCannotBeResolved() {
        MessageEmbed embed = new EmbedBuilder().setTitle("Frieren").build();
        List<ActionRow> actionRows = List.of(ActionRow.of(Button.primary("btn-1", "Download")));
        DiscordUiMessage partialMapping = DiscordUiMessage.builder()
                .targetModule("watchpost")
                .targetItemType("anime_rss_item")
                .targetItemId(42L)
                .build();

        when(discordActionService.hasUiMessageMapping("watchpost", "anime_rss_item", 42L)).thenReturn(false);
        when(jdaProvider.getJda()).thenReturn(Optional.of(jda));
        when(jda.getTextChannelById("111222333")).thenReturn(null);

        assertThatThrownBy(() -> service.sendEmbedWithActions(
                TargetChannel.ANIME_INTERESTING_FEED, embed, actionRows, partialMapping))
                .isInstanceOf(IllegalStateException.class);

        verify(discordActionService, never()).saveMappingAndPublishAnimeDisplayed(any());
    }

    @Test
    void sendEmbedWithActionsPropagatesJdaFailureWithoutSavingMapping() {
        MessageEmbed embed = new EmbedBuilder().setTitle("Frieren").build();
        List<ActionRow> actionRows = List.of(ActionRow.of(Button.primary("btn-1", "Download")));
        DiscordUiMessage partialMapping = DiscordUiMessage.builder()
                .targetModule("watchpost")
                .targetItemType("anime_rss_item")
                .targetItemId(42L)
                .build();

        when(discordActionService.hasUiMessageMapping("watchpost", "anime_rss_item", 42L)).thenReturn(false);
        when(jdaProvider.getJda()).thenReturn(Optional.of(jda));
        when(jda.getTextChannelById("111222333")).thenReturn(textChannel);
        when(textChannel.sendMessageEmbeds(embed)).thenReturn(messageCreateAction);
        when(messageCreateAction.addComponents(actionRows)).thenReturn(messageCreateAction);
        when(messageCreateAction.complete()).thenThrow(new RuntimeException("Discord 503"));

        assertThatThrownBy(() -> service.sendEmbedWithActions(
                TargetChannel.ANIME_INTERESTING_FEED, embed, actionRows, partialMapping))
                .isInstanceOf(RuntimeException.class)
                .hasMessageContaining("Discord 503");

        verify(discordActionService, never()).saveMappingAndPublishAnimeDisplayed(any());
    }

    @Test
    void sendTextMessageIsNoOpWhenJdaNotInitializedYet() {
        when(jdaProvider.getJda()).thenReturn(Optional.empty());

        service.sendTextMessage(TargetChannel.CONTROL_PANEL, "hello");

        verifyNoInteractions(jda);
    }
}
