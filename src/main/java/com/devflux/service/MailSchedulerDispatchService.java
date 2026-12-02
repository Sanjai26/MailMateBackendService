package com.devflux.service;

import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.temporal.TemporalAdjusters;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import com.devflux.entity.CustomerEntity;
import com.devflux.entity.MailTemplateEntity;
import com.devflux.entity.SchedulerMailEntity;
import com.devflux.entity.SchedulerTemplateEntity;
import com.devflux.enums.MailSchedulerEnum;
import com.devflux.hazelcast.cachemanager.SchedulerCustomerMappingCacheManager;
import com.devflux.hazelcast.cachemanager.SchedulerMailCacheManager;
import com.devflux.hazelcast.cachemanager.SchedulerTemplateCacheManager;
import com.devflux.repository.SchedulerMailRepository;

@Service
public class MailSchedulerDispatchService
{
	private static final Logger							OUT				= LoggerFactory.getLogger(MailSchedulerDispatchService.class);

	private final SchedulerMailCacheManager				schedulerMailCacheManager;

	private final SchedulerTemplateCacheManager			schedulerTemplateCacheManager;

	private final SchedulerCustomerMappingCacheManager	schedulerCustomerMappingCacheManager;

	private final SchedulerMailRepository				mailRepository;

	private final MailService							mailService;

	private final ExecutorService						mailExecutor	= Executors.newFixedThreadPool(4);

	// end of the previous tick; only touched by the single scheduler thread
	private Instant										lastTick		= Instant.now();

	public MailSchedulerDispatchService(SchedulerMailCacheManager schedulerMailCacheManager, SchedulerTemplateCacheManager schedulerTemplateCacheManager, MailService mailService,
			SchedulerCustomerMappingCacheManager schedulerCustomerMappingCacheManager, SchedulerMailRepository mailRepository)
	{
		this.schedulerMailCacheManager = schedulerMailCacheManager;
		this.schedulerTemplateCacheManager = schedulerTemplateCacheManager;
		this.schedulerCustomerMappingCacheManager = schedulerCustomerMappingCacheManager;
		this.mailRepository = mailRepository;
		this.mailService = mailService;
	}

	public void processDueMails()
	{
		Instant windowStart = lastTick;
		Instant windowEnd = Instant.now();
		lastTick = windowEnd;

		System.out.println("================================================== 1 min gone");
		System.out.println("[DEBUG] Window: " + windowStart + " -> " + windowEnd);

		List<SchedulerTemplateEntity> templates = schedulerTemplateCacheManager.getAllActiveSchedulingTemplates();
		System.out.println("[DEBUG] Active templates found: " + (templates == null ? "null" : templates.size()));

		for (SchedulerTemplateEntity template : templates)
		{
			try
			{
				System.out.println("[DEBUG] ---- Template id=" + template.getId() + " ----");

				ZoneId zone = ZoneId.of(template.getTimeZone().getZoneId());
				ZonedDateTime now = windowEnd.atZone(zone);
				System.out.println("[DEBUG] zone=" + zone + ", now(in zone)=" + now);

				ZonedDateTime slot = getLatestSlot(template, now);
				System.out.println("[DEBUG] latest slot=" + slot);

				Instant slotInstant = slot == null ? null : slot.toInstant();

				if (slotInstant == null)
				{
					System.out.println("[DEBUG] SKIP template " + template.getId() + ": no slot returned");
					continue;
				}

				boolean afterStart = slotInstant.isAfter(windowStart);
				boolean notAfterEnd = !slotInstant.isAfter(windowEnd);
				System.out.println("[DEBUG] slotInstant=" + slotInstant + " | isAfter(windowStart)=" + afterStart + " | <=windowEnd=" + notAfterEnd);

				// windowStart < slot <= windowEnd
				if (afterStart && notAfterEnd)
				{
					System.out.println("[DEBUG] >>> SENDING mail for template " + template.getId());
					sendMail(template);
					System.out.println("[DEBUG] <<< Mail sent for template " + template.getId());
				}
				else
				{
					System.out.println("[DEBUG] SKIP template " + template.getId() + ": slot outside window");
				}
			}
			catch (Exception e)
			{
				System.out.println("[DEBUG] ERROR processing template " + template.getId() + ": " + e);
				OUT.error("Failed processing template {}", template.getId(), e);
			}
		}

		System.out.println("[DEBUG] processDueMails finished in " + java.time.Duration.between(windowEnd, Instant.now()).toMillis() + " ms");
	}

	private ZonedDateTime getLatestSlot(SchedulerTemplateEntity entity, ZonedDateTime now)
	{
		ZoneId zone = now.getZone();
		LocalDate today = now.toLocalDate();
		LocalTime time = entity.getScheduleTime();
		String frequency = entity.getFrequency();

		ZonedDateTime slot;

		if ("DAILY".equalsIgnoreCase(frequency))
		{
			slot = ZonedDateTime.of(today, time, zone);
			if (slot.isAfter(now))
			{
				slot = slot.minusDays(1);
			}
		}
		else if ("WEEKLY".equalsIgnoreCase(frequency))
		{
			DayOfWeek day = DayOfWeek.valueOf(entity.getDayOfWeek().toUpperCase());
			slot = ZonedDateTime.of(today.with(TemporalAdjusters.previousOrSame(day)), time, zone);
			if (slot.isAfter(now))
			{
				slot = slot.minusWeeks(1);
			}
		}
		else if ("MONTHLY".equalsIgnoreCase(frequency))
		{
			int dom = entity.getDayOfMonth();
			YearMonth ym = YearMonth.from(today);
			slot = ZonedDateTime.of(ym.atDay(Math.min(dom, ym.lengthOfMonth())), time, zone);
			if (slot.isAfter(now))
			{
				YearMonth prev = ym.minusMonths(1);
				slot = ZonedDateTime.of(prev.atDay(Math.min(dom, prev.lengthOfMonth())), time, zone);
			}
		}
		else
		{
			return null;
		}

		return slot;
	}

	private void sendMail(SchedulerTemplateEntity template)
	{

		List<SchedulerMailEntity> scheduledMails = schedulerMailCacheManager.getAllActiveSchedulingMail();
		Map<Long, List<CustomerEntity>> customerMappings = schedulerCustomerMappingCacheManager.getCustomerSchedulerMap();

		if (scheduledMails == null || scheduledMails.isEmpty())
		{
			return;
		}
		if (customerMappings == null || customerMappings.isEmpty())
		{
			return;
		}

		for (SchedulerMailEntity mailObject : scheduledMails)
		{
			try
			{
				if (mailObject.getMailTemplate() == null)
				{
					continue;
				}

				// Objects.equals instead of == (== on Long compares references
				// and breaks above 127)
				if (!Objects.equals(template.getId(), mailObject.getSchedulerTemplate().getId()))
				{
					continue;
				}

				List<CustomerEntity> customers = customerMappings.get(mailObject.getId());

				if (customers == null || customers.isEmpty())
				{
					System.out.println("[DEBUG] SKIP mail " + mailObject.getId() + ": no customers mapped");
					continue;
				}

				final MailTemplateEntity mailTemplate = mailObject.getMailTemplate();
				final Long mailId = mailObject.getId();
				final List<CustomerEntity> customersCopy = new ArrayList<>(customers);

				mailExecutor.submit(() -> {
					try
					{
						if(mailService.send(customersCopy, mailTemplate))
						{
							mailObject.setStatus(MailSchedulerEnum.SENT.name());
						}
						else
						{
							mailObject.setStatus(MailSchedulerEnum.FAILED.name());
						}
						schedulerMailCacheManager.update(mailObject);
						mailRepository.save(mailObject);
					}
					catch (Exception e)
					{
						OUT.error("Failed sending mail {} for template {}", mailId, template.getId(), e);
					}
				});

			}
			catch (Exception e)
			{
				OUT.error("Failed sending mail {} for template {}", mailObject.getId(), template.getId(), e);
			}
		}
	}
}