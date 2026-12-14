package in.neurodetect.identity.access;

import static in.neurodetect.identity.access.IdentityModels.*;

import java.sql.Date;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalDate;
import java.time.Period;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.EmptyResultDataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import in.neurodetect.identity.security.KeycloakAdminClient;

@Service
public class IdentityAccessService {
	private final JdbcTemplate jdbc;
	private final KeycloakAdminClient keycloakAdminClient;
	@Autowired(required = false)
	private NotificationEventClient notificationClient;

	public IdentityAccessService(JdbcTemplate jdbc, KeycloakAdminClient keycloakAdminClient) {
		this.jdbc = jdbc;
		this.keycloakAdminClient = keycloakAdminClient;
	}

	@Transactional
	public Profile ensureProfile(Jwt jwt) {
		String role = applicationRole(jwt);
		UUID id = findProfileId(jwt.getSubject());
		Instant now = Instant.now();
		Timestamp tsNow = Timestamp.from(now);
		if (id == null) {
			id = UUID.randomUUID();
			String verification = role.equals("DOCTOR") ? "PENDING" : "NOT_APPLICABLE";
			jdbc.update("insert into application_profiles (id,keycloak_subject,email,display_name,phone_number,preferred_language,account_type,doctor_verification_status,created_at,updated_at) values (?,?,?,?,?,?,?,?,?,?)",
					id, jwt.getSubject(), jwt.getClaimAsString("email"), displayName(jwt), null, "en", role, verification, tsNow, tsNow);
			audit(jwt.getSubject(), "PROFILE_CREATED", "PROFILE", id.toString(), "SUCCESS");
		} else {
			jdbc.update("update application_profiles set email=?, display_name=?, updated_at=? where id=?",
					jwt.getClaimAsString("email"), displayName(jwt), tsNow, id);
		}
		return profile(jwt.getSubject());
	}

	public Profile profile(String subject) {
		try {
			return jdbc.queryForObject("select * from application_profiles where keycloak_subject=?", this::profileRow, subject);
		} catch (EmptyResultDataAccessException ex) {
			throw new AccessDeniedException("Application profile has not been initialized");
		}
	}

	@Transactional
	public Profile updateProfile(Jwt jwt, UpdateProfile request) {
		Profile actor = profile(jwt.getSubject());
		Instant now = Instant.now();
		jdbc.update("update application_profiles set display_name=?, phone_number=?, preferred_language=?, updated_at=? where id=?",
				request.displayName(), request.phoneNumber(), request.preferredLanguage(), Timestamp.from(now), actor.id());
		audit(jwt.getSubject(), "PROFILE_UPDATED", "PROFILE", actor.id().toString(), "SUCCESS");
		return profile(jwt.getSubject());
	}

	// ==================== PARENT PORTAL METHODS ====================

	@Transactional
	public Child createChild(Jwt jwt, CreateChild request) {
		Profile actor = requireRoleProfile(jwt, "PARENT");
		UUID childId = UUID.randomUUID();
		Instant now = Instant.now();
		Timestamp tsNow = Timestamp.from(now);
		String state = normalizeBlank(request.state());
		String district = normalizeBlank(request.district());
		jdbc.update("insert into child_profiles (id,display_name,birth_date,state,district,created_at,updated_at) values (?,?,?,?,?,?,?)",
				childId, request.displayName(), request.birthDate() == null ? null : Date.valueOf(request.birthDate()),
				state, district, tsNow, tsNow);
		jdbc.update("insert into caregiver_child_relationships (caregiver_profile_id,child_profile_id,relationship_type,created_at) values (?,?,?,?)",
				actor.id(), childId, request.relationshipType(), tsNow);
		audit(jwt.getSubject(), "CHILD_CREATED", "CHILD", childId.toString(), "SUCCESS");
		return new Child(childId, request.displayName(), request.birthDate(), request.relationshipType(), state, district);
	}

	public List<Child> children(Jwt jwt) {
		Profile actor = requireRoleProfile(jwt, "PARENT");
		return jdbc.query("select c.id,c.display_name,c.birth_date,r.relationship_type,c.state,c.district from child_profiles c join caregiver_child_relationships r on r.child_profile_id=c.id where r.caregiver_profile_id=? and r.active=true and c.active=true order by c.created_at",
				(rs, n) -> new Child(rs.getObject("id", UUID.class), rs.getString("display_name"),
						rs.getObject("birth_date", java.time.LocalDate.class), rs.getString("relationship_type"),
						rs.getString("state"), rs.getString("district")), actor.id());
	}

	public ChildDetail childDetail(Jwt jwt, UUID childId) {
		Profile actor = requireRoleProfile(jwt, "PARENT");
		try {
			return jdbc.queryForObject("""
					select c.id, c.display_name, c.birth_date, r.relationship_type, c.state, c.district,
					       exists(select 1 from consent_records cr where cr.child_profile_id = c.id and cr.revoked_at is null) as has_consent,
					       (select cr.granted_at from consent_records cr where cr.child_profile_id = c.id and cr.revoked_at is null order by cr.granted_at desc limit 1) as consent_granted_at,
					       (select count(*) from child_assessments ca where ca.child_profile_id = c.id) as assessment_count
					from child_profiles c
					join caregiver_child_relationships r on r.child_profile_id = c.id
					where c.id = ? and r.caregiver_profile_id = ? and c.active = true and r.active = true
					""",
					(rs, n) -> new ChildDetail(
							rs.getObject("id", UUID.class),
							rs.getString("display_name"),
							rs.getObject("birth_date", java.time.LocalDate.class),
							rs.getString("relationship_type"),
							rs.getString("state"),
							rs.getString("district"),
							rs.getBoolean("has_consent"),
							toInstant(rs.getTimestamp("consent_granted_at")),
							rs.getInt("assessment_count")),
					childId, actor.id());
		} catch (EmptyResultDataAccessException ex) {
			throw new AccessDeniedException("Child profile not found or unauthorized");
		}
	}

	@Transactional
	public ChildDetail updateChild(Jwt jwt, UUID childId, UpdateChild request) {
		Profile actor = requireRoleProfile(jwt, "PARENT");
		requireCaregiverAccess(actor.id(), childId);
		Instant now = Instant.now();
		Timestamp tsNow = Timestamp.from(now);
		String state = normalizeBlank(request.state());
		String district = normalizeBlank(request.district());
		jdbc.update("update child_profiles set display_name=?, birth_date=?, state=?, district=?, updated_at=? where id=?",
				request.displayName(), request.birthDate() == null ? null : Date.valueOf(request.birthDate()),
				state, district, tsNow, childId);
		jdbc.update("update caregiver_child_relationships set relationship_type=? where caregiver_profile_id=? and child_profile_id=?",
				request.relationshipType(), actor.id(), childId);
		audit(jwt.getSubject(), "CHILD_UPDATED", "CHILD", childId.toString(), "SUCCESS");
		return childDetail(jwt, childId);
	}

	@Transactional
	public void deleteChild(Jwt jwt, UUID childId) {
		Profile actor = requireRoleProfile(jwt, "PARENT");
		requireCaregiverAccess(actor.id(), childId);

		// 1. Revoke active consent records
		jdbc.update("update consent_records set revoked_at = now() where child_profile_id = ? and revoked_at is null", childId);

		// 2. Revoke case access grants
		jdbc.update("update case_access_grants set revoked_at = now() where child_profile_id = ? and revoked_at is null", childId);

		// 3. Mark caregiver-child relationship inactive
		jdbc.update("update caregiver_child_relationships set active = false where caregiver_profile_id = ? and child_profile_id = ?",
				actor.id(), childId);

		// 4. Mark child profile inactive
		jdbc.update("update child_profiles set active = false, updated_at = now() where id = ?", childId);

		// 5. Clean up associated child assessments
		jdbc.update("delete from child_assessments where child_profile_id = ? and caregiver_profile_id = ?",
				childId, actor.id());

		audit(jwt.getSubject(), "CHILD_REMOVED", "CHILD", childId.toString(), "SUCCESS");
	}

	public ChildAccess childAccess(Jwt jwt, UUID childId) {
		Profile actor = profile(jwt.getSubject());
		if (actor.accountType().equals("PARENT")) {
			boolean allowed = Boolean.TRUE.equals(jdbc.queryForObject("select exists(select 1 from caregiver_child_relationships where caregiver_profile_id=? and child_profile_id=? and active=true)", Boolean.class, actor.id(), childId));
			return new ChildAccess(childId, allowed, allowed ? "OWNER" : null, allowed ? "AUTHORIZED_CAREGIVER" : "NOT_A_CAREGIVER");
		}
		if (actor.accountType().equals("DOCTOR") && actor.doctorVerificationStatus().equals("APPROVED")) {
			boolean allowed = Boolean.TRUE.equals(jdbc.queryForObject("""
					select exists(
					    select 1 from case_access_grants g
					    where g.doctor_profile_id=? and g.child_profile_id=? and g.revoked_at is null
					      and (g.expires_at is null or g.expires_at>now())
					      and exists(
					          select 1 from consent_records c
					          where c.child_profile_id=g.child_profile_id and (c.doctor_profile_id is null or c.doctor_profile_id=g.doctor_profile_id)
					            and c.revoked_at is null
					      )
					)
					""", Boolean.class, actor.id(), childId));
			return new ChildAccess(childId, allowed, allowed ? "ASSIGNED_CASE" : null, allowed ? "GRANT_AND_CONSENT_ACTIVE" : "NO_ACTIVE_GRANT_AND_CONSENT");
		}
		return new ChildAccess(childId, false, null, "CLINICAL_DATA_NOT_GRANTED");
	}

	public ConsentVersionView activeConsentVersion() {
		try {
			return jdbc.queryForObject("select id, code, version, title, content, effective_at from consent_versions where retired_at is null order by effective_at desc limit 1",
					(rs, n) -> new ConsentVersionView(
							rs.getObject("id", UUID.class),
							rs.getString("code"),
							rs.getInt("version"),
							rs.getString("title"),
							rs.getString("content"),
							toInstant(rs.getTimestamp("effective_at"))));
		} catch (EmptyResultDataAccessException ex) {
			throw new IllegalStateException("No active consent version is configured");
		}
	}

	public ConsentStatusView childConsent(Jwt jwt, UUID childId) {
		Profile actor = requireRoleProfile(jwt, "PARENT");
		requireCaregiverAccess(actor.id(), childId);
		try {
			return jdbc.queryForObject("""
					select cr.id as consent_id, cr.child_profile_id, cr.consent_version_id,
					       cv.code as consent_code, cv.version as consent_version,
					       cr.granted_at, cr.revoked_at
					from consent_records cr
					join consent_versions cv on cv.id = cr.consent_version_id
					where cr.child_profile_id = ? and cr.revoked_at is null
					order by cr.granted_at desc limit 1
					""",
					(rs, n) -> new ConsentStatusView(
							childId,
							true,
							rs.getObject("consent_id", UUID.class),
							rs.getObject("consent_version_id", UUID.class),
							rs.getString("consent_code"),
							rs.getInt("consent_version"),
							toInstant(rs.getTimestamp("granted_at")),
							toInstant(rs.getTimestamp("revoked_at"))),
					childId);
		} catch (EmptyResultDataAccessException ex) {
			return new ConsentStatusView(childId, false, null, null, null, null, null, null);
		}
	}

	@Transactional
	public UUID recordConsent(Jwt jwt, Consent consent) {
		Profile parent = requireRoleProfile(jwt, "PARENT");
		requireCaregiverAccess(parent.id(), consent.childId());
		UUID id = UUID.randomUUID();
		jdbc.update("insert into consent_records (id,child_profile_id,caregiver_profile_id,consent_version_id,doctor_profile_id,granted_at) values (?,?,?,?,?,now())",
				id, consent.childId(), parent.id(), consent.consentVersionId(), consent.doctorProfileId());
		audit(jwt.getSubject(), "CONSENT_RECORDED", "CHILD", consent.childId().toString(), "SUCCESS");
		return id;
	}

	@Transactional
	public void withdrawConsent(Jwt jwt, UUID childId) {
		Profile parent = requireRoleProfile(jwt, "PARENT");
		requireCaregiverAccess(parent.id(), childId);
		int count = jdbc.update("update consent_records set revoked_at = now() where child_profile_id = ? and revoked_at is null", childId);
		audit(jwt.getSubject(), "CONSENT_WITHDRAWN", "CHILD", childId.toString(), count > 0 ? "SUCCESS" : "NO_ACTIVE_CONSENT");
	}

	@Transactional
	public ChildAssessmentItem startChildAssessment(Jwt jwt, UUID childId, StartChildAssessmentCommand command) {
		Profile parent = requireRoleProfile(jwt, "PARENT");
		requireCaregiverAccess(parent.id(), childId);

		Boolean hasConsent = jdbc.queryForObject(
				"select exists(select 1 from consent_records where child_profile_id = ? and revoked_at is null)",
				Boolean.class, childId);
		if (!Boolean.TRUE.equals(hasConsent)) {
			audit(jwt.getSubject(), "ASSESSMENT_START_REJECTED_NO_CONSENT", "CHILD", childId.toString(), "BLOCKED");
			throw new ConsentRequiredException("Active caregiver consent is required before assessment data can be collected.");
		}

		UUID assessmentId = command.assessmentId() == null ? UUID.randomUUID() : command.assessmentId();
		UUID conversationId = command.conversationId() == null ? UUID.randomUUID() : command.conversationId();
		if (command.assessmentId() != null || command.conversationId() != null) {
			Integer conflictingLinks = jdbc.queryForObject("""
					select count(*) from child_assessments
					where (id = ? or assessment_id = ? or conversation_id = ?)
					  and (child_profile_id <> ? or caregiver_profile_id <> ?)
					""", Integer.class, assessmentId, assessmentId, conversationId, childId, parent.id());
			if (conflictingLinks != null && conflictingLinks > 0) {
				throw new IllegalArgumentException("Assessment link already exists for another child or caregiver.");
			}
			List<ChildAssessmentItem> existing = jdbc.query("""
					select ca.id, ca.child_profile_id, cp.display_name as child_name,
					       ca.conversation_id, ca.assessment_id, ca.status, ca.started_at, ca.completed_at
					from child_assessments ca
					join child_profiles cp on cp.id = ca.child_profile_id
					where (ca.id = ? or ca.assessment_id = ? or ca.conversation_id = ?)
					  and ca.child_profile_id = ? and ca.caregiver_profile_id = ?
					""",
					(rs, n) -> new ChildAssessmentItem(
							rs.getObject("id", UUID.class),
							rs.getObject("child_profile_id", UUID.class),
							rs.getString("child_name"),
							rs.getObject("conversation_id", UUID.class),
							rs.getObject("assessment_id", UUID.class),
							rs.getString("status"),
							toInstant(rs.getTimestamp("started_at")),
							toInstant(rs.getTimestamp("completed_at"))),
					assessmentId, assessmentId, conversationId, childId, parent.id());
			if (!existing.isEmpty()) {
				return existing.getFirst();
			}
		}
		Instant now = Instant.now();
		Timestamp tsNow = Timestamp.from(now);

		jdbc.update("""
				insert into child_assessments (id, child_profile_id, caregiver_profile_id, conversation_id, assessment_id, status, started_at, updated_at)
				values (?, ?, ?, ?, ?, 'ACTIVE', ?, ?)
				""",
				assessmentId, childId, parent.id(), conversationId, assessmentId, tsNow, tsNow);

		String childName = jdbc.queryForObject("select display_name from child_profiles where id = ?", String.class, childId);
		audit(jwt.getSubject(), "ASSESSMENT_STARTED", "ASSESSMENT", assessmentId.toString(), "SUCCESS");

		return new ChildAssessmentItem(assessmentId, childId, childName, conversationId, assessmentId, "ACTIVE", now, null);
	}

	public List<ChildAssessmentItem> parentAssessments(Jwt jwt) {
		Profile parent = requireRoleProfile(jwt, "PARENT");
		return jdbc.query("""
				select ca.id, ca.child_profile_id, cp.display_name as child_name,
				       ca.conversation_id, ca.assessment_id, ca.status, ca.started_at, ca.completed_at
				from child_assessments ca
				join child_profiles cp on cp.id = ca.child_profile_id
				where ca.caregiver_profile_id = ? and cp.active = true
				order by ca.started_at desc
				""",
				(rs, n) -> new ChildAssessmentItem(
						rs.getObject("id", UUID.class),
						rs.getObject("child_profile_id", UUID.class),
						rs.getString("child_name"),
						rs.getObject("conversation_id", UUID.class),
						rs.getObject("assessment_id", UUID.class),
						rs.getString("status"),
						toInstant(rs.getTimestamp("started_at")),
						toInstant(rs.getTimestamp("completed_at"))),
				parent.id());
	}

	@Transactional
	public void recordAssessmentSubmission(UUID assessmentId, UUID caseId, String caseReference) {
		int updated = jdbc.update("""
				update child_assessments
				set case_id = ?, case_reference = ?, status = 'COMPLETED',
				    completed_at = coalesce(completed_at, now()), updated_at = now()
				where assessment_id = ? and (case_id is null or case_id = ?)
				""", caseId, caseReference, assessmentId, caseId);
		if (updated != 1) {
			throw new IllegalArgumentException(
					"No matching assessment link exists, or it is already linked to a different case.");
		}
	}

	public List<ChildAssessmentItem> childAssessments(Jwt jwt, UUID childId) {
		Profile parent = requireRoleProfile(jwt, "PARENT");
		requireCaregiverAccess(parent.id(), childId);
		return jdbc.query("""
				select ca.id, ca.child_profile_id, cp.display_name as child_name,
				       ca.conversation_id, ca.assessment_id, ca.status, ca.started_at, ca.completed_at
				from child_assessments ca
				join child_profiles cp on cp.id = ca.child_profile_id
				where ca.child_profile_id = ? and ca.caregiver_profile_id = ? and cp.active = true
				order by ca.started_at desc
				""",
				(rs, n) -> new ChildAssessmentItem(
						rs.getObject("id", UUID.class),
						rs.getObject("child_profile_id", UUID.class),
						rs.getString("child_name"),
						rs.getObject("conversation_id", UUID.class),
						rs.getObject("assessment_id", UUID.class),
						rs.getString("status"),
						toInstant(rs.getTimestamp("started_at")),
						toInstant(rs.getTimestamp("completed_at"))),
				childId, parent.id());
	}

	public void deleteAssessment(Jwt jwt, UUID assessmentId) {
		Profile parent = requireRoleProfile(jwt, "PARENT");
		int deleted = jdbc.update(
				"delete from child_assessments where (id = ? or conversation_id = ?) and caregiver_profile_id = ?",
				assessmentId, assessmentId, parent.id());
		if (deleted > 0) {
			audit(jwt.getSubject(), "ASSESSMENT_DELETED", "ASSESSMENT", assessmentId.toString(), "SUCCESS");
		}
	}

	public ParentDashboardStats dashboardStats(Jwt jwt) {
		Profile parent = requireRoleProfile(jwt, "PARENT");
		int childrenCount = jdbc.queryForObject(
				"select count(*) from caregiver_child_relationships r join child_profiles c on c.id = r.child_profile_id where r.caregiver_profile_id = ? and r.active = true and c.active = true",
				Integer.class, parent.id());
		int activeCount = jdbc.queryForObject(
				"select count(*) from child_assessments ca join child_profiles cp on cp.id = ca.child_profile_id where ca.caregiver_profile_id = ? and ca.status = 'ACTIVE' and cp.active = true",
				Integer.class, parent.id());
		int completedCount = jdbc.queryForObject(
				"select count(*) from child_assessments ca join child_profiles cp on cp.id = ca.child_profile_id where ca.caregiver_profile_id = ? and ca.status = 'COMPLETED' and cp.active = true",
				Integer.class, parent.id());
		List<ChildAssessmentItem> recent = jdbc.query("""
				select ca.id, ca.child_profile_id, cp.display_name as child_name,
				       ca.conversation_id, ca.assessment_id, ca.status, ca.started_at, ca.completed_at
				from child_assessments ca
				join child_profiles cp on cp.id = ca.child_profile_id
				where ca.caregiver_profile_id = ? and cp.active = true
				order by ca.started_at desc limit 5
				""",
				(rs, n) -> new ChildAssessmentItem(
						rs.getObject("id", UUID.class),
						rs.getObject("child_profile_id", UUID.class),
						rs.getString("child_name"),
						rs.getObject("conversation_id", UUID.class),
						rs.getObject("assessment_id", UUID.class),
						rs.getString("status"),
						toInstant(rs.getTimestamp("started_at")),
						toInstant(rs.getTimestamp("completed_at"))),
				parent.id());

		return new ParentDashboardStats(parent.displayName(), childrenCount, activeCount, completedCount, recent);
	}

	// ==================== DOCTOR PORTAL METHODS ====================

	public Profile doctorProfile(Jwt jwt) {
		return requireRoleProfile(jwt, "DOCTOR");
	}

	@Transactional
	public Profile submitDoctorOnboarding(Jwt jwt, DoctorOnboardingRequest request) {
		Profile doc = requireRoleProfile(jwt, "DOCTOR");
		if ("SUSPENDED".equals(doc.doctorVerificationStatus())) {
			throw new AccessDeniedException("Doctor account is suspended. Re-application is not permitted.");
		}
		Instant now = Instant.now();
		Timestamp tsNow = Timestamp.from(now);

		// Keep in PENDING state; submitting onboarding never auto-assigns approved state
		jdbc.update("""
				update application_profiles set
				    display_name = ?,
				    phone_number = ?,
				    medical_registration_number = ?,
				    specialty = ?,
				    hospital_affiliation = ?,
				    doctor_verification_status = 'PENDING',
				    verification_submitted_at = ?,
				    updated_at = ?
				where id = ? and account_type = 'DOCTOR'
				""",
				request.displayName(), request.phoneNumber(), request.medicalRegistrationNumber(),
				request.specialty(), request.hospitalAffiliation(), tsNow, tsNow, doc.id());

		audit(jwt.getSubject(), "DOCTOR_ONBOARDING_SUBMITTED", "PROFILE", doc.id().toString(), "PENDING");
		return profile(jwt.getSubject());
	}

	@Transactional
	public Profile updateDoctorProfile(Jwt jwt, DoctorProfileUpdateRequest request) {
		Profile doc = requireRoleProfile(jwt, "DOCTOR");
		Instant now = Instant.now();
		Timestamp tsNow = Timestamp.from(now);

		// If verified credentials change, require re-verification
		boolean credentialsChanged = (request.medicalRegistrationNumber() != null && !request.medicalRegistrationNumber().equals(doc.medicalRegistrationNumber()))
				|| (request.specialty() != null && !request.specialty().equals(doc.specialty()));

		String newStatus = doc.doctorVerificationStatus();
		if (credentialsChanged && "APPROVED".equals(doc.doctorVerificationStatus())) {
			newStatus = "PENDING";
			audit(jwt.getSubject(), "DOCTOR_CREDENTIALS_CHANGED_REVERIFICATION_REQUIRED", "PROFILE", doc.id().toString(), "PENDING");
		}

		jdbc.update("""
				update application_profiles set
				    display_name = ?,
				    phone_number = ?,
				    preferred_language = ?,
				    medical_registration_number = coalesce(?, medical_registration_number),
				    specialty = coalesce(?, specialty),
				    hospital_affiliation = coalesce(?, hospital_affiliation),
				    doctor_verification_status = ?,
				    verification_submitted_at = case when ? = 'PENDING' then ? else verification_submitted_at end,
				    updated_at = ?
				where id = ? and account_type = 'DOCTOR'
				""",
				request.displayName(), request.phoneNumber(), request.preferredLanguage(),
				request.medicalRegistrationNumber(), request.specialty(), request.hospitalAffiliation(),
				newStatus, newStatus, tsNow, tsNow, doc.id());

		audit(jwt.getSubject(), "DOCTOR_PROFILE_UPDATED", "PROFILE", doc.id().toString(), "SUCCESS");
		return profile(jwt.getSubject());
	}

	public DoctorDashboardStats doctorDashboardStats(Jwt jwt) {
		Profile doc = requireRoleProfile(jwt, "DOCTOR");
		if (!"APPROVED".equals(doc.doctorVerificationStatus()) || !doc.active()) {
			return new DoctorDashboardStats(doc.displayName(), doc.doctorVerificationStatus(), doc.active(), 0, 0, List.of());
		}

		int totalAssigned = jdbc.queryForObject("""
				select count(distinct g.id)
				from case_access_grants g
				where g.doctor_profile_id = ?
				  and g.revoked_at is null
				  and (g.expires_at is null or g.expires_at > now())
				  and exists(select 1 from consent_records cr where cr.child_profile_id = g.child_profile_id and cr.revoked_at is null)
				""", Integer.class, doc.id());

		int awaitingReview = jdbc.queryForObject("""
				select count(distinct g.id)
				from case_access_grants g
				where g.doctor_profile_id = ?
				  and g.revoked_at is null
				  and (g.expires_at is null or g.expires_at > now())
				  and g.review_status = 'AWAITING_REVIEW'
				  and exists(select 1 from consent_records cr where cr.child_profile_id = g.child_profile_id and cr.revoked_at is null)
				""", Integer.class, doc.id());

		List<DoctorCaseSummary> recent = doctorAssignedCases(jwt, null, null, 0, 5);

		return new DoctorDashboardStats(doc.displayName(), doc.doctorVerificationStatus(), doc.active(), totalAssigned, awaitingReview, recent);
	}

	public List<DoctorCaseSummary> doctorAssignedCases(Jwt jwt, String search, String status, int page, int size) {
		Profile doc = requireVerifiedDoctor(jwt);
		int limit = Math.max(1, Math.min(size, 100));
		int offset = Math.max(0, page) * limit;

		StringBuilder sql = new StringBuilder("""
				select g.id as grant_id, g.child_profile_id, ca.case_id as clinical_case_id,
				       ca.assessment_id, ca.case_reference, cp.display_name as child_name, cp.birth_date,
				       coalesce(ca.status, 'PENDING_ASSESSMENT') as assessment_status,
				       g.review_status, g.permission, g.granted_at,
				       exists(select 1 from consent_records cr where cr.child_profile_id = g.child_profile_id and cr.revoked_at is null) as consent_active
				from case_access_grants g
				join child_profiles cp on cp.id = g.child_profile_id
				left join lateral (
				    select case_id, assessment_id, case_reference, status
				    from child_assessments
				    where child_profile_id = g.child_profile_id and case_id is not null
				    order by completed_at desc nulls last, started_at desc
				    limit 1
				) ca on true
				where g.doctor_profile_id = ?
				  and g.revoked_at is null
				  and (g.expires_at is null or g.expires_at > now())
				  and exists(select 1 from consent_records cr where cr.child_profile_id = g.child_profile_id and cr.revoked_at is null)
				""");

		List<Object> params = new ArrayList<>();
		params.add(doc.id());

		if (status != null && !status.isBlank() && !"ALL".equalsIgnoreCase(status)) {
			sql.append(" and g.review_status = ? ");
			params.add(status.trim());
		}
		if (search != null && !search.isBlank()) {
			sql.append(" and (lower(cast(g.id as text)) like ? or lower(cp.display_name) like ?) ");
			String term = "%" + search.toLowerCase().trim() + "%";
			params.add(term);
			params.add(term);
		}
		sql.append(" order by g.granted_at desc limit ? offset ? ");
		params.add(limit);
		params.add(offset);

		return jdbc.query(sql.toString(), (rs, n) -> {
			UUID grantId = rs.getObject("grant_id", UUID.class);
			UUID clinicalCaseId = rs.getObject("clinical_case_id", UUID.class);
			UUID childId = rs.getObject("child_profile_id", UUID.class);
			LocalDate birth = rs.getObject("birth_date", LocalDate.class);
			return new DoctorCaseSummary(
					grantId,
					childId,
					clinicalCaseId,
					rs.getObject("assessment_id", UUID.class),
					rs.getString("case_reference") != null
							? rs.getString("case_reference")
							: "CASE-" + grantId.toString().substring(0, 8).toUpperCase(),
					rs.getString("child_name"),
					formatAge(birth),
					rs.getString("assessment_status"),
					rs.getString("review_status"),
					rs.getString("permission"),
					toInstant(rs.getTimestamp("granted_at")),
					rs.getBoolean("consent_active"));
		}, params.toArray());
	}

	public DoctorCaseDetail doctorCaseDetail(Jwt jwt, UUID caseId) {
		Profile doc = requireVerifiedDoctor(jwt);

		try {
			DoctorCaseDetail detail = jdbc.queryForObject("""
					select g.id as case_id, g.child_profile_id, cp.display_name as child_name, cp.birth_date,
					       g.review_status, g.permission, g.granted_at, g.expires_at,
					       ca.case_id as clinical_case_id, ca.case_reference, ca.assessment_id, ca.conversation_id,
					       coalesce(ca.status, 'NOT_STARTED') as assessment_status,
					       ca.started_at, ca.completed_at,
					       exists(select 1 from consent_records cr where cr.child_profile_id = g.child_profile_id and cr.revoked_at is null) as consent_active,
					       (select cr.granted_at from consent_records cr where cr.child_profile_id = g.child_profile_id and cr.revoked_at is null order by cr.granted_at desc limit 1) as consent_granted_at
					from case_access_grants g
					join child_profiles cp on cp.id = g.child_profile_id
					left join lateral (
					    select case_id, case_reference, assessment_id, conversation_id, status, started_at, completed_at
					    from child_assessments
					    where child_profile_id = g.child_profile_id and case_id is not null
					    order by completed_at desc nulls last, started_at desc
					    limit 1
					) ca on true
					where g.id = ? and g.doctor_profile_id = ? and g.revoked_at is null
					""",
					(rs, n) -> {
						UUID cId = rs.getObject("case_id", UUID.class);
						UUID childId = rs.getObject("child_profile_id", UUID.class);
						LocalDate birth = rs.getObject("birth_date", LocalDate.class);
						boolean consentActive = rs.getBoolean("consent_active");
						Instant expiresAt = toInstant(rs.getTimestamp("expires_at"));

						DoctorAssessmentSummary summary = new DoctorAssessmentSummary(
								birth != null ? Period.between(birth, LocalDate.now()).getYears() * 12 + Period.between(birth, LocalDate.now()).getMonths() : null,
								"District recorded at screening intake",
								null,
								"Caregiver-reported observations available in assessment session.",
								toInstant(rs.getTimestamp("started_at")),
								toInstant(rs.getTimestamp("completed_at")));

						return new DoctorCaseDetail(
								cId,
								rs.getObject("clinical_case_id", UUID.class),
								rs.getString("case_reference") != null
										? rs.getString("case_reference")
										: "CASE-" + cId.toString().substring(0, 8).toUpperCase(),
								childId,
								rs.getString("child_name"),
								formatAge(birth),
								rs.getString("assessment_status"),
								rs.getString("review_status"),
								rs.getString("permission"),
								toInstant(rs.getTimestamp("granted_at")),
								expiresAt,
								consentActive,
								toInstant(rs.getTimestamp("consent_granted_at")),
								rs.getObject("conversation_id", UUID.class),
								rs.getObject("assessment_id", UUID.class),
								summary,
								List.of() /* Question history */
						);
					},
					caseId, doc.id());

			if (detail == null || !detail.consentActive()) {
				audit(jwt.getSubject(), "CASE_ACCESS_DENIED_CONSENT_WITHDRAWN", "CASE", caseId.toString(), "BLOCKED");
				throw new AccessDeniedException("Active caregiver consent is missing or withdrawn for this case");
			}

			if (detail.expiresAt() != null && detail.expiresAt().isBefore(Instant.now())) {
				audit(jwt.getSubject(), "CASE_ACCESS_DENIED_GRANT_EXPIRED", "CASE", caseId.toString(), "BLOCKED");
				throw new AccessDeniedException("Case assignment grant has expired");
			}

			audit(jwt.getSubject(), "CASE_ACCESSED", "CASE", caseId.toString(), "SUCCESS");
			return detail;
		} catch (EmptyResultDataAccessException ex) {
			audit(jwt.getSubject(), "CASE_ACCESS_DENIED_NOT_ASSIGNED", "CASE", caseId.toString(), "BLOCKED");
			throw new AccessDeniedException("Case not assigned to this doctor or access unauthorized");
		}
	}

	// ==================== ADMIN METHODS ====================

	@Transactional
	public void decideDoctor(Jwt jwt, DoctorDecision decision) {
		requireRoleProfile(jwt, "ADMIN");
		int changed = jdbc.update("update application_profiles set doctor_verification_status=?, verification_reviewed_at=now(), updated_at=now() where id=? and account_type='DOCTOR'",
				decision.approved() ? "APPROVED" : "REJECTED", decision.doctorProfileId());
		if (changed != 1) throw new IllegalArgumentException("Doctor profile not found");
		audit(jwt.getSubject(), "DOCTOR_VERIFICATION_DECIDED", "PROFILE", decision.doctorProfileId().toString(), decision.approved() ? "APPROVED" : "REJECTED");
	}

	@Transactional
	public void decideDoctorVerification(Jwt jwt, DoctorVerificationDecision decision) {
		requireRoleProfile(jwt, "ADMIN");
		int changed = jdbc.update("update application_profiles set doctor_verification_status=?, verification_reviewed_at=now(), verification_notes=?, updated_at=now() where id=? and account_type='DOCTOR'",
				decision.status(), decision.notes(), decision.doctorProfileId());
		if (changed != 1) throw new IllegalArgumentException("Doctor profile not found");
		audit(jwt.getSubject(), "DOCTOR_VERIFICATION_DECIDED", "PROFILE", decision.doctorProfileId().toString(), decision.status());

		String targetSubject = jdbc.queryForObject("select keycloak_subject from application_profiles where id = ?", String.class, decision.doctorProfileId());
		if ("APPROVED".equals(decision.status())) {
			boolean synced = keycloakAdminClient.syncUserRole(targetSubject, "DOCTOR", true);
			audit(jwt.getSubject(), "KEYCLOAK_ROLE_SYNC", "USER", targetSubject, synced ? "SUCCESS" : "DEFERRED");
		} else if ("SUSPENDED".equals(decision.status()) || "REJECTED".equals(decision.status())) {
			boolean removed = keycloakAdminClient.syncUserRole(targetSubject, "DOCTOR", false);
			audit(jwt.getSubject(), "KEYCLOAK_ROLE_REMOVED", "USER", targetSubject, removed ? "SUCCESS" : "DEFERRED");
		}
	}

	@Transactional
	public UUID grantAccess(Jwt jwt, AccessGrant grant) {
		Profile admin = requireRoleProfile(jwt, "ADMIN");
		if (!List.of("VIEW_CASE", "REVIEW_ASSESSMENT").contains(grant.permission())) throw new IllegalArgumentException("Unsupported permission");
		UUID id = UUID.randomUUID();
		jdbc.update("insert into case_access_grants (id,child_profile_id,doctor_profile_id,granted_by_profile_id,permission,granted_at,expires_at) values (?,?,?,?,?,now(),?)",
				id, grant.childId(), grant.doctorProfileId(), admin.id(), grant.permission(), grant.expiresAt() == null ? null : Timestamp.from(grant.expiresAt()));
		audit(jwt.getSubject(), "CASE_ACCESS_GRANTED", "CHILD", grant.childId().toString(), "SUCCESS");
		return id;
	}

	@Transactional
	public AdminDashboardStats adminDashboardStats(Jwt jwt) {
		requireRoleProfile(jwt, "ADMIN");

		Long parentCount = jdbc.queryForObject("select count(*) from application_profiles where account_type = 'PARENT'", Long.class);
		Long pendingDoctorCount = jdbc.queryForObject("select count(*) from application_profiles where account_type = 'DOCTOR' and doctor_verification_status = 'PENDING'", Long.class);
		Long activeVerifiedDoctors = jdbc.queryForObject("select count(*) from application_profiles where account_type = 'DOCTOR' and doctor_verification_status = 'APPROVED' and active = true", Long.class);

		Map<String, Long> assessmentsByStatus = new HashMap<>();
		jdbc.query("select status, count(*) as cnt from child_assessments group by status", rs -> {
			assessmentsByStatus.put(rs.getString("status"), rs.getLong("cnt"));
		});

		List<String> warnings = new ArrayList<>();
		if (pendingDoctorCount != null && pendingDoctorCount > 0) {
			warnings.add(pendingDoctorCount + " doctor application(s) awaiting verification review.");
		}
		Long suspendedCount = jdbc.queryForObject("select count(*) from application_profiles where active = false or doctor_verification_status = 'SUSPENDED'", Long.class);
		if (suspendedCount != null && suspendedCount > 0) {
			warnings.add(suspendedCount + " account(s) currently suspended or deactivated.");
		}
		Long unassignedCount = jdbc.queryForObject(
				"select count(distinct ca.id) from child_assessments ca where ca.status in ('COMPLETED', 'ACTIVE') and not exists (select 1 from case_access_grants cag where cag.child_profile_id = ca.child_profile_id and cag.revoked_at is null and (cag.expires_at is null or cag.expires_at > now()))",
				Long.class);
		if (unassignedCount != null && unassignedCount > 0) {
			warnings.add(unassignedCount + " child assessment(s) unassigned to any active reviewing doctor.");
		}

		List<AdminAuditEventSummary> recentActions = jdbc.query(
				"select id, occurred_at, actor_subject, event_type, target_type, target_id, outcome, coalesce(details::text, '{}') as details_text from security_audit_events order by occurred_at desc limit 10",
				(rs, n) -> new AdminAuditEventSummary(
						rs.getObject("id", UUID.class),
						toInstant(rs.getTimestamp("occurred_at")),
						rs.getString("actor_subject"),
						rs.getString("event_type"),
						rs.getString("target_type"),
						rs.getString("target_id"),
						rs.getString("outcome"),
						rs.getString("details_text")
				)
		);

		return new AdminDashboardStats(
				parentCount == null ? 0 : parentCount,
				pendingDoctorCount == null ? 0 : pendingDoctorCount,
				activeVerifiedDoctors == null ? 0 : activeVerifiedDoctors,
				assessmentsByStatus,
				warnings,
				recentActions
		);
	}

	@Transactional
	public PagedResult<AdminUserSummary> adminGetUsers(Jwt jwt, String search, String role, String status, int page, int size) {
		requireRoleProfile(jwt, "ADMIN");
		int limit = Math.max(1, Math.min(size, 100));
		int offset = Math.max(0, page) * limit;

		StringBuilder where = new StringBuilder(" where 1=1 ");
		List<Object> params = new ArrayList<>();

		if (search != null && !search.isBlank()) {
			where.append(" and (lower(display_name) like ? or lower(email) like ? or lower(keycloak_subject) like ?) ");
			String term = "%" + search.toLowerCase().trim() + "%";
			params.add(term);
			params.add(term);
			params.add(term);
		}
		if (role != null && !role.isBlank() && !"ALL".equalsIgnoreCase(role)) {
			where.append(" and account_type = ? ");
			params.add(role.toUpperCase().trim());
		}
		if (status != null && !status.isBlank() && !"ALL".equalsIgnoreCase(status)) {
			if ("ACTIVE".equalsIgnoreCase(status)) {
				where.append(" and active = true and doctor_verification_status != 'SUSPENDED' ");
			} else if ("SUSPENDED".equalsIgnoreCase(status)) {
				where.append(" and (active = false or doctor_verification_status = 'SUSPENDED') ");
			}
		}

		Long total = jdbc.queryForObject("select count(*) from application_profiles " + where, Long.class, params.toArray());
		long totalElements = total == null ? 0 : total;
		int totalPages = (int) Math.ceil((double) totalElements / limit);

		String querySql = "select id, keycloak_subject, email, display_name, account_type, doctor_verification_status, active, created_at from application_profiles "
				+ where + " order by created_at desc limit ? offset ?";
		List<Object> queryParams = new ArrayList<>(params);
		queryParams.add(limit);
		queryParams.add(offset);

		List<AdminUserSummary> items = jdbc.query(querySql, (rs, n) -> new AdminUserSummary(
				rs.getObject("id", UUID.class),
				rs.getString("keycloak_subject"),
				rs.getString("email"),
				rs.getString("display_name"),
				rs.getString("account_type"),
				rs.getString("doctor_verification_status"),
				rs.getBoolean("active"),
				toInstant(rs.getTimestamp("created_at"))
		), queryParams.toArray());

		return new PagedResult<>(items, page, limit, totalElements, totalPages);
	}

	@Transactional(readOnly = true)
	public PagedResult<AdminPatientSummary> adminGetPatients(Jwt jwt, String search, String status, int page, int size) {
		requireRoleProfile(jwt, "ADMIN");
		int limit = Math.max(1, Math.min(size, 100));
		int currentPage = Math.max(0, page);
		int offset = currentPage * limit;
		StringBuilder where = new StringBuilder(" where c.active = true ");
		List<Object> params = new ArrayList<>();

		if (search != null && !search.isBlank()) {
			where.append("""
					 and (lower(c.display_name) like ? or lower(coalesce(ca.case_reference, '')) like ?
					      or lower(coalesce(d.display_name, '')) like ? or lower(coalesce(ca.assessment_id::text, '')) like ?)
					""");
			String term = "%" + search.toLowerCase().trim() + "%";
			params.add(term);
			params.add(term);
			params.add(term);
			params.add(term);
		}
		if (status != null && !status.isBlank() && !"ALL".equalsIgnoreCase(status)) {
			where.append(" and upper(coalesce(ca.status, 'NO_ASSESSMENT')) = ? ");
			params.add(status.trim().toUpperCase());
		}

		String fromSql = """
				from child_profiles c
				join caregiver_child_relationships r on r.child_profile_id = c.id and r.active = true
				left join lateral (
				    select assessment_id, status, case_id, case_reference
				    from child_assessments
				    where child_profile_id = c.id
				    order by started_at desc
				    limit 1
				) ca on true
				left join lateral (
				    select ap.display_name
				    from case_access_grants cag
				    join application_profiles ap on ap.id = cag.doctor_profile_id
				    where cag.child_profile_id = c.id and cag.revoked_at is null
				      and (cag.expires_at is null or cag.expires_at > now())
				    order by cag.granted_at desc
				    limit 1
				) d on true
				""" + where;

		Long total = jdbc.queryForObject("select count(distinct c.id) " + fromSql, Long.class, params.toArray());
		long totalElements = total == null ? 0 : total;
		int totalPages = (int) Math.ceil((double) totalElements / limit);
		List<Object> queryParams = new ArrayList<>(params);
		queryParams.add(limit);
		queryParams.add(offset);
		List<AdminPatientSummary> items = jdbc.query("""
				select c.id as child_id, c.display_name, c.birth_date, r.relationship_type,
				       ca.assessment_id, coalesce(ca.status, 'NO_ASSESSMENT') as assessment_status,
				       c.created_at as registered_at, ca.case_id, ca.case_reference,
				       d.display_name as assigned_doctor_name
				""" + fromSql + " order by c.created_at desc limit ? offset ?",
				(rs, n) -> new AdminPatientSummary(
						rs.getObject("child_id", UUID.class),
						rs.getString("display_name"),
						rs.getObject("birth_date", LocalDate.class),
						rs.getString("relationship_type"),
						rs.getObject("assessment_id", UUID.class),
						rs.getString("assessment_status"),
						toInstant(rs.getTimestamp("registered_at")),
						rs.getObject("case_id", UUID.class),
						rs.getString("case_reference"),
						rs.getString("assigned_doctor_name")),
				queryParams.toArray());

		return new PagedResult<>(items, currentPage, limit, totalElements, totalPages);
	}

	@Transactional
	public AdminUserDetail adminGetUserDetail(Jwt jwt, UUID userId) {
		requireRoleProfile(jwt, "ADMIN");
		try {
			return jdbc.queryForObject(
					"select id, keycloak_subject, email, display_name, phone_number, preferred_language, account_type, doctor_verification_status, medical_registration_number, specialty, hospital_affiliation, active, created_at, updated_at from application_profiles where id = ?",
					(rs, n) -> {
						String sub = rs.getString("keycloak_subject");
						List<AdminAuditEventSummary> history = jdbc.query(
								"select id, occurred_at, actor_subject, event_type, target_type, target_id, outcome, coalesce(details::text, '{}') as details_text from security_audit_events where target_id = ? or actor_subject = ? order by occurred_at desc limit 20",
								(ars, an) -> new AdminAuditEventSummary(
										ars.getObject("id", UUID.class),
										toInstant(ars.getTimestamp("occurred_at")),
										ars.getString("actor_subject"),
										ars.getString("event_type"),
										ars.getString("target_type"),
										ars.getString("target_id"),
										ars.getString("outcome"),
										ars.getString("details_text")
								),
								userId.toString(), sub);

						return new AdminUserDetail(
								rs.getObject("id", UUID.class),
								sub,
								rs.getString("email"),
								rs.getString("display_name"),
								rs.getString("phone_number"),
								rs.getString("preferred_language"),
								rs.getString("account_type"),
								rs.getString("doctor_verification_status"),
								rs.getString("medical_registration_number"),
								rs.getString("specialty"),
								rs.getString("hospital_affiliation"),
								rs.getBoolean("active"),
								toInstant(rs.getTimestamp("created_at")),
								toInstant(rs.getTimestamp("updated_at")),
								history
						);
					},
					userId);
		} catch (EmptyResultDataAccessException ex) {
			throw new IllegalArgumentException("User not found: " + userId);
		}
	}

	@Transactional
	public void adminUpdateUserStatus(Jwt jwt, UUID userId, AdminUserStatusUpdateRequest request) {
		requireRoleProfile(jwt, "ADMIN");
		Profile target;
		try {
			target = jdbc.queryForObject("select * from application_profiles where id = ?", this::profileRow, userId);
		} catch (EmptyResultDataAccessException ex) {
			throw new IllegalArgumentException("User not found: " + userId);
		}

		if (target.subject().equals(jwt.getSubject()) && !request.active()) {
			throw new IllegalArgumentException("Administrators cannot deactivate their own active administrative account.");
		}

		String doctorStatus = target.doctorVerificationStatus();
		if ("DOCTOR".equals(target.accountType())) {
			if (!request.active() && "APPROVED".equals(doctorStatus)) {
				doctorStatus = "SUSPENDED";
			} else if (request.active() && "SUSPENDED".equals(doctorStatus)) {
				doctorStatus = "APPROVED";
			}
		}

		jdbc.update("update application_profiles set active = ?, doctor_verification_status = ?, updated_at = now() where id = ?",
				request.active(), doctorStatus, userId);

		audit(jwt.getSubject(), "USER_STATUS_UPDATED", "USER", userId.toString(), request.active() ? "ACTIVATED" : "SUSPENDED");
	}

	@Transactional
	public PagedResult<AdminDoctorQueueItem> adminGetDoctorsQueue(Jwt jwt, String status, String search, int page, int size) {
		requireRoleProfile(jwt, "ADMIN");
		int limit = Math.max(1, Math.min(size, 100));
		int offset = Math.max(0, page) * limit;

		StringBuilder where = new StringBuilder(" where account_type = 'DOCTOR' ");
		List<Object> params = new ArrayList<>();

		if (status != null && !status.isBlank() && !"ALL".equalsIgnoreCase(status)) {
			where.append(" and doctor_verification_status = ? ");
			params.add(status.toUpperCase().trim());
		}
		if (search != null && !search.isBlank()) {
			where.append(" and (lower(display_name) like ? or lower(email) like ? or lower(coalesce(medical_registration_number, '')) like ?) ");
			String term = "%" + search.toLowerCase().trim() + "%";
			params.add(term);
			params.add(term);
			params.add(term);
		}

		Long total = jdbc.queryForObject("select count(*) from application_profiles " + where, Long.class, params.toArray());
		long totalElements = total == null ? 0 : total;
		int totalPages = (int) Math.ceil((double) totalElements / limit);

		String sql = "select id, display_name, email, phone_number, medical_registration_number, specialty, hospital_affiliation, doctor_verification_status, active, verification_submitted_at, verification_reviewed_at, verification_notes from application_profiles "
				+ where + " order by coalesce(verification_submitted_at, created_at) desc limit ? offset ?";
		List<Object> qp = new ArrayList<>(params);
		qp.add(limit);
		qp.add(offset);

		List<AdminDoctorQueueItem> items = jdbc.query(sql, (rs, n) -> new AdminDoctorQueueItem(
				rs.getObject("id", UUID.class),
				rs.getString("display_name"),
				rs.getString("email"),
				rs.getString("phone_number"),
				rs.getString("medical_registration_number"),
				rs.getString("specialty"),
				rs.getString("hospital_affiliation"),
				rs.getString("doctor_verification_status"),
				rs.getBoolean("active"),
				toInstant(rs.getTimestamp("verification_submitted_at")),
				toInstant(rs.getTimestamp("verification_reviewed_at")),
				rs.getString("verification_notes")
		), qp.toArray());

		return new PagedResult<>(items, page, limit, totalElements, totalPages);
	}

	@Transactional
	public AdminDoctorQueueItem adminGetDoctorDetail(Jwt jwt, UUID doctorId) {
		requireRoleProfile(jwt, "ADMIN");
		try {
			return jdbc.queryForObject(
					"select id, display_name, email, phone_number, medical_registration_number, specialty, hospital_affiliation, doctor_verification_status, active, verification_submitted_at, verification_reviewed_at, verification_notes from application_profiles where id = ? and account_type = 'DOCTOR'",
					(rs, n) -> new AdminDoctorQueueItem(
							rs.getObject("id", UUID.class),
							rs.getString("display_name"),
							rs.getString("email"),
							rs.getString("phone_number"),
							rs.getString("medical_registration_number"),
							rs.getString("specialty"),
							rs.getString("hospital_affiliation"),
							rs.getString("doctor_verification_status"),
							rs.getBoolean("active"),
							toInstant(rs.getTimestamp("verification_submitted_at")),
							toInstant(rs.getTimestamp("verification_reviewed_at")),
							rs.getString("verification_notes")
					),
					doctorId);
		} catch (EmptyResultDataAccessException ex) {
			throw new IllegalArgumentException("Doctor profile not found: " + doctorId);
		}
	}

	@Transactional
	public void adminReviewDoctorVerification(Jwt jwt, UUID doctorId, AdminDoctorVerificationRequest request) {
		requireRoleProfile(jwt, "ADMIN");
		if (request.notes() == null || request.notes().isBlank()) {
			throw new IllegalArgumentException("Administrator justification note is required for verification decisions.");
		}

		int changed = jdbc.update(
				"update application_profiles set doctor_verification_status = ?, verification_reviewed_at = now(), verification_notes = ?, active = case when ? = 'APPROVED' then true when ? in ('SUSPENDED', 'REJECTED') then false else active end, updated_at = now() where id = ? and account_type = 'DOCTOR'",
				request.status(), request.notes(), request.status(), request.status(), doctorId);
		if (changed != 1) {
			throw new IllegalArgumentException("Doctor profile not found: " + doctorId);
		}

		audit(jwt.getSubject(), "DOCTOR_VERIFICATION_DECIDED", "PROFILE", doctorId.toString(), request.status());

		String targetSubject = jdbc.queryForObject("select keycloak_subject from application_profiles where id = ?", String.class, doctorId);
		if ("APPROVED".equals(request.status())) {
			boolean synced = keycloakAdminClient.syncUserRole(targetSubject, "DOCTOR", true);
			audit(jwt.getSubject(), "KEYCLOAK_ROLE_SYNC", "USER", targetSubject, synced ? "SUCCESS" : "DEFERRED");
		} else if ("SUSPENDED".equals(request.status()) || "REJECTED".equals(request.status())) {
			boolean removed = keycloakAdminClient.syncUserRole(targetSubject, "DOCTOR", false);
			audit(jwt.getSubject(), "KEYCLOAK_ROLE_REMOVED", "USER", targetSubject, removed ? "SUCCESS" : "DEFERRED");
		}
	}

	@Transactional
	public PagedResult<AdminCaseAssignmentSummary> adminGetAssignments(Jwt jwt, String status, String search, int page, int size) {
		requireRoleProfile(jwt, "ADMIN");
		int limit = Math.max(1, Math.min(size, 100));
		int offset = Math.max(0, page) * limit;

		StringBuilder where = new StringBuilder(" where 1=1 ");
		List<Object> params = new ArrayList<>();

		if (status != null && !status.isBlank() && !"ALL".equalsIgnoreCase(status)) {
			if ("ACTIVE".equalsIgnoreCase(status)) {
				where.append(" and cag.revoked_at is null and (cag.expires_at is null or cag.expires_at > now()) ");
			} else if ("REVOKED".equalsIgnoreCase(status)) {
				where.append(" and cag.revoked_at is not null ");
			} else if ("EXPIRED".equalsIgnoreCase(status)) {
				where.append(" and cag.revoked_at is null and cag.expires_at is not null and cag.expires_at <= now() ");
			}
		}
		if (search != null && !search.isBlank()) {
			where.append(" and (lower(c.display_name) like ? or lower(d.display_name) like ? or lower(coalesce(d.medical_registration_number, '')) like ?) ");
			String term = "%" + search.toLowerCase().trim() + "%";
			params.add(term);
			params.add(term);
			params.add(term);
		}

		String countSql = "select count(*) from case_access_grants cag join child_profiles c on cag.child_profile_id = c.id join application_profiles d on cag.doctor_profile_id = d.id " + where;
		Long total = jdbc.queryForObject(countSql, Long.class, params.toArray());
		long totalElements = total == null ? 0 : total;
		int totalPages = (int) Math.ceil((double) totalElements / limit);

		String sql = "select cag.id as grant_id, cag.child_profile_id, c.display_name as child_name, c.birth_date, cag.doctor_profile_id, d.display_name as doc_name, d.medical_registration_number, cag.permission, cag.granted_at, cag.expires_at, cag.revoked_at from case_access_grants cag join child_profiles c on cag.child_profile_id = c.id join application_profiles d on cag.doctor_profile_id = d.id "
				+ where + " order by cag.granted_at desc limit ? offset ?";
		List<Object> qp = new ArrayList<>(params);
		qp.add(limit);
		qp.add(offset);

		List<AdminCaseAssignmentSummary> items = jdbc.query(sql, (rs, n) -> {
			Timestamp exp = rs.getTimestamp("expires_at");
			Timestamp rev = rs.getTimestamp("revoked_at");
			String assignStatus;
			if (rev != null) {
				assignStatus = "REVOKED";
			} else if (exp != null && exp.toInstant().isBefore(Instant.now())) {
				assignStatus = "EXPIRED";
			} else {
				assignStatus = "ACTIVE";
			}

			LocalDate birth = rs.getDate("birth_date") == null ? null : rs.getDate("birth_date").toLocalDate();

			return new AdminCaseAssignmentSummary(
					rs.getObject("grant_id", UUID.class),
					rs.getObject("child_profile_id", UUID.class),
					rs.getString("child_name"),
					formatAge(birth),
					rs.getObject("doctor_profile_id", UUID.class),
					rs.getString("doc_name"),
					rs.getString("medical_registration_number"),
					rs.getString("permission"),
					toInstant(rs.getTimestamp("granted_at")),
					toInstant(exp),
					toInstant(rev),
					assignStatus
			);
		}, qp.toArray());

		return new PagedResult<>(items, page, limit, totalElements, totalPages);
	}

	@Transactional
	public List<AdminEligibleCase> adminGetEligibleCases(Jwt jwt) {
		requireRoleProfile(jwt, "ADMIN");
		String sql = """
				select c.id as child_id, c.display_name as child_name, c.birth_date,
				       coalesce(ca.status, 'NO_ASSESSMENT') as assessment_status,
				       ca.started_at as assessment_started_at,
				       exists(select 1 from consent_records cr where cr.child_profile_id = c.id and cr.revoked_at is null) as consent_active
				from child_profiles c
				left join lateral (
				    select status, started_at from child_assessments
				    where child_profile_id = c.id
				    order by started_at desc limit 1
				) ca on true
				where c.active = true
				and exists (select 1 from consent_records cr where cr.child_profile_id = c.id and cr.revoked_at is null)
				and not exists (
				    select 1 from case_access_grants cag
				    where cag.child_profile_id = c.id
				      and cag.revoked_at is null
				      and (cag.expires_at is null or cag.expires_at > now())
				)
				order by c.created_at desc
				""";

		return jdbc.query(sql, (rs, n) -> {
			LocalDate birth = rs.getDate("birth_date") == null ? null : rs.getDate("birth_date").toLocalDate();
			return new AdminEligibleCase(
					rs.getObject("child_id", UUID.class),
					rs.getString("child_name"),
					formatAge(birth),
					rs.getString("assessment_status"),
					toInstant(rs.getTimestamp("assessment_started_at")),
					rs.getBoolean("consent_active")
			);
		});
	}

	@Transactional
	public List<AdminEligibleDoctor> adminGetEligibleDoctors(Jwt jwt) {
		requireRoleProfile(jwt, "ADMIN");
		return jdbc.query(
				"select id, display_name, medical_registration_number, specialty, hospital_affiliation from application_profiles where account_type = 'DOCTOR' and doctor_verification_status = 'APPROVED' and active = true order by display_name asc",
				(rs, n) -> new AdminEligibleDoctor(
						rs.getObject("id", UUID.class),
						rs.getString("display_name"),
						rs.getString("medical_registration_number"),
						rs.getString("specialty"),
						rs.getString("hospital_affiliation")
				)
		);
	}

	@Transactional
	public UUID adminCreateAssignment(Jwt jwt, AdminCreateAssignmentRequest request) {
		Profile admin = requireRoleProfile(jwt, "ADMIN");

		Boolean doctorEligible = jdbc.queryForObject(
				"select exists(select 1 from application_profiles where id = ? and account_type = 'DOCTOR' and doctor_verification_status = 'APPROVED' and active = true)",
				Boolean.class, request.doctorProfileId());
		if (!Boolean.TRUE.equals(doctorEligible)) {
			throw new IllegalArgumentException("Cannot assign case: doctor is not approved and active.");
		}

		Boolean childExists = jdbc.queryForObject(
				"select exists(select 1 from child_profiles where id = ? and active = true)",
				Boolean.class, request.childId());
		if (!Boolean.TRUE.equals(childExists)) {
			throw new IllegalArgumentException("Child profile not found or inactive: " + request.childId());
		}

		Boolean consentActive = jdbc.queryForObject(
				"select exists(select 1 from consent_records where child_profile_id = ? and revoked_at is null)",
				Boolean.class, request.childId());
		if (!Boolean.TRUE.equals(consentActive)) {
			throw new IllegalArgumentException("Cannot assign case: active caregiver consent is missing or has been withdrawn for this child.");
		}

		// Auto-retire any expired grants where revoked_at is still null to avoid partial unique index collisions
		jdbc.update(
				"update case_access_grants set revoked_at = now() where child_profile_id = ? and doctor_profile_id = ? and revoked_at is null and expires_at is not null and expires_at <= now()",
				request.childId(), request.doctorProfileId());

		Boolean activeGrantExists = jdbc.queryForObject(
				"select exists(select 1 from case_access_grants where child_profile_id = ? and doctor_profile_id = ? and revoked_at is null and (expires_at is null or expires_at > now()))",
				Boolean.class, request.childId(), request.doctorProfileId());
		if (Boolean.TRUE.equals(activeGrantExists)) {
			throw new IllegalArgumentException("An active assignment grant already exists for this child and doctor.");
		}

		UUID grantId = UUID.randomUUID();
		jdbc.update(
				"insert into case_access_grants (id, child_profile_id, doctor_profile_id, granted_by_profile_id, permission, granted_at, expires_at) values (?, ?, ?, ?, ?, now(), ?)",
				grantId, request.childId(), request.doctorProfileId(), admin.id(), request.permission(),
				request.expiresAt() == null ? null : Timestamp.from(request.expiresAt()));

		audit(jwt.getSubject(), "CASE_ACCESS_GRANTED", "CHILD", request.childId().toString(), "SUCCESS");

		if (notificationClient != null) {
			List<String> doctorSubjects = jdbc.queryForList(
					"select keycloak_subject from application_profiles where id = ?",
					String.class, request.doctorProfileId());
			if (!doctorSubjects.isEmpty()) {
				notificationClient.emit(
						"case-assigned-" + grantId,
						"case.doctor.assigned.v1",
						doctorSubjects,
						"CASE",
						request.childId().toString(),
						"DOCTOR");
			}
		}

		return grantId;
	}

	@Transactional
	public void adminRevokeAssignment(Jwt jwt, UUID grantId, String reason) {
		requireRoleProfile(jwt, "ADMIN");
		List<String> affectedDoctors = jdbc.queryForList(
				"select p.keycloak_subject from case_access_grants g join application_profiles p on p.id = g.doctor_profile_id where g.id = ? and g.revoked_at is null",
				String.class, grantId);
		int updated = jdbc.update("update case_access_grants set revoked_at = now() where id = ? and revoked_at is null", grantId);
		if (updated != 1) {
			throw new IllegalArgumentException("Assignment grant not found or already revoked: " + grantId);
		}
		audit(jwt.getSubject(), "CASE_ACCESS_REVOKED", "GRANT", grantId.toString(), "SUCCESS");

		if (notificationClient != null && !affectedDoctors.isEmpty()) {
			notificationClient.emit(
					"case-revoked-" + grantId,
					"case.doctor.assignment.revoked.v1",
					affectedDoctors,
					"GRANT",
					grantId.toString(),
					"DOCTOR");
		}
	}

	@Transactional
	public PagedResult<AdminAuditEventSummary> adminGetAuditEvents(Jwt jwt, String eventType, String outcome, String search, int page, int size) {
		requireRoleProfile(jwt, "ADMIN");
		int limit = Math.max(1, Math.min(size, 100));
		int offset = Math.max(0, page) * limit;

		StringBuilder where = new StringBuilder(" where 1=1 ");
		List<Object> params = new ArrayList<>();

		if (eventType != null && !eventType.isBlank() && !"ALL".equalsIgnoreCase(eventType)) {
			where.append(" and event_type = ? ");
			params.add(eventType.trim());
		}
		if (outcome != null && !outcome.isBlank() && !"ALL".equalsIgnoreCase(outcome)) {
			where.append(" and outcome = ? ");
			params.add(outcome.trim());
		}
		if (search != null && !search.isBlank()) {
			where.append(" and (lower(actor_subject) like ? or lower(coalesce(target_type, '')) like ? or lower(coalesce(target_id, '')) like ?) ");
			String term = "%" + search.toLowerCase().trim() + "%";
			params.add(term);
			params.add(term);
			params.add(term);
		}

		Long total = jdbc.queryForObject("select count(*) from security_audit_events " + where, Long.class, params.toArray());
		long totalElements = total == null ? 0 : total;
		int totalPages = (int) Math.ceil((double) totalElements / limit);

		String sql = "select id, occurred_at, actor_subject, event_type, target_type, target_id, outcome, coalesce(details::text, '{}') as details_text from security_audit_events "
				+ where + " order by occurred_at desc limit ? offset ?";
		List<Object> qp = new ArrayList<>(params);
		qp.add(limit);
		qp.add(offset);

		List<AdminAuditEventSummary> items = jdbc.query(sql, (rs, n) -> new AdminAuditEventSummary(
				rs.getObject("id", UUID.class),
				toInstant(rs.getTimestamp("occurred_at")),
				rs.getString("actor_subject"),
				rs.getString("event_type"),
				rs.getString("target_type"),
				rs.getString("target_id"),
				rs.getString("outcome"),
				rs.getString("details_text")
		), qp.toArray());

		return new PagedResult<>(items, page, limit, totalElements, totalPages);
	}

	// ==================== INTERNAL HELPER METHODS ====================

	private Profile requireVerifiedDoctor(Jwt jwt) {
		Profile doc = requireRoleProfile(jwt, "DOCTOR");
		if (!"APPROVED".equals(doc.doctorVerificationStatus()) || !doc.active()) {
			audit(jwt.getSubject(), "UNVERIFIED_DOCTOR_ACCESS_BLOCKED", "PROFILE", doc.id().toString(), "BLOCKED");
			throw new AccessDeniedException("Doctor account is not verified and active (Status: " + doc.doctorVerificationStatus() + ")");
		}
		return doc;
	}

	private void requireCaregiverAccess(UUID caregiverProfileId, UUID childProfileId) {
		Boolean allowed = jdbc.queryForObject(
				"select exists(select 1 from caregiver_child_relationships where caregiver_profile_id=? and child_profile_id=? and active=true)",
				Boolean.class, caregiverProfileId, childProfileId);
		if (!Boolean.TRUE.equals(allowed)) {
			throw new AccessDeniedException("Not an authorized caregiver for child: " + childProfileId);
		}
	}

	private Profile requireRoleProfile(Jwt jwt, String expected) {
		Profile profile = ensureProfile(jwt);
		if (!profile.accountType().equals(expected)) throw new AccessDeniedException("Required role: " + expected);
		return profile;
	}

	private String applicationRole(Jwt jwt) {
		Object realmAccess = jwt.getClaim("realm_access");
		if (!(realmAccess instanceof Map<?, ?> realm) || !(realm.get("roles") instanceof List<?> roles)) throw new AccessDeniedException("Application role missing");
		List<String> appRoles = roles.stream().filter(String.class::isInstance).map(String.class::cast).map(String::toUpperCase)
				.filter(role -> List.of("PARENT", "DOCTOR", "ADMIN").contains(role)).toList();
		if (appRoles.isEmpty()) throw new AccessDeniedException("Application role missing");
		if (appRoles.contains("ADMIN")) return "ADMIN";
		if (appRoles.contains("DOCTOR")) return "DOCTOR";
		if (appRoles.contains("PARENT")) return "PARENT";
		throw new AccessDeniedException("Application role missing");
	}

	private UUID findProfileId(String subject) {
		List<UUID> ids = jdbc.query("select id from application_profiles where keycloak_subject=?", (rs, n) -> rs.getObject(1, UUID.class), subject);
		return ids.isEmpty() ? null : ids.getFirst();
	}

	private String displayName(Jwt jwt) {
		String name = jwt.getClaimAsString("name");
		return name == null || name.isBlank() ? jwt.getClaimAsString("preferred_username") : name;
	}

	private Profile profileRow(ResultSet rs, int row) throws SQLException {
		return new Profile(
				rs.getObject("id", UUID.class),
				rs.getString("keycloak_subject"),
				rs.getString("email"),
				rs.getString("display_name"),
				rs.getString("phone_number"),
				rs.getString("preferred_language"),
				rs.getString("account_type"),
				rs.getString("doctor_verification_status"),
				rs.getBoolean("active"),
				rs.getString("medical_registration_number"),
				rs.getString("specialty"),
				rs.getString("hospital_affiliation"),
				toInstant(rs.getTimestamp("verification_submitted_at")),
				toInstant(rs.getTimestamp("verification_reviewed_at")),
				rs.getString("verification_notes")
		);
	}

	private String formatAge(LocalDate birth) {
		if (birth == null) return "Age not specified";
		Period period = Period.between(birth, LocalDate.now());
		int months = period.getYears() * 12 + period.getMonths();
		if (months < 12) return months + " mo";
		int years = period.getYears();
		int rem = period.getMonths();
		return years + " yr" + (years > 1 ? "s" : "") + (rem > 0 ? " " + rem + " mo" : "");
	}

	private Instant toInstant(Timestamp ts) { return ts == null ? null : ts.toInstant(); }

	private String normalizeBlank(String value) {
		return value == null || value.isBlank() ? null : value.trim();
	}

	private void audit(String actor, String type, String targetType, String targetId, String outcome) {
		String correlationId = org.slf4j.MDC.get("correlationId");
		jdbc.update("insert into security_audit_events (id,occurred_at,actor_subject,event_type,target_type,target_id,outcome,correlation_id) values (?,?,?,?,?,?,?,?)",
				UUID.randomUUID(), Timestamp.from(Instant.now()), actor, type, targetType, targetId, outcome, correlationId);
	}
}
