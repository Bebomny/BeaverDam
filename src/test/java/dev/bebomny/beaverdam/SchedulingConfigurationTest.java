package dev.bebomny.beaverdam;

import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.autoconfigure.task.TaskSchedulingAutoConfiguration;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.MergedAnnotations;
import org.springframework.scheduling.TaskScheduler;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.scheduling.concurrent.SimpleAsyncTaskScheduler;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;

class SchedulingConfigurationTest {

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(TaskSchedulingAutoConfiguration.class));

    @Test
    void applicationClassDeclaresEnableScheduling() {
        assertThat(MergedAnnotations.from(BeaverDamApplication.class).isPresent(EnableScheduling.class))
                .as("BeaverDamApplication must explicitly declare @EnableScheduling so TaskSchedulingAutoConfiguration matches")
                .isTrue();
    }

    @Test
    void enableSchedulingAutoConfiguresVirtualThreadTaskScheduler() {
        contextRunner
                .withUserConfiguration(ScheduledAppConfig.class)
                .withPropertyValues(
                        "spring.threads.virtual.enabled=true",
                        "spring.modulith.moments.enabled=false"
                )
                .run(context -> {
                    assertThat(context).hasBean("org.springframework.scheduling.config.internalScheduledAnnotationProcessor");
                    assertThat(context).hasBean("scheduledBeanLazyInitializationExcludeFilter");
                    assertThat(context).hasSingleBean(TaskScheduler.class);
                    assertThat(context.getBean(TaskScheduler.class)).isInstanceOf(SimpleAsyncTaskScheduler.class);

                    ProbeScheduledTask task = context.getBean(ProbeScheduledTask.class);
                    assertThat(task.latch.await(2, TimeUnit.SECONDS)).isTrue();
                    assertThat(task.executedThread.get()).isNotNull();
                    assertThat(task.executedThread.get().isVirtual()).isTrue();
                    assertThat(task.executedThread.get().getName()).startsWith("scheduling-");
                });
    }

    @Configuration
    @EnableScheduling
    static class ScheduledAppConfig {
        @Bean
        ProbeScheduledTask probeScheduledTask() {
            return new ProbeScheduledTask();
        }
    }

    static class ProbeScheduledTask {
        final CountDownLatch latch = new CountDownLatch(1);
        final AtomicReference<Thread> executedThread = new AtomicReference<>();

        @Scheduled(fixedDelay = 25)
        void runProbe() {
            executedThread.compareAndSet(null, Thread.currentThread());
            latch.countDown();
        }
    }
}
