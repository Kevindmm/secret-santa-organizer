package com.kdmm.secretsanta;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
public class SecretSantaOrganizerApplication {

	public static void main(String[] args) {
		SpringApplication.run(SecretSantaOrganizerApplication.class, args);
	}

}
