package dev.bebomny.beaverdam.discord.services;

import dev.bebomny.beaverdam.discord.events.DiscordReadyEvent;
import dev.bebomny.beaverdam.discord.health.DiscordHealthIndicator;
import net.dv8tion.jda.api.JDA;
import net.dv8tion.jda.api.exceptions.InvalidTokenException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.boot.health.contributor.Health;
import org.springframework.boot.health.contributor.Status;
import org.springframework.context.ApplicationEventPublisher;

import java.time.Duration;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Consumer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class DiscordGatewayLifecycleTest {

    @Mock
    private ApplicationEventPublisher eventPublisher;
    @Mock
    private JDA jda;

    @Test
    void startReturnsNonBlockingRetriesTransientErrorsAndPublishesDiscordReadyEvent() throws Exception {
        CountDownLatch connectedLatch = new CountDownLatch(1);
        AtomicInteger attempts = new AtomicInteger();
        AtomicReference<Consumer<JDA>> readyCallbackRef = new AtomicReference<>();

        JdaFactory factory = onReady -> {
            if (attempts.incrementAndGet() < 3) {
                throw new RuntimeException("Discord unreachable");
            }
            readyCallbackRef.set(onReady);
            connectedLatch.countDown();
            return jda;
        };

        DiscordGatewayLifecycle lifecycle = new DiscordGatewayLifecycle(
                factory, eventPublisher, Duration.ofMillis(10), Duration.ofMillis(20), Duration.ofSeconds(1));

        DiscordHealthIndicator healthIndicator = new DiscordHealthIndicator(lifecycle);
        assertThat(healthIndicator.health().getStatus()).isEqualTo(Status.OUT_OF_SERVICE);

        lifecycle.start();

        assertThat(connectedLatch.await(3, TimeUnit.SECONDS)).isTrue();
        assertThat(attempts.get()).isEqualTo(3);

        // Wait briefly for jdaRef to be published after factory.create returns
        long deadline = System.currentTimeMillis() + 2000;
        while (lifecycle.getJda().isEmpty() && System.currentTimeMillis() < deadline) {
            Thread.sleep(5);
        }

        assertThat(lifecycle.getJda()).containsSame(jda);
        assertThat(lifecycle.getLastStartupError()).isEmpty();
        assertThat(lifecycle.isReady()).isFalse();

        // Trigger JDA ReadyEvent callback
        readyCallbackRef.get().accept(jda);

        assertThat(lifecycle.isReady()).isTrue();
        verify(eventPublisher).publishEvent(new DiscordReadyEvent(jda));

        when(jda.getStatus()).thenReturn(JDA.Status.CONNECTED);
        when(jda.getGatewayPing()).thenReturn(42L);
        Health upHealth = healthIndicator.health();
        assertThat(upHealth.getStatus()).isEqualTo(Status.UP);
        assertThat(upHealth.getDetails()).containsEntry("gateway_ping_ms", 42L);

        when(jda.awaitShutdown(any(Duration.class))).thenReturn(true);
        lifecycle.stop();

        verify(jda).shutdown();
        verify(jda).awaitShutdown(Duration.ofSeconds(1));
        assertThat(lifecycle.isRunning()).isFalse();
        assertThat(lifecycle.getJda()).isEmpty();
    }

    @Test
    void abortsRetriesOnInvalidTokenAndReportsDownHealth() throws Exception {
        CountDownLatch failedLatch = new CountDownLatch(1);
        AtomicInteger attempts = new AtomicInteger();

        JdaFactory factory = onReady -> {
            attempts.incrementAndGet();
            failedLatch.countDown();
            throw new InvalidTokenException();
        };

        DiscordGatewayLifecycle lifecycle = new DiscordGatewayLifecycle(
                factory, eventPublisher, Duration.ofMillis(10), Duration.ofMillis(20), Duration.ofSeconds(1));
        DiscordHealthIndicator healthIndicator = new DiscordHealthIndicator(lifecycle);

        lifecycle.start();

        assertThat(failedLatch.await(2, TimeUnit.SECONDS)).isTrue();
        long deadline = System.currentTimeMillis() + 2000;
        while (lifecycle.getLastStartupError().isEmpty() && System.currentTimeMillis() < deadline) {
            Thread.sleep(5);
        }
        Thread.sleep(50);

        assertThat(attempts.get()).isEqualTo(1);
        assertThat(lifecycle.getJda()).isEmpty();
        assertThat(lifecycle.getLastStartupError()).isPresent();

        Health health = healthIndicator.health();
        assertThat(health.getStatus()).isEqualTo(Status.DOWN);
        assertThat(health.getDetails()).containsKey("error");

        lifecycle.stop();
    }

    @Test
    void stopDuringInFlightInitializationShutsDownCreatedJdaInstance() throws Exception {
        CountDownLatch insideCreate = new CountDownLatch(1);
        CountDownLatch allowReturn = new CountDownLatch(1);
        CountDownLatch shutdownCompleted = new CountDownLatch(1);

        when(jda.awaitShutdown(any(Duration.class))).thenAnswer(invocation -> {
            shutdownCompleted.countDown();
            return true;
        });

        JdaFactory factory = onReady -> {
            insideCreate.countDown();
            try {
                allowReturn.await(3, TimeUnit.SECONDS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            return jda;
        };

        DiscordGatewayLifecycle lifecycle = new DiscordGatewayLifecycle(
                factory, eventPublisher, Duration.ofMillis(10), Duration.ofMillis(20), Duration.ofSeconds(1));

        lifecycle.start();
        assertThat(insideCreate.await(2, TimeUnit.SECONDS)).isTrue();

        lifecycle.stop();
        allowReturn.countDown();

        assertThat(shutdownCompleted.await(2, TimeUnit.SECONDS)).isTrue();
        verify(jda).shutdown();
        verify(jda).awaitShutdown(Duration.ofSeconds(1));
        assertThat(lifecycle.getJda()).isEmpty();
    }
}
