package in.neurodetect.voice;

import in.neurodetect.voice.config.VoiceProperties;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;

@SpringBootApplication
@EnableConfigurationProperties(VoiceProperties.class)
public class VoiceServiceApplication {

	public static void main(String[] args) {
		SpringApplication.run(VoiceServiceApplication.class, args);
	}
}
