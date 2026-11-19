package in.neurodetect.questionbank.importer;

import java.nio.file.Path;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.EnvironmentAware;
import org.springframework.context.annotation.Profile;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.stereotype.Component;

@Component
@Profile("question-import")
public class QuestionImportRunner implements ApplicationRunner, EnvironmentAware {

	private static final Logger LOGGER = LoggerFactory.getLogger(QuestionImportRunner.class);

	private final QuestionnaireImporter importer;
	private final String sourceDirectory;
	private Environment environment;

	public QuestionImportRunner(
			QuestionnaireImporter importer,
			@Value("${question-bank.import.source-directory:}") String sourceDirectory) {
		this.importer = importer;
		this.sourceDirectory = sourceDirectory;
	}

	@Override
	public void setEnvironment(Environment environment) {
		this.environment = environment;
	}

	@Override
	public void run(ApplicationArguments args) {
		if (environment.acceptsProfiles(Profiles.of("production"))) {
			throw new QuestionImportException("The question import profile is disabled in production");
		}
		if (sourceDirectory == null || sourceDirectory.isBlank()) {
			throw new QuestionImportException(
					"Set question-bank.import.source-directory when using the question-import profile");
		}

		ImportSummary summary = importer.importFrom(Path.of(sourceDirectory));
		LOGGER.info(
				"Question import completed: questionnaires={}, inserted={}, alreadyPresent={}, total={}",
				summary.questionnairesProcessed(),
				summary.insertedQuestions(),
				summary.existingQuestions(),
				summary.totalQuestions());
	}
}
