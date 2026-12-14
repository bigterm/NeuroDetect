package in.neurodetect.questionbank.importer;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

@Component
@Profile("!test & !integration")
@ConditionalOnProperty(name = "question-bank.dataset-v2.auto-seed", havingValue = "true")
public class MultilingualV2SeedRunner implements ApplicationRunner {

	private static final Logger LOGGER = LoggerFactory.getLogger(MultilingualV2SeedRunner.class);

	private final MultilingualV2DatasetImporter importer;

	public MultilingualV2SeedRunner(MultilingualV2DatasetImporter importer) {
		this.importer = importer;
	}

	@Override
	public void run(ApplicationArguments args) {
		MultilingualV2DatasetImporter.V2ImportReport report = importer.importBundledDataset();
		LOGGER.info(
				"NeuroDetect v2 trilingual dataset ready: version={}, inserted={}, alreadyPresent={}, activeTotal={}, publishedVersions={}",
				report.datasetVersion(),
				report.insertedQuestions(),
				report.alreadyPresentQuestions(),
				report.totalQuestionsInBank(),
				report.publishedVersions());
	}
}
