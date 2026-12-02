package com.devflux.utils;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;

public class TimeUtil
{
	public static long getTimeFromTimeZone(String timeZoneId, String dateTimeStr)
	{
		DateTimeFormatter formatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
		LocalDateTime localDateTime = LocalDateTime.parse(dateTimeStr, formatter);
		ZoneId zoneId = ZoneId.of(timeZoneId);
		ZonedDateTime scheduledTime = localDateTime.atZone(zoneId);
		return scheduledTime.toInstant().toEpochMilli();
	}

}
