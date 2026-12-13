package in.neurodetect.notification.service;

import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.stereotype.Component;

@Component
public class NotificationTemplateCatalog {

	public record ResolvedTemplate(
			String notificationType,
			String title,
			String body,
			String priority,
			String actionPath,
			boolean mandatory
	) {}

	public static final Set<String> MANDATORY_TYPES = Set.of(
			"CASE_ASSIGNMENT_REVOKED",
			"CLINICAL_ESCALATION_REQUIRED");

	public static final List<String> CONFIGURABLE_TYPES = List.of(
			"CASE_ASSIGNED",
			"CASE_ASSIGNMENT_REVOKED",
			"ASSESSMENT_SUBMITTED",
			"CLINICAL_REVIEW_REQUIRED",
			"CLINICAL_REVIEW_COMPLETED",
			"REPORT_RELEASED",
			"NEW_MESSAGE",
			"QUESTION_REVIEW_REQUESTED");

	public ResolvedTemplate resolve(
			String eventType,
			String resourceId,
			String recipientRoleHint,
			Map<String, Object> payload) {
		String role = recipientRoleHint == null ? "" : recipientRoleHint.toUpperCase();
		String safeId = resourceId == null ? "" : resourceId.replaceAll("[^A-Za-z0-9\\-_]", "");

		return switch (eventType) {
			case "case.doctor.assigned.v1" -> new ResolvedTemplate(
					"CASE_ASSIGNED",
					"New patient assigned",
					"A clinical case has been assigned to you for review.",
					"IMPORTANT",
					safeId.isEmpty() ? "/doctor/reviews" : "/doctor/reviews",
					false);
			case "case.doctor.assignment.revoked.v1" -> new ResolvedTemplate(
					"CASE_ASSIGNMENT_REVOKED",
					"Case assignment updated",
					"Your access to an assigned case has changed.",
					"URGENT_SYSTEM",
					"/doctor/patients",
					true);
			case "assessment.submitted.v1" -> new ResolvedTemplate(
					"ASSESSMENT_SUBMITTED",
					"New screening submitted",
					"A screening assessment has been submitted and is ready for triage or review.",
					"IMPORTANT",
					"ADMIN".equals(role) ? "/admin/assignments" : "/doctor/reviews",
					false);
			case "assessment.escalation.required.v1" -> new ResolvedTemplate(
					"CLINICAL_ESCALATION_REQUIRED",
					"Clinical attention flag",
					"A screening flagged an item requiring prompt operational attention.",
					"URGENT_SYSTEM",
					"ADMIN".equals(role) ? "/admin/assignments" : "/doctor/reviews",
					true);
			case "clinical.review.required.v1" -> new ResolvedTemplate(
					"CLINICAL_REVIEW_REQUIRED",
					"Clinical review required",
					"An assessment is awaiting your clinical review.",
					"IMPORTANT",
					safeId.isEmpty() ? "/doctor/reviews" : "/doctor/reviews/" + safeId,
					false);
			case "clinical.review.completed.v1" -> new ResolvedTemplate(
					"CLINICAL_REVIEW_COMPLETED",
					"Assessment review updated",
					"The clinical review status for an assessment has been updated.",
					"NORMAL",
					"PARENT".equals(role) ? "/parent/cases" : "/admin/cases",
					false);
			case "report.released.v1" -> new ResolvedTemplate(
					"REPORT_RELEASED",
					"Your report is ready",
					"A reviewed screening report is now available in your account.",
					"IMPORTANT",
					"/parent/assessments",
					false);
			case "messaging.message.created.v1" -> new ResolvedTemplate(
					"NEW_MESSAGE",
					"New message",
					"You have a new message from your care team.",
					"NORMAL",
					"DOCTOR".equals(role)
							? (safeId.isEmpty() ? "/doctor/messages" : "/doctor/messages?threadId=" + safeId)
							: (safeId.isEmpty() ? "/parent/messages" : "/parent/messages?threadId=" + safeId),
					false);
			case "questionbank.review.requested.v1" -> new ResolvedTemplate(
					"QUESTION_REVIEW_REQUESTED",
					"Question review requested",
					"A questionnaire item requires language or clinical review.",
					"NORMAL",
					"/admin/questionnaires",
					false);
			default -> null;
		};
	}

	public boolean isMandatory(String notificationType) {
		return MANDATORY_TYPES.contains(notificationType);
	}
}
