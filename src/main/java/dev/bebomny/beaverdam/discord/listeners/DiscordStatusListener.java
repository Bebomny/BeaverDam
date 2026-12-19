package dev.bebomny.beaverdam.discord.listeners;

import dev.bebomny.beaverdam.discord.TargetChannel;
import dev.bebomny.beaverdam.discord.events.DiscordReadyEvent;
import dev.bebomny.beaverdam.discord.services.DiscordMessagingService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class DiscordStatusListener {

    private final DiscordMessagingService messagingService;

    @Async
    @EventListener
    public void onDiscordReady(DiscordReadyEvent event) {
        messagingService.sendTextMessage(TargetChannel.CONTROL_PANEL, ":beaver: Beaver Dev Bot ready to go!");
    }
}
