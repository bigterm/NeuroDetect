package in.neurodetect.aimodel;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableAsync;

@SpringBootApplication
@EnableAsync
public class AiModelServiceApplication {

	public static void main(String[] args) {
		SpringApplication.run(AiModelServiceApplication.class, args);
	}
}
