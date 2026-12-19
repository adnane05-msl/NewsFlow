package com.newsflow;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@org.springframework.scheduling.annotation.EnableScheduling
@SpringBootApplication
public class NewsflowBackendApplication {

	public static void main(String[] args) {
		SpringApplication.run(NewsflowBackendApplication.class, args);
	}

}
