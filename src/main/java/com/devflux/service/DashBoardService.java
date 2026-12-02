package com.devflux.service;

import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.TextStyle;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import org.springframework.stereotype.Service;

import com.devflux.enums.DateRange;
import com.devflux.enums.MailSchedulerEnum;
import com.devflux.hazelcast.cachemanager.SchedulerMailCacheManager;

@Service
public class DashBoardService
{
	private SchedulerTemplateService	schedulerTemplateService;

	private SchedulerMailService		schedulerMailService;

	private CustomerService				customerService;

	private MailTemplateService			mailTemplateService;

	private SchedulerMailCacheManager	schedulerMailCacheManager;

	DashBoardService(SchedulerTemplateService schedulerTemplateService, SchedulerMailService schedulerMailService, CustomerService customerService,
			MailTemplateService mailTemplateService, SchedulerMailCacheManager schedulerMailCacheManager)
	{
		this.schedulerTemplateService = schedulerTemplateService;
		this.schedulerMailService = schedulerMailService;
		this.customerService = customerService;
		this.mailTemplateService = mailTemplateService;
		this.schedulerMailCacheManager = schedulerMailCacheManager;
	}

	public Map<String, Object> getDashboardData()
	{
		Map<String, Object> dashboardData = new java.util.HashMap<>();
		dashboardData.put("totalSchedulerTemplates", schedulerTemplateService.getAllSchedulerTemplates().size());
		dashboardData.put("totalSchedulerMails", schedulerMailService.getAllSchedulerMails().size());
		dashboardData.put("totalMailTemplate", mailTemplateService.getAllMailTemplates().size());
		dashboardData.put("totalCustomers", customerService.getAllcustomersWithAttributes().size());
		dashboardData.put("totalActiveCustomers", customerService.getAllCustomer(true).size());
		dashboardData.put("totalInActiveCustomers", customerService.getAllCustomer(false).size());

		return dashboardData;
	}

	public Map<String, Object> getDashboardChart(String dateRange)
	{
		Map<String, Object> chartData = new java.util.HashMap<>();
		
		if (dateRange.equalsIgnoreCase(DateRange.LAST_30_DAYS.name()))
		{
			getDashboardDataForLast30Days(chartData);
		}
		else if (dateRange.equalsIgnoreCase(DateRange.LAST_6_MONTHS.name()))
		{
			getDashboardDataForLast6Months(chartData);
		}
		else if (dateRange.equalsIgnoreCase(DateRange.LAST_12_MONTHS.name()))
		{
			getDashboardDataForLast1Year(chartData);
		}
		else
		{
			getDashboardDataForLast7Days(chartData);
		}
		return chartData;
	}

	private void getDashboardDataForLast1Year(Map<String, Object> dashboardData)
	{

		LocalDate today = LocalDate.now();

		Map<String, Integer> sentData = new LinkedHashMap<>();
		Map<String, Integer> failedData = new LinkedHashMap<>();

		// Initialize the last 12 months
		for (int i = 11; i >= 0; i--)
		{

			String month = today.minusMonths(i).format(DateTimeFormatter.ofPattern("MMM yyyy", Locale.ENGLISH));

			sentData.put(month, 0);
			failedData.put(month, 0);
		}

		schedulerMailCacheManager.getAll().forEach(schedulerMail -> {

			LocalDate sentDate = schedulerMail.getLastUpdatedAt().toLocalDate();

			String month = sentDate.format(DateTimeFormatter.ofPattern("MMM yyyy", Locale.ENGLISH));

			if (sentData.containsKey(month))
			{

				if (MailSchedulerEnum.SENT.name().equalsIgnoreCase(schedulerMail.getStatus()))
				{

					sentData.merge(month, 1, Integer::sum);

				}
				else if (MailSchedulerEnum.FAILED.name().equalsIgnoreCase(schedulerMail.getStatus()))
				{

					failedData.merge(month, 1, Integer::sum);
				}
			}
		});

		dashboardData.put("sent", sentData);
		dashboardData.put("failed", failedData);
	}

	private void getDashboardDataForLast6Months(Map<String, Object> dashboardData)
	{

		LocalDate today = LocalDate.now();

		Map<String, Integer> sentData = new LinkedHashMap<>();
		Map<String, Integer> failedData = new LinkedHashMap<>();

		// Initialize last 6 months
		for (int i = 5; i >= 0; i--)
		{

			String month = today.minusMonths(i).format(DateTimeFormatter.ofPattern("MMM yyyy", Locale.ENGLISH));

			sentData.put(month, 0);
			failedData.put(month, 0);
		}

		schedulerMailCacheManager.getAll().forEach(schedulerMail -> {

			LocalDate sentDate = schedulerMail.getLastUpdatedAt().toLocalDate();

			String month = sentDate.format(DateTimeFormatter.ofPattern("MMM yyyy", Locale.ENGLISH));

			if (sentData.containsKey(month))
			{

				if (MailSchedulerEnum.SENT.name().equalsIgnoreCase(schedulerMail.getStatus()))
				{

					sentData.merge(month, 1, Integer::sum);

				}
				else if (MailSchedulerEnum.FAILED.name().equalsIgnoreCase(schedulerMail.getStatus()))
				{

					failedData.merge(month, 1, Integer::sum);
				}
			}
		});

		dashboardData.put("sent", sentData);
		dashboardData.put("failed", failedData);
	}

	private void getDashboardDataForLast30Days(Map<String, Object> dashboardData)
	{

		LocalDate today = LocalDate.now();

		Map<String, Integer> sentData = new LinkedHashMap<>();
		Map<String, Integer> failedData = new LinkedHashMap<>();

		// Initialize last 30 days
		for (int i = 29; i >= 0; i--)
		{

			String date = today.minusDays(i).format(DateTimeFormatter.ofPattern("dd MMM", Locale.ENGLISH));

			sentData.put(date, 0);
			failedData.put(date, 0);
		}

		schedulerMailCacheManager.getAll().forEach(schedulerMail -> {

			LocalDate sentDate = schedulerMail.getLastUpdatedAt().toLocalDate();

			String date = sentDate.format(DateTimeFormatter.ofPattern("dd MMM", Locale.ENGLISH));

			if (sentData.containsKey(date))
			{

				if (MailSchedulerEnum.SENT.name().equalsIgnoreCase(schedulerMail.getStatus()))
				{

					sentData.merge(date, 1, Integer::sum);

				}
				else if (MailSchedulerEnum.FAILED.name().equalsIgnoreCase(schedulerMail.getStatus()))
				{

					failedData.merge(date, 1, Integer::sum);
				}
			}
		});

		dashboardData.put("sent", sentData);
		dashboardData.put("failed", failedData);
	}

	private void getDashboardDataForLast7Days(Map<String, Object> dashboardData)
	{

		LocalDate today = LocalDate.now();

		Map<String, Integer> sentData = new LinkedHashMap<>();
		Map<String, Integer> failedData = new LinkedHashMap<>();

		// Initialize last 7 days
		for (int i = 6; i >= 0; i--)
		{

			String date = today.minusDays(i).format(DateTimeFormatter.ofPattern("dd MMM", Locale.ENGLISH));

			sentData.put(date, 0);
			failedData.put(date, 0);
		}

		schedulerMailCacheManager.getAll().forEach(schedulerMail -> {

			LocalDate sentDate = schedulerMail.getLastUpdatedAt().toLocalDate();

			String date = sentDate.format(DateTimeFormatter.ofPattern("dd MMM", Locale.ENGLISH));

			if (sentData.containsKey(date))
			{

				if (MailSchedulerEnum.SENT.name().equalsIgnoreCase(schedulerMail.getStatus()))
				{

					sentData.merge(date, 1, Integer::sum);

				}
				else if (MailSchedulerEnum.FAILED.name().equalsIgnoreCase(schedulerMail.getStatus()))
				{

					failedData.merge(date, 1, Integer::sum);
				}
			}
		});

		dashboardData.put("sent", sentData);
		dashboardData.put("failed", failedData);
	}
}
