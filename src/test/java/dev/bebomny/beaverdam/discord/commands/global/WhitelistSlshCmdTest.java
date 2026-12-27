package dev.bebomny.beaverdam.discord.commands.global;

import com.jagrosh.jdautilities.command.SlashCommandEvent;
import dev.bebomny.beaverdam.dockerintegration.DockerCommandApi;
import net.dv8tion.jda.api.interactions.InteractionContextType;
import net.dv8tion.jda.api.interactions.InteractionHook;
import net.dv8tion.jda.api.interactions.commands.OptionMapping;
import net.dv8tion.jda.api.requests.restaction.WebhookMessageCreateAction;
import net.dv8tion.jda.api.requests.restaction.interactions.ReplyCallbackAction;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.function.Function;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class WhitelistSlshCmdTest {

    @Mock
    private DockerCommandApi dockerCommandApi;

    private WhitelistSlshCmd command;

    @BeforeEach
    void setUp() {
        command = new WhitelistSlshCmd(dockerCommandApi);
    }

    @Test
    void keepsGuildDmAndPrivateChannelContexts() {
        assertThat(command.getContexts()).containsExactlyInAnyOrder(
                InteractionContextType.GUILD,
                InteractionContextType.BOT_DM,
                InteractionContextType.PRIVATE_CHANNEL
        );
    }

    @Test
    @SuppressWarnings("unchecked")
    void rejectsInjectionPayloadBeforeCallingDockerApi() {
        SlashCommandEvent event = mockSlashEvent("steve\nop hacker", "mc-trails-server");
        InteractionHook hook = event.getHook();
        WebhookMessageCreateAction messageAction = mock(WebhookMessageCreateAction.class);
        when(hook.sendMessage(anyString())).thenReturn(messageAction);

        command.execute(event);

        verifyNoInteractions(dockerCommandApi);
        verify(hook).sendMessage(argThat((String msg) -> msg.contains("Invalid Minecraft username")));
        verify(messageAction).queue();
    }

    @Test
    @SuppressWarnings("unchecked")
    void delegatesValidRequestToWhitelistMinecraftPlayer() {
        SlashCommandEvent event = mockSlashEvent("Notch_123", "mc-trails-server");
        InteractionHook hook = event.getHook();
        WebhookMessageCreateAction messageAction = mock(WebhookMessageCreateAction.class);
        when(hook.sendMessage(anyString())).thenReturn(messageAction);

        command.execute(event);

        verify(dockerCommandApi).whitelistMinecraftPlayer("mc-trails-server", "Notch_123");
        verify(dockerCommandApi, never()).sendCommandToContainer(anyString(), anyString());
        verify(hook).sendMessage("User 'Notch_123' added to the whitelist on 'mc-trails-server'");
        verify(messageAction).queue();
    }

    @SuppressWarnings("unchecked")
    private SlashCommandEvent mockSlashEvent(String username, String server) {
        SlashCommandEvent event = mock(SlashCommandEvent.class);
        ReplyCallbackAction deferAction = mock(ReplyCallbackAction.class);
        InteractionHook hook = mock(InteractionHook.class);
        OptionMapping usernameOption = mock(OptionMapping.class);

        when(event.deferReply()).thenReturn(deferAction);
        when(event.getHook()).thenReturn(hook);
        when(event.getOption("username")).thenReturn(usernameOption);
        when(usernameOption.getAsString()).thenReturn(username);
        when(event.getOption(eq("server"), eq("mc-trails-server"), any(Function.class))).thenReturn(server);
        return event;
    }
}
