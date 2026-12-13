package in.neurodetect.questionbank.question;

import java.util.List;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface QuestionOptionRepository extends JpaRepository<QuestionOption, UUID> {

	List<QuestionOption> findByQuestion_IdOrderByDisplayOrderAsc(UUID questionId);

	List<QuestionOption> findByQuestion_IdInOrderByDisplayOrderAsc(List<UUID> questionIds);

	void deleteByQuestion_Id(UUID questionId);
}
