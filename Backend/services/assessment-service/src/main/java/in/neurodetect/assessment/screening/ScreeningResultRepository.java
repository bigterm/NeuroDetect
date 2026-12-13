package in.neurodetect.assessment.screening;

import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

public interface ScreeningResultRepository extends JpaRepository<ScreeningResult, UUID> {

	Optional<ScreeningResult> findBySession_Id(UUID sessionId);
}
