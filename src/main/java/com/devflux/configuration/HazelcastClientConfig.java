package com.devflux.configuration;

import java.io.InputStream;

import org.springframework.cache.CacheManager;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import com.hazelcast.client.HazelcastClient;
import com.hazelcast.client.config.ClientConfig;
import com.hazelcast.client.config.XmlClientConfigBuilder;
import com.hazelcast.core.HazelcastInstance;
import com.hazelcast.spring.cache.HazelcastCacheManager;

@Configuration
public class HazelcastClientConfig
{

	@Bean(destroyMethod = "shutdown")
	public HazelcastInstance hazelcastInstance() throws Exception
	{

		try (InputStream inputStream = getClass().getClassLoader().getResourceAsStream("hazelcast-client.xml"))
		{

			if (inputStream == null)
			{
				throw new IllegalStateException("hazelcast-client.xml not found");
			}

			ClientConfig config = new XmlClientConfigBuilder(inputStream).build();

			return HazelcastClient.newHazelcastClient(config);
		}
	}
	
	  @Bean
	    public CacheManager cacheManager(HazelcastInstance hazelcastInstance) {
	        return new HazelcastCacheManager(hazelcastInstance);
	    }
}