package com.devflux.configuration;

import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import com.devflux.service.MailSchedulerDispatchService;

@Configuration
public class MailSchedulerConfig
{
	private static final Logger OUT = LoggerFactory.getLogger(MailSchedulerConfig.class);

	@Bean(destroyMethod = "shutdown")
	public ScheduledExecutorService mailSchedulerExecutor(MailSchedulerDispatchService dispatchService)
	{
		ScheduledExecutorService executor = Executors.newSingleThreadScheduledExecutor(r -> {
			Thread t = new Thread(r, "mail-scheduler");
			t.setDaemon(true);
			return t;
		});

		// wait until the next minute boundary (+1s buffer so we never fire a
		// hair early)
		long nowMs = System.currentTimeMillis();
		long initialDelayMs = 60_000 - (nowMs % 60_000) + 1_000;

		executor.scheduleAtFixedRate(() -> {
			try
			{
				dispatchService.processDueMails();
			}
			catch (Throwable t)
			{
				// an uncaught exception would cancel all future runs
				OUT.error("Mail scheduler tick failed", t);
			}
		}, initialDelayMs, Duration.ofMinutes(1).toMillis(), TimeUnit.MILLISECONDS);

		return executor;
	}
}