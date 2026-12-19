package dev.bebomny.beaverdam.discord.services;

import dev.bebomny.beaverdam.discord.JdaProvider;
import dev.bebomny.beaverdam.discord.events.DiscordReadyEvent;
import lombok.extern.slf4j.Slf4j;
import net.dv8tion.jda.api.JDA;
import net.dv8tion.jda.api.exceptions.InvalidTokenException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.SmartLifecycle;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

@Slf4j
@Component
public class DiscordGatewayLifecycle implements SmartLifecycle, JdaProvider {

    private static final Duration DEFAULT_INITIAL_RETRY_DELAY = Duration.ofSeconds(5);
    private static final Duration DEFAULT_MAX_RETRY_DELAY = Duration.ofSeconds(60);
    private static final Duration DEFAULT_SHUTDOWN_TIMEOUT = Duration.ofSeconds(10);

    private final JdaFactory jdaFactory;
    private final ApplicationEventPublisher eventPublisher;
    private final Duration initialRetryDelay;
    private final Duration maxRetryDelay;
    private final Duration shutdownTimeout;

    private final AtomicBoolean running = new AtomicBoolean(false);
    private final AtomicBoolean ready = new AtomicBoolean(false);
    private final AtomicReference<JDA> jdaRef = new AtomicReference<>();
    private final AtomicReference<String> lastStartupError = new AtomicReference<>();
    private volatile Thread bootstrapThread;

    @Autowired
    public DiscordGatewayLifecycle(JdaFactory jdaFactory, ApplicationEventPublisher eventPublisher) {
        this(jdaFactory, eventPublisher, DEFAULT_INITIAL_RETRY_DELAY, DEFAULT_MAX_RETRY_DELAY, DEFAULT_SHUTDOWN_TIMEOUT);
    }

    DiscordGatewayLifecycle(
            JdaFactory jdaFactory,
            ApplicationEventPublisher eventPublisher,
            Duration initialRetryDelay,
            Duration maxRetryDelay,
            Duration shutdownTimeout) {
        this.jdaFactory = jdaFactory;
        this.eventPublisher = eventPublisher;
        this.initialRetryDelay = initialRetryDelay;
        this.maxRetryDelay = maxRetryDelay;
        this.shutdownTimeout = shutdownTimeout;
    }

    @Override
    public void start() {
        if (!running.compareAndSet(false, true)) {
            return;
        }
        bootstrapThread = Thread.ofVirtual()
                .name("discord-jda-bootstrap")
                .start(this::connectWithRetry);
    }

    @Override
    public void stop() {
        running.set(false);
        ready.set(false);

        Thread thread = bootstrapThread;
        if (thread != null) {
            thread.interrupt();
        }

        JDA jda = jdaRef.getAndSet(null);
        if (jda != null) {
            shutdownJda(jda);
        }
    }

    @Override
    public boolean isRunning() {
        return running.get();
    }

    @Override
    public boolean isAutoStartup() {
        return true;
    }

    @Override
    public int getPhase() {
        return Integer.MAX_VALUE - 100;
    }

    @Override
    public Optional<JDA> getJda() {
        return Optional.ofNullable(jdaRef.get());
    }

    @Override
    public boolean isReady() {
        return ready.get();
    }

    @Override
    public Optional<String> getLastStartupError() {
        return Optional.ofNullable(lastStartupError.get());
    }

    private void connectWithRetry() {
        Duration currentBackoff = initialRetryDelay;

        while (running.get() && !Thread.currentThread().isInterrupted()) {
            try {
                log.atInfo().log("Starting Discord JDA connection...");
                JDA instance = jdaFactory.create(this::handleJdaReady);

                if (!running.get()) {
                    log.atInfo().log("Shutdown requested during JDA initialization; shutting down newly created JDA instance");
                    shutdownJda(instance);
                    return;
                }

                lastStartupError.set(null);
                if (!jdaRef.compareAndSet(null, instance)) {
                    if (jdaRef.get() != instance) {
                        shutdownJda(instance);
                    }
                    return;
                }

                if (!running.get()) {
                    JDA raceInstance = jdaRef.getAndSet(null);
                    if (raceInstance != null) {
                        shutdownJda(raceInstance);
                    }
                    return;
                }

                log.atInfo().log("Discord JDA login initiated; awaiting gateway ReadyEvent");
                return;
            } catch (InvalidTokenException e) {
                lastStartupError.set("Invalid Discord bot token: " + e.getMessage());
                log.atError().log("Discord JDA startup aborted due to invalid bot token", e);
                return;
            } catch (Exception e) {
                lastStartupError.set(e.getClass().getSimpleName() + ": " + e.getMessage());
                if (!running.get()) {
                    return;
                }
                log.atWarn().log("Failed to initialize Discord JDA; retrying in {}ms: {}",
                        currentBackoff.toMillis(), e.getMessage());
                try {
                    Thread.sleep(currentBackoff.toMillis());
                } catch (InterruptedException ie) {
                    Thread.currentThread().interrupt();
                    return;
                }
                long nextMs = Math.min(currentBackoff.toMillis() * 2, maxRetryDelay.toMillis());
                currentBackoff = Duration.ofMillis(Math.max(nextMs, 1L));
            }
        }
    }

    private void handleJdaReady(JDA readyJda) {
        if (!running.get()) {
            return;
        }
        jdaRef.compareAndSet(null, readyJda);
        lastStartupError.set(null);
        ready.set(true);
        log.atInfo().log("Discord JDA is ready");
        eventPublisher.publishEvent(new DiscordReadyEvent(readyJda));
    }

    private void shutdownJda(JDA jda) {
        try {
            log.atInfo().log("Shutting down Discord JDA...");
            jda.shutdown();
            if (!jda.awaitShutdown(shutdownTimeout)) {
                log.atWarn().log("Discord JDA did not shut down within {}; forcing shutdownNow()", shutdownTimeout);
                jda.shutdownNow();
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            jda.shutdownNow();
        } catch (Exception e) {
            log.atWarn().log("Error while shutting down Discord JDA", e);
        }
    }
}
