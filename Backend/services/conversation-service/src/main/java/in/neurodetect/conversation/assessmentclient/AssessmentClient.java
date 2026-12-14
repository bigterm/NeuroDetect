package in.neurodetect.conversation.assessmentclient;

import java.util.UUID;

import in.neurodetect.conversation.assessmentclient.AssessmentModels.AnswerCommand;
import in.neurodetect.conversation.assessmentclient.AssessmentModels.AnswerResult;
import in.neurodetect.conversation.assessmentclient.AssessmentModels.AssessmentView;
import in.neurodetect.conversation.assessmentclient.AssessmentModels.IntakeCommand;
import in.neurodetect.conversation.assessmentclient.AssessmentModels.ProgressResult;
import in.neurodetect.conversation.assessmentclient.AssessmentModels.RoutingOutcome;
import in.neurodetect.conversation.assessmentclient.AssessmentModels.StartCommand;
import in.neurodetect.conversation.assessmentclient.AssessmentModels.StartResult;
import in.neurodetect.conversation.assessmentclient.AssessmentModels.SubmissionResult;
import in.neurodetect.conversation.assessmentclient.AssessmentModels.SubmitCommand;
import in.neurodetect.conversation.assessmentclient.AssessmentModels.VersionedCommand;

public interface AssessmentClient {
	StartResult start(StartCommand command);
	AssessmentView get(UUID assessmentId);
	RoutingOutcome saveIntake(UUID assessmentId, IntakeCommand command);

	default RoutingOutcome saveIntake(UUID assessmentId, IntakeCommand command, String language) {
		return saveIntake(assessmentId, command);
	}

	RoutingOutcome currentQuestion(UUID assessmentId);

	default RoutingOutcome currentQuestion(UUID assessmentId, String language) {
		return currentQuestion(assessmentId);
	}

	AnswerResult submitAnswer(UUID assessmentId, AnswerCommand command);

	default AnswerResult submitAnswer(UUID assessmentId, AnswerCommand command, String language) {
		return submitAnswer(assessmentId, command);
	}
	AssessmentView pause(UUID assessmentId, VersionedCommand command);
	RoutingOutcome resume(UUID assessmentId, VersionedCommand command);
	ProgressResult progress(UUID assessmentId);
	SubmissionResult submit(UUID assessmentId, SubmitCommand command);
}
