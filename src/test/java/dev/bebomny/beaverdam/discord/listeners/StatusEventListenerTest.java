package dev.bebomny.beaverdam.discord.listeners;

import dev.bebomny.beaverdam.discord.JdaProvider;
import dev.bebomny.beaverdam.discord.entities.DiscordUiMessage;
import dev.bebomny.beaverdam.discord.repos.DiscordUiMessageRepository;
import dev.bebomny.beaverdam.downloader.events.TorrentDownloadFinishedEvent;
import net.dv8tion.jda.api.EmbedBuilder;
import net.dv8tion.jda.api.JDA;
import net.dv8tion.jda.api.entities.Message;
import net.dv8tion.jda.api.entities.MessageEmbed;
import net.dv8tion.jda.api.entities.channel.concrete.TextChannel;
import net.dv8tion.jda.api.exceptions.ErrorResponseException;
import net.dv8tion.jda.api.requests.ErrorResponse;
import net.dv8tion.jda.api.requests.RestAction;
import net.dv8tion.jda.api.requests.restaction.MessageEditAction;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.modulith.events.ApplicationModuleListener;
import org.springframework.scheduling.annotation.Async;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.event.TransactionalEventListener;

import java.awt.*;
import java.lang.reflect.Method;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class StatusEventListenerTest {

    @Mock
    private JdaProvider jdaProvider;
    @Mock
    private JDA jda;
    @Mock
    private DiscordUiMessageRepository uiMsgRepository;
    @Mock
    private TextChannel textChannel;
    @Mock
    private RestAction<Message> retrieveMessageAction;
    @Mock
    private Message message;
    @Mock
    private MessageEditAction editMessageAction;

    private StatusEventListener listener;

    @BeforeEach
    void setUp() {
        listener = new StatusEventListener(jdaProvider, uiMsgRepository);
    }

    @Test
    void onAnimeItemDownloadFinishUsesAsyncTransactionalEventListenerWithoutOuterTransaction() throws NoSuchMethodException {
        Method method = StatusEventListener.class.getMethod("onAnimeItemDownloadFinish", TorrentDownloadFinishedEvent.class);

        assertThat(method.isAnnotationPresent(Async.class)).isTrue();
        assertThat(method.isAnnotationPresent(TransactionalEventListener.class)).isTrue();
        assertThat(method.isAnnotationPresent(Transactional.class)).isFalse();
        assertThat(method.isAnnotationPresent(ApplicationModuleListener.class)).isFalse();
    }

    @Test
    void onAnimeItemDownloadFinishSkipsGracefullyWhenNoDiscordMappingExists() {
        when(uiMsgRepository.findFirstByTargetModuleAndTargetItemTypeAndTargetItemId("watchpost", "anime_rss_item", 55L))
                .thenReturn(Optional.empty());

        listener.onAnimeItemDownloadFinish(new TorrentDownloadFinishedEvent(55L));

        verify(uiMsgRepository).findFirstByTargetModuleAndTargetItemTypeAndTargetItemId("watchpost", "anime_rss_item", 55L);
        verifyNoInteractions(jdaProvider, jda);
    }

    @Test
    void onAnimeItemDownloadFinishThrowsWhenJdaNotInitializedYet() {
        DiscordUiMessage mapping = createMapping(55L);
        when(uiMsgRepository.findFirstByTargetModuleAndTargetItemTypeAndTargetItemId("watchpost", "anime_rss_item", 55L))
                .thenReturn(Optional.of(mapping));
        when(jdaProvider.getJda()).thenReturn(Optional.empty());

        assertThatThrownBy(() -> listener.onAnimeItemDownloadFinish(new TorrentDownloadFinishedEvent(55L)))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("JDA is not initialized yet");
    }

    @Test
    void onAnimeItemDownloadFinishRetrievesAndEditsMessageSynchronously() {
        DiscordUiMessage mapping = createMapping(55L);
        MessageEmbed existingEmbed = new EmbedBuilder().setTitle("Frieren").build();

        when(uiMsgRepository.findFirstByTargetModuleAndTargetItemTypeAndTargetItemId("watchpost", "anime_rss_item", 55L))
                .thenReturn(Optional.of(mapping));
        when(jdaProvider.getJda()).thenReturn(Optional.of(jda));
        when(jda.getTextChannelById(123456L)).thenReturn(textChannel);
        when(textChannel.retrieveMessageById(789012L)).thenReturn(retrieveMessageAction);
        when(retrieveMessageAction.complete()).thenReturn(message);
        when(message.getEmbeds()).thenReturn(List.of(existingEmbed));
        when(message.editMessageEmbeds(any(MessageEmbed.class))).thenReturn(editMessageAction);

        listener.onAnimeItemDownloadFinish(new TorrentDownloadFinishedEvent(55L));

        ArgumentCaptor<MessageEmbed> embedCaptor = ArgumentCaptor.forClass(MessageEmbed.class);
        verify(message).editMessageEmbeds(embedCaptor.capture());
        verify(editMessageAction).complete();
        verify(retrieveMessageAction, never()).queue(any(), any());
        verify(editMessageAction, never()).queue();

        MessageEmbed updated = embedCaptor.getValue();
        assertThat(updated.getColor()).isEqualTo(Color.GREEN);
        assertThat(updated.getFields()).anyMatch(field -> "Downloaded at".equals(field.getName()));
    }

    @Test
    void onAnimeItemDownloadFinishSkipsDuplicateEditWhenAlreadyMarkedDownloaded() {
        DiscordUiMessage mapping = createMapping(55L);
        MessageEmbed alreadyEditedEmbed = new EmbedBuilder()
                .setTitle("Frieren")
                .addField("Downloaded at", "12:00 01.01.2026", true)
                .build();

        when(uiMsgRepository.findFirstByTargetModuleAndTargetItemTypeAndTargetItemId("watchpost", "anime_rss_item", 55L))
                .thenReturn(Optional.of(mapping));
        when(jdaProvider.getJda()).thenReturn(Optional.of(jda));
        when(jda.getTextChannelById(123456L)).thenReturn(textChannel);
        when(textChannel.retrieveMessageById(789012L)).thenReturn(retrieveMessageAction);
        when(retrieveMessageAction.complete()).thenReturn(message);
        when(message.getEmbeds()).thenReturn(List.of(alreadyEditedEmbed));

        listener.onAnimeItemDownloadFinish(new TorrentDownloadFinishedEvent(55L));

        verify(message, never()).editMessageEmbeds(any(MessageEmbed.class));
    }

    @Test
    void onAnimeItemDownloadFinishThrowsWhenChannelCannotBeResolved() {
        DiscordUiMessage mapping = createMapping(55L);
        when(uiMsgRepository.findFirstByTargetModuleAndTargetItemTypeAndTargetItemId("watchpost", "anime_rss_item", 55L))
                .thenReturn(Optional.of(mapping));
        when(jdaProvider.getJda()).thenReturn(Optional.of(jda));
        when(jda.getTextChannelById(123456L)).thenReturn(null);

        assertThatThrownBy(() -> listener.onAnimeItemDownloadFinish(new TorrentDownloadFinishedEvent(55L)))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void onAnimeItemDownloadFinishCompletesGracefullyWhenDiscordMessageWasDeleted() {
        DiscordUiMessage mapping = createMapping(55L);
        ErrorResponseException unknownMessage = mock(ErrorResponseException.class);
        when(unknownMessage.getErrorResponse()).thenReturn(ErrorResponse.UNKNOWN_MESSAGE);

        when(uiMsgRepository.findFirstByTargetModuleAndTargetItemTypeAndTargetItemId("watchpost", "anime_rss_item", 55L))
                .thenReturn(Optional.of(mapping));
        when(jdaProvider.getJda()).thenReturn(Optional.of(jda));
        when(jda.getTextChannelById(123456L)).thenReturn(textChannel);
        when(textChannel.retrieveMessageById(789012L)).thenReturn(retrieveMessageAction);
        when(retrieveMessageAction.complete()).thenThrow(unknownMessage);

        listener.onAnimeItemDownloadFinish(new TorrentDownloadFinishedEvent(55L));

        verify(textChannel).retrieveMessageById(789012L);
    }

    @Test
    void onAnimeItemDownloadFinishPropagatesTransientJdaErrorsForModulithRetry() {
        DiscordUiMessage mapping = createMapping(55L);
        ErrorResponseException serverError = mock(ErrorResponseException.class);
        when(serverError.getErrorResponse()).thenReturn(ErrorResponse.SERVER_ERROR);

        when(uiMsgRepository.findFirstByTargetModuleAndTargetItemTypeAndTargetItemId("watchpost", "anime_rss_item", 55L))
                .thenReturn(Optional.of(mapping));
        when(jdaProvider.getJda()).thenReturn(Optional.of(jda));
        when(jda.getTextChannelById(123456L)).thenReturn(textChannel);
        when(textChannel.retrieveMessageById(789012L)).thenReturn(retrieveMessageAction);
        when(retrieveMessageAction.complete()).thenThrow(serverError);

        assertThatThrownBy(() -> listener.onAnimeItemDownloadFinish(new TorrentDownloadFinishedEvent(55L)))
                .isSameAs(serverError);
    }

    private DiscordUiMessage createMapping(Long itemId) {
        return DiscordUiMessage.builder()
                .id(1L)
                .discordChannelId(123456L)
                .discordMessageId(789012L)
                .targetModule("watchpost")
                .targetItemType("anime_rss_item")
                .targetItemId(itemId)
                .build();
    }
}
