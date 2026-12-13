package in.neurodetect.questionbank.question;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface QuestionOptionLocalizationRepository extends JpaRepository<QuestionOptionLocalization, UUID> {

	List<QuestionOptionLocalization> findByOption_Id(UUID optionId);

	List<QuestionOptionLocalization> findByOption_IdIn(List<UUID> optionIds);

	Optional<QuestionOptionLocalization> findByOption_IdAndLanguageCode(UUID optionId, String languageCode);
}
