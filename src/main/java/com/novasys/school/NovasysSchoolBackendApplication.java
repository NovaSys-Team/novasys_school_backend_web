package com.novasys.school;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
public class NovasysSchoolBackendApplication {

	public static void main(String[] args) {
		SpringApplication.run(NovasysSchoolBackendApplication.class, args);
	}

}
