package com.remaslover;

import com.remaslover.config.KafkaConfig;
import com.remaslover.consumer.NativeKafkaConsumer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

//TIP To <b>Run</b> code, press <shortcut actionId="Run"/> or
// click the <icon src="AllIcons.Actions.Execute"/> icon in the gutter.
public class Main {
    private static final Logger log = LoggerFactory.getLogger(
            Main.class
    );

    private final KafkaConfig config;
    private final NativeKafkaConsumer consumer;
    private Thread consumerThread;

    public Main() {
        this.config = new KafkaConfig();
        this.consumer = new NativeKafkaConsumer(config);
    }

    public void start() {
        log.info("=" .repeat(60));
        log.info("Starting Email Service Native Application");
        log.info("=" .repeat(60));
        log.info("Kafka Bootstrap Servers: {}",
                config.getConsumerProperties().getProperty("bootstrap.servers"));
        log.info("Topic: {}", config.getTopic());
        log.info("Group ID: {}",
                config.getConsumerProperties().getProperty("group.id"));
        log.info("=" .repeat(60));

        consumerThread = new Thread(consumer, "kafka-consumer-thread");
        consumerThread.setDaemon(false);
        consumerThread.start();

        log.info("Email service started successfully");

        Runtime.getRuntime().addShutdownHook(new Thread(this::stop));
    }

    public void stop() {
        log.info("Stopping Email Service Native Application...");

        consumer.shutdown();

        try {
            if (consumerThread != null) {
                consumerThread.join(
                        TimeUnit.SECONDS.toMillis(config.getShutdownTimeoutSeconds())
                );
            }
        } catch (InterruptedException e) {
            log.warn("Shutdown interrupted", e);
            Thread.currentThread().interrupt();
        }

        log.info("Email Service Native Application stopped");
    }

    public void waitForShutdown() {
        try {
            CountDownLatch latch = new CountDownLatch(1);
            latch.await();
        } catch (InterruptedException e) {
            log.warn("Main thread interrupted", e);
            Thread.currentThread().interrupt();
        }
    }

    public static void main(String[] args) {
        Main application =
                new Main();

        application.start();
        application.waitForShutdown();
    }
}