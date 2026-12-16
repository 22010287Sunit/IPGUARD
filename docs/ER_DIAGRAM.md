# IPGUARD Proposed Database Architecture and ER Diagram

**Status:** Migration-ready logical v1 design; legal vocabularies remain illustrative
**Scope:** US-only, single-customer on-premises installation. No tenant root or company identifier is stored.
**Key convention:** BIGINT AUTO_INCREMENT surrogate primary keys; UTC timestamps; DATE for date-only facts. InnoDB, utf8mb4. All FK actions are RESTRICT unless a row is explicitly marked CASCADE; use soft archival for business records. `created_at`/`updated_at` are required where applicable.

## 1. Design rules

- Each deployment has one customer database. `counsel_firm` represents an external domain party, not a tenant. No organization/tenant table, organization IDs, or tenant composite keys.
- Patent expiry/term, regulatory exclusivity, and other protections are distinct records. Product links are operational associations, never proof of coverage.
- Historical observations are append-only. A correction inserts a new row with `supersedes_observation_id`; old observations are not overwritten or deleted.
- Verification states: `UNVERIFIED`, `PENDING_REVIEW`, `VERIFIED`, `REJECTED`. Default staleness is configurable, initially 90 days; it is not a legal rule or hard-coded interval.
- Current observation rule: among rows not superseded by another row, select the newest row whose verification state meets the screen's threshold (default `VERIFIED`). Sort by `observed_at` descending, then `effective_date` descending with NULL last, then `recorded_at` descending, then primary key descending. Return all unresolved competing current observations and flag a conflict; never silently choose between conflicting values. If no row meets threshold, show the newest current row as unverified/pending. Protection observations have no `effective_date` column, so order them by `observed_at` descending, then `recorded_at` descending, then `protection_observation_id` descending.
- Role keys are fixed and seeded: `ADMIN`, `IP_MANAGER`, `IP_ANALYST`, `LEGAL_REVIEWER`, `COUNSEL`, `EXEC_VIEWER`. Role grants are additive; there is no deny rule. Counsel grants are matter-scoped and revocable.
- Identity uses local email/password accounts (BCrypt hash) for v1. Nullable `identity_issuer` and `identity_subject` allow later OIDC linking. No cross-customer identity service.
- Patent identity key: `(jurisdiction_id, normalized_identifier, record_kind)`. Duplicate candidates, corrections, transfers, and reissues are flagged for human review; v1 never auto-merges. Corrected identifiers retain their history in audit events.
- Relationship direction is child/source record -> parent/target record for `PRIORITY`, `PCT_PARENT`, `NATIONAL_PHASE_FROM`, `CONTINUATION_OF`, and `DIVISIONAL_FROM`. Direction does not assert legal effect.
- Legal and regulatory seed lists below are illustrative and require qualified legal/domain review. No durations, legal conclusions, or rules are encoded.

## 2. Complete Mermaid ER diagram

~~~mermaid
erDiagram
 APP_USER ||--o{ USER_ROLE_ASSIGNMENT : receives
 ROLE ||--o{ USER_ROLE_ASSIGNMENT : grants
 PORTFOLIO o|--o{ USER_ROLE_ASSIGNMENT : scopes
 LEGAL_MATTER o|--o{ USER_ROLE_ASSIGNMENT : scopes
 APP_USER ||--o{ PORTFOLIO : creates
 ROLE ||--o{ ROLE_PERMISSION : grants
 PERMISSION ||--o{ ROLE_PERMISSION : includes
 APP_USER ||--o{ AUDIT_EVENT : acts
 APP_USER ||--o{ PRODUCT : creates
 PRODUCT ||--o{ PRODUCT_PATENT : associates
 PATENT_RECORD ||--o{ PRODUCT_PATENT : associates
 PORTFOLIO ||--o{ PORTFOLIO_PRODUCT : groups
 PRODUCT ||--o{ PORTFOLIO_PRODUCT : included
 PORTFOLIO ||--o{ PORTFOLIO_PATENT : groups
 PATENT_RECORD ||--o{ PORTFOLIO_PATENT : included
 JURISDICTION ||--o{ PATENT_RECORD : governs
 DATA_PROVIDER o|--o{ SOURCE_REFERENCE : identifies
 SOURCE_REFERENCE o|--o{ PATENT_STATUS_OBSERVATION : supports
 STANDARD_STATUS_CODE o|--o{ PATENT_STATUS_OBSERVATION : classifies
 SOURCE_REFERENCE o|--o{ PRODUCT_PATENT : supports
 APP_USER ||--o{ PRODUCT_PATENT : records
 APP_USER ||--o{ PATENT_FAMILY : creates
 PATENT_FAMILY ||--o{ PATENT_FAMILY_MEMBER : contains
 SOURCE_REFERENCE o|--o{ PATENT_FAMILY_MEMBER : evidence
 APP_USER ||--o{ PATENT_FAMILY_MEMBER : adds
 SOURCE_REFERENCE o|--o{ PATENT_RELATIONSHIP : evidence
 PATENT_RECORD ||--o{ PATENT_STATUS_OBSERVATION : history
 PATENT_STATUS_OBSERVATION o|--o{ PATENT_STATUS_OBSERVATION : supersedes
 STANDARD_STATUS_CODE o|--o{ PATENT_STATUS_OBSERVATION : classifies
 SOURCE_REFERENCE o|--o{ PATENT_STATUS_OBSERVATION : supports
 APP_USER ||--o{ PATENT_STATUS_OBSERVATION : records
 APP_USER o|--o{ PATENT_STATUS_OBSERVATION : verifies
 PATENT_RECORD ||--o{ PATENT_TERM_OBSERVATION : history
 SOURCE_REFERENCE o|--o{ PATENT_TERM_OBSERVATION : supports
 APP_USER ||--o{ PATENT_TERM_OBSERVATION : records
 APP_USER o|--o{ PATENT_TERM_OBSERVATION : verifies
 PATENT_TERM_OBSERVATION o|--o{ PATENT_TERM_OBSERVATION : supersedes
 PATENT_FAMILY ||--o{ PATENT_FAMILY_MEMBER : contains
 PATENT_RECORD ||--o{ PATENT_FAMILY_MEMBER : member
 PATENT_RECORD ||--o{ PATENT_RELATIONSHIP : endpoint
 SOURCE_REFERENCE o|--o{ PATENT_RELATIONSHIP : evidence
 PATENT_RECORD ||--o{ PATENT_TERM_OBSERVATION : history
 SOURCE_REFERENCE o|--o{ PATENT_TERM_OBSERVATION : supports
 JURISDICTION ||--o{ PROTECTION_RECORD : applies
 JURISDICTION o|--o{ LEGAL_MATTER : concerns
 PROTECTION_TYPE ||--o{ PROTECTION_RECORD : classifies
 PROTECTION_RECORD ||--o{ PROTECTION_OBSERVATION : history
 SOURCE_REFERENCE o|--o{ PROTECTION_OBSERVATION : supports
 APP_USER ||--o{ PROTECTION_OBSERVATION : records
 APP_USER o|--o{ PROTECTION_OBSERVATION : verifies
 PROTECTION_OBSERVATION o|--o{ PROTECTION_OBSERVATION : supersedes
 PRODUCT ||--o{ PROTECTION_PRODUCT : associates
 PROTECTION_RECORD ||--o{ PROTECTION_PRODUCT : associates
 SOURCE_REFERENCE o|--o{ PROTECTION_PRODUCT : supports
 LEGAL_MATTER ||--o{ MATTER_PRODUCT : concerns
 PRODUCT ||--o{ MATTER_PRODUCT : linked
 LEGAL_MATTER ||--o{ MATTER_PATENT : concerns
 PATENT_RECORD ||--o{ MATTER_PATENT : linked
 LEGAL_MATTER ||--o{ MATTER_PROTECTION : concerns
 PROTECTION_RECORD ||--o{ MATTER_PROTECTION : linked
 APP_USER ||--o{ LEGAL_MATTER : owns
 LEGAL_MATTER ||--o{ MATTER_PARTICIPANT : has
 APP_USER o|--o{ MATTER_PARTICIPANT : user
 COUNSEL_FIRM o|--o{ MATTER_PARTICIPANT : firm
 APP_USER ||--o{ MATTER_EVENT : records
 SOURCE_REFERENCE o|--o{ MATTER_EVENT : supports
 DOCUMENT_VERSION o|--o{ MATTER_EVENT : attaches
 LEGAL_MATTER ||--o{ MATTER_EVENT : chronology
 LEGAL_MATTER o|--o{ TASK : context
 PATENT_RECORD o|--o{ TASK : context
 PROTECTION_RECORD o|--o{ TASK : context
 TASK ||--o{ TASK_ASSIGNEE : assigned
 APP_USER ||--o{ TASK_ASSIGNEE : user
 TASK ||--o{ DEADLINE : tracks
 LEGAL_MATTER o|--o{ DEADLINE : context
 PATENT_RECORD o|--o{ DEADLINE : context
 PROTECTION_RECORD o|--o{ DEADLINE : context
 DOCUMENT ||--|{ DOCUMENT_VERSION : versions
 APP_USER ||--o{ DOCUMENT : creates
 APP_USER ||--o{ DOCUMENT_VERSION : uploads
 SOURCE_REFERENCE o|--o{ DOCUMENT_VERSION : supports
 DOCUMENT_VERSION o|--o{ DOCUMENT_VERSION : supersedes
 LEGAL_MATTER ||--o{ MATTER_DOCUMENT : links
 DOCUMENT ||--o{ MATTER_DOCUMENT : linked
 PATENT_RECORD ||--o{ PATENT_DOCUMENT : links
 DOCUMENT ||--o{ PATENT_DOCUMENT : linked
 PROTECTION_RECORD ||--o{ PROTECTION_DOCUMENT : links
 DOCUMENT ||--o{ PROTECTION_DOCUMENT : linked
 APP_USER ||--o{ MATTER_DOCUMENT : links
 APP_USER ||--o{ PATENT_DOCUMENT : links
 APP_USER ||--o{ PROTECTION_DOCUMENT : links
 APP_USER ||--o{ APPROVAL_REQUEST : requests
 LEGAL_MATTER o|--o{ APPROVAL_REQUEST : target
 TASK o|--o{ APPROVAL_REQUEST : target
 PATENT_STATUS_OBSERVATION o|--o{ APPROVAL_REQUEST : target
 PROTECTION_OBSERVATION o|--o{ APPROVAL_REQUEST : target
 APPROVAL_REQUEST ||--o{ APPROVAL_ACTION : steps
 APP_USER ||--o{ APPROVAL_ACTION : decides
 APP_USER ||--o{ TASK : creates
 APP_USER ||--o{ TASK_ASSIGNEE : assigns
 APP_USER ||--o{ DEADLINE : records
 APP_USER o|--o{ DEADLINE : verifies
 SOURCE_REFERENCE o|--o{ DEADLINE : supports
 DEADLINE o|--o{ DEADLINE : supersedes
 APP_USER ||--o{ NOTIFICATION : receives
 TASK o|--o{ NOTIFICATION : about
 DEADLINE o|--o{ NOTIFICATION : about
 APPROVAL_REQUEST o|--o{ NOTIFICATION : about
~~~

Every table below appears in this diagram; the diagram contains no other tables. Optional endpoints are nullable. Conditional target/scope rules are enforced by CHECK constraints described below.

## 3. Data dictionary and migration constraints

Unless stated otherwise, all PKs are `BIGINT NOT NULL AUTO_INCREMENT`; all FKs are indexed and `ON DELETE RESTRICT`; business records are archived, not physically deleted. `created_at` and `updated_at` are `TIMESTAMP(6) NOT NULL` as relevant. Audit event is the only polymorphic FK exception.

### Identity and authorization

| Table | Columns, constraints, and indexes |
|---|---|
| `app_user` | PK `user_id`; `email VARCHAR(320) NOT NULL`, `password_hash VARCHAR(255) NOT NULL`, `display_name VARCHAR(200) NOT NULL`, `account_status VARCHAR(20) NOT NULL`, `failed_login_attempts INT NOT NULL DEFAULT 0`, `locked_at TIMESTAMP(6) NULL`, `must_change_password BOOLEAN NOT NULL DEFAULT FALSE`, nullable `identity_issuer VARCHAR(255)`, `identity_subject VARCHAR(255)`, `created_at`, `updated_at`, nullable `last_login_at`; UNIQUE(email), UNIQUE(identity_issuer,identity_subject); CHECK account status in `ACTIVE`,`DISABLED`,`LOCKED`; index(account_status). |
| `role` | PK `role_id`; `role_key VARCHAR(40) NOT NULL`, `display_name VARCHAR(100) NOT NULL`, `description VARCHAR(500) NOT NULL`; UNIQUE(role_key). Seed the six fixed role keys in §4. |
| `permission` | PK `permission_id`; `permission_key VARCHAR(40) NOT NULL`, `description VARCHAR(300) NOT NULL`; UNIQUE(permission_key). Seed `READ`,`CREATE_EDIT`,`VERIFY`,`APPROVE`,`EXPORT`,`ADMINISTER`. |
| `role_permission` | Composite PK/FKs (`role_id`,`permission_id`), both NOT NULL; `ON DELETE CASCADE`; extra index(`permission_id`) for reverse lookup. |
| `user_role_assignment` | PK `assignment_id`; `user_id`, `role_id` NOT NULL; nullable `portfolio_id`, `matter_id`; `scope_type VARCHAR(20) NOT NULL`, `granted_at`, nullable `expires_at`, `granted_by_user_id` NOT NULL FK app_user. CHECK: GLOBAL requires both scope FKs NULL; PORTFOLIO requires portfolio_id only; MATTER requires matter_id only. Indexes(user_id,scope_type), (role_id), (portfolio_id), (matter_id), (granted_by_user_id). |
| `audit_event` | PK `audit_event_id`; nullable `actor_user_id` FK app_user; `entity_type VARCHAR(80) NOT NULL`, `entity_id BIGINT NOT NULL`, `action VARCHAR(80) NOT NULL`, `occurred_at TIMESTAMP(6) NOT NULL`, `before_json JSON`, `after_json JSON`, `reason VARCHAR(1000)`; indexes(entity_type,entity_id), (actor_user_id,occurred_at), (occurred_at). Polymorphic entity pair is the sole non-FK reference; validate target in service. Append-only in same transaction as business change; application never updates/deletes. Stronger tamper evidence is future work. |

### Portfolio, product, sources, and patent records

| Table | Columns, constraints, and indexes |
|---|---|
| `portfolio` | PK; `name VARCHAR(200) NOT NULL`, nullable `description TEXT`, `status VARCHAR(20) NOT NULL`, `created_by_user_id BIGINT NOT NULL` FK app_user, timestamps; UNIQUE(name); CHECK status `ACTIVE`,`ARCHIVED`; index(status), index(created_by_user_id). |
| `product` | PK; `product_code VARCHAR(100) NOT NULL`, `name VARCHAR(250) NOT NULL`, nullable `ingredient VARCHAR(250)`, `strength VARCHAR(100)`, `dosage_form VARCHAR(100)`, `route VARCHAR(100)`, `development_code VARCHAR(100)`, `status VARCHAR(20) NOT NULL`, `created_by_user_id` NOT NULL FK app_user, timestamps; UNIQUE(product_code); CHECK status `ACTIVE`,`ARCHIVED`; index(name). Only code and name required. |
| `portfolio_product` | Composite PK/FKs (`portfolio_id`,`product_id`) NOT NULL; nullable `added_by_user_id` FK app_user; `added_at`; CASCADE from both parents; extra reverse index(`product_id`). |
| `portfolio_patent` | Composite PK/FKs (`portfolio_id`,`patent_id`) NOT NULL; nullable `added_by_user_id` FK app_user; `added_at`; CASCADE from both parents; extra reverse index(`patent_id`). |
| `jurisdiction` | PK; `code VARCHAR(20) NOT NULL`, `name VARCHAR(150) NOT NULL`, `active BOOLEAN NOT NULL`; UNIQUE(code). v1 seed `US`. |
| `data_provider` | PK; `name VARCHAR(200) NOT NULL`, `provider_type VARCHAR(40) NOT NULL`, `active BOOLEAN NOT NULL`, nullable `terms_reference VARCHAR(1000)`; UNIQUE(name,provider_type); index(active). No licensed source rights are presumed. |
| `source_reference` | PK; nullable `data_provider_id` FK; `source_name VARCHAR(250) NOT NULL`, `source_type VARCHAR(40) NOT NULL`, nullable `uri VARCHAR(2000)`, `reference_identifier VARCHAR(300)`, `retrieved_at TIMESTAMP(6)`, `effective_date DATE`, `citation VARCHAR(1000)`, `content_hash CHAR(64)`, `notes TEXT`; indexes(data_provider_id), (source_type), (retrieved_at). |
| `standard_status_code` | PK; `code VARCHAR(40) NOT NULL`, `label VARCHAR(100) NOT NULL`, `description VARCHAR(500) NOT NULL`, `active BOOLEAN NOT NULL`; UNIQUE(code). Illustrative US seed in §4. |
| `patent_record` | PK `patent_id`; `jurisdiction_id`, `record_kind VARCHAR(20) NOT NULL`, `normalized_identifier VARCHAR(160) NOT NULL`, `identifier_display VARCHAR(200) NOT NULL`, nullable `title VARCHAR(1000)`, `applicant VARCHAR(500)`, `owner VARCHAR(500)`, `filing_date DATE`, `publication_date DATE`, `grant_date DATE`, `archived BOOLEAN NOT NULL DEFAULT FALSE`, nullable `created_by_user_id` FK app_user, timestamps; FK jurisdiction; UNIQUE(jurisdiction_id,normalized_identifier,record_kind); CHECK record_kind `APPLICATION`,`GRANT`; indexes(normalized_identifier), (jurisdiction_id,record_kind), (title(200)). |
| `product_patent` | PK; FKs `product_id`,`patent_id` NOT NULL, nullable `source_reference_id`, `created_by_user_id` NOT NULL; `association_type VARCHAR(40) NOT NULL`, nullable `rationale TEXT`, `review_state VARCHAR(20) NOT NULL`, timestamps; UNIQUE(product_id,patent_id,association_type); indexes(patent_id), (source_reference_id). |
| `patent_family` | PK; `name VARCHAR(200) NOT NULL`, nullable `description TEXT`, `created_by_user_id` NOT NULL FK, timestamps; UNIQUE(name). |
| `patent_family_member` | Composite PK/FKs (`family_id`,`patent_id`) NOT NULL; both FKs use ON DELETE RESTRICT; `membership_basis VARCHAR(40) NOT NULL`, `review_state VARCHAR(20) NOT NULL`, `source_reference_id BIGINT NULL` FK, `added_by_user_id BIGINT NOT NULL` FK, `added_at TIMESTAMP(6) NOT NULL`; extra reverse index(`patent_id`). |
| `patent_relationship` | PK; `from_patent_id`,`to_patent_id` NOT NULL FKs; `relationship_type VARCHAR(40) NOT NULL`, `review_state VARCHAR(20) NOT NULL`, nullable `source_reference_id`, `effective_date DATE`, `created_by_user_id` NOT NULL, timestamps; CHECK from != to; UNIQUE(from_patent_id,to_patent_id,relationship_type); indexes(to_patent_id), (relationship_type,review_state). |
| `patent_status_observation` | `status_observation_id BIGINT NOT NULL` PK; `patent_id BIGINT NOT NULL` FK; `standard_status_code_id BIGINT NULL` FK; `source_reference_id BIGINT NULL` FK; `raw_status VARCHAR(300) NOT NULL`; `status_effective_date DATE NULL`; `observed_at TIMESTAMP(6) NOT NULL`; `recorded_at TIMESTAMP(6) NOT NULL`; `recorded_by_user_id BIGINT NOT NULL` FK; `verification_state VARCHAR(20) NOT NULL`; `verified_by_user_id BIGINT NULL` FK; `verified_at TIMESTAMP(6) NULL`; `supersedes_observation_id BIGINT NULL` self-FK; `correction_reason VARCHAR(1000) NULL`; `notes TEXT NULL`. CHECK verification state enum above; UNIQUE(supersedes_observation_id); indexes(patent_id,verification_state,observed_at), (source_reference_id), (supersedes_observation_id). |
| `patent_term_observation` | `patent_term_observation_id BIGINT NOT NULL` PK; `patent_id BIGINT NOT NULL` FK; `date_kind VARCHAR(30) NOT NULL`; `date_value DATE NOT NULL`; `calculation_kind VARCHAR(30) NOT NULL`; `rule_version VARCHAR(100) NULL`; `source_reference_id BIGINT NULL` FK; `recorded_by_user_id BIGINT NOT NULL` FK; `recorded_at TIMESTAMP(6) NOT NULL`; `verification_state VARCHAR(20) NOT NULL`; `verified_by_user_id BIGINT NULL` FK; `verified_at TIMESTAMP(6) NULL`; `supersedes_observation_id BIGINT NULL` self-FK; `correction_reason VARCHAR(1000) NULL`. CHECK verification state enum above; UNIQUE(supersedes_observation_id); indexes(patent_id,date_kind,recorded_at),(source_reference_id),(supersedes_observation_id). No calculated dates in v1. |

### Protection Timeline

| Table | Columns, constraints, and indexes |
|---|---|
| `protection_type` | PK; `code VARCHAR(50) NOT NULL`, `label VARCHAR(120) NOT NULL`, `mechanism_class VARCHAR(30) NOT NULL`, `description VARCHAR(500) NOT NULL`, `active BOOLEAN NOT NULL`; UNIQUE(code). Illustrative seed in §4; legal review required. |
| `protection_record` | PK; `jurisdiction_id`,`protection_type_id` NOT NULL FKs; nullable `external_identifier VARCHAR(200)`,`title VARCHAR(500)`,`authority VARCHAR(200)`; `archived BOOLEAN NOT NULL DEFAULT FALSE`; timestamps; indexes(jurisdiction_id,protection_type_id), (external_identifier). |
| `protection_product` | Composite PK/FKs (`protection_record_id`,`product_id`) NOT NULL; `association_basis VARCHAR(40) NOT NULL`, nullable `source_reference_id`, `review_state VARCHAR(20) NOT NULL`, `created_at`; CASCADE from neither; extra reverse index(`product_id`); index(source_reference_id). |
| `protection_observation` | `protection_observation_id BIGINT NOT NULL` PK; `protection_record_id BIGINT NOT NULL` FK; `reported_status VARCHAR(100) NOT NULL`; `start_date DATE NULL`; `end_date DATE NULL`; `date_semantics VARCHAR(40) NULL`; `source_reference_id BIGINT NULL` FK; `observed_at TIMESTAMP(6) NOT NULL`; `recorded_at TIMESTAMP(6) NOT NULL`; `recorded_by_user_id BIGINT NOT NULL` FK; `verification_state VARCHAR(20) NOT NULL`; `verified_by_user_id BIGINT NULL` FK; `verified_at TIMESTAMP(6) NULL`; `supersedes_observation_id BIGINT NULL` self-FK; `correction_reason VARCHAR(1000) NULL`. CHECK verification state enum above; UNIQUE(supersedes_observation_id); indexes(protection_record_id,verification_state,observed_at),(source_reference_id). |

### Legal matters, work, documents, and approvals

| Table | Columns, constraints, and indexes |
|---|---|
| `counsel_firm` | PK; `name VARCHAR(250) NOT NULL`, `status VARCHAR(20) NOT NULL`, nullable `contact_metadata JSON`, timestamps; UNIQUE(name); index(status). Domain party only. |
| `legal_matter` | PK `matter_id`; nullable `jurisdiction_id` FK; `matter_number VARCHAR(100) NOT NULL`, `title VARCHAR(300) NOT NULL`, `matter_type VARCHAR(40) NOT NULL`, `status VARCHAR(30) NOT NULL`, `owner_user_id` NOT NULL FK app_user, `confidentiality_classification VARCHAR(30) NOT NULL`, `opened_on DATE NOT NULL`, nullable `closed_on DATE`, timestamps; UNIQUE(matter_number); indexes(status,opened_on), (owner_user_id,status), (jurisdiction_id,matter_type). One owner; other internal users are participants. |
| `matter_product` | Composite PK/FKs (`matter_id`,`product_id`) NOT NULL; nullable `relationship_note TEXT`,`added_by_user_id`; `added_at`; extra reverse index(`product_id`). |
| `matter_patent` | Composite PK/FKs (`matter_id`,`patent_id`) NOT NULL; nullable note/added_by; `added_at`; extra reverse index(`patent_id`). |
| `matter_protection` | Composite PK/FKs (`matter_id`,`protection_record_id`) NOT NULL; nullable note/added_by; `added_at`; extra reverse index(`protection_record_id`). |
| `matter_participant` | PK; `matter_id` NOT NULL FK; nullable `user_id`,`firm_id` FKs; `participant_role VARCHAR(40) NOT NULL`, `valid_from DATE NOT NULL`, nullable `valid_to DATE`, `is_lead BOOLEAN NOT NULL DEFAULT FALSE`; CHECK exactly one of user_id, firm_id is non-NULL; indexes(matter_id,valid_to), (user_id), (firm_id). Access to counsel user requires corresponding active matter-scoped role assignment; grant/revoke is audited. |
| `matter_event` | PK; `matter_id` NOT NULL FK; `event_type VARCHAR(40) NOT NULL`, `occurred_at`,`recorded_at TIMESTAMP(6) NOT NULL`, `summary VARCHAR(500) NOT NULL`, nullable `notes TEXT`,`source_reference_id`,`document_version_id`, `recorded_by_user_id BIGINT NOT NULL` FK, `confidentiality_classification VARCHAR(30) NOT NULL`; FKs; indexes(matter_id,occurred_at), (source_reference_id). |
| `task` | PK; nullable context FKs `matter_id`,`patent_id`,`protection_record_id`; `title VARCHAR(250) NOT NULL`,`description TEXT`,`status VARCHAR(20) NOT NULL`,`priority VARCHAR(20) NOT NULL`,`created_by_user_id` NOT NULL FK, `created_at`,`completed_at`; CHECK at least one context FK non-NULL; CHECK statuses `OPEN`,`IN_PROGRESS`,`BLOCKED`,`COMPLETED`,`CANCELLED`; indexes(matter_id,status),(patent_id,status),(protection_record_id,status). |
| `task_assignee` | Composite PK/FKs (`task_id`,`user_id`) NOT NULL; nullable `assigned_by_user_id` FK; `assigned_at TIMESTAMP(6) NOT NULL`,`assignment_status VARCHAR(20) NOT NULL`; CASCADE task delete only; extra reverse index(`user_id`); index(assigned_by_user_id). Reassignment is represented by assignment status/history and audit. |
| `deadline` | `deadline_id BIGINT NOT NULL` PK; `task_id BIGINT NULL` FK; `matter_id BIGINT NULL` FK; `patent_id BIGINT NULL` FK; `protection_record_id BIGINT NULL` FK; `deadline_kind VARCHAR(40) NOT NULL`; `origin VARCHAR(20) NOT NULL`; `due_date DATE NOT NULL`; `due_time TIME NULL`; `timezone VARCHAR(100) NULL`; `status VARCHAR(20) NOT NULL`; `source_reference_id BIGINT NULL` FK; `verification_state VARCHAR(20) NOT NULL`; `recorded_by_user_id BIGINT NOT NULL` FK; `verified_by_user_id BIGINT NULL` FK; `superseded_deadline_id BIGINT NULL` self-FK; `reason VARCHAR(1000) NULL`; `created_at TIMESTAMP(6) NOT NULL`; `updated_at TIMESTAMP(6) NOT NULL`. CHECK at least one context; indexes(task_id,status),(matter_id,due_date),(patent_id,due_date),(protection_record_id,due_date),(source_reference_id). |
| `document` | PK; `title VARCHAR(300) NOT NULL`,`document_type VARCHAR(40) NOT NULL`,`confidentiality_classification VARCHAR(30) NOT NULL`,`status VARCHAR(20) NOT NULL`,`created_by_user_id` NOT NULL FK,`created_at`,`archived BOOLEAN NOT NULL DEFAULT FALSE`; index(status,confidentiality_classification). |
| `document_version` | PK; `document_id` NOT NULL FK; `version_number INT NOT NULL`,`storage_path VARCHAR(1000) NOT NULL`,`filename VARCHAR(500) NOT NULL`,`media_type VARCHAR(150) NOT NULL`,`size_bytes BIGINT NOT NULL`,`sha256 CHAR(64) NOT NULL`,`uploaded_by_user_id` NOT NULL FK,`uploaded_at TIMESTAMP(6) NOT NULL`, nullable `source_reference_id`,`supersedes_version_id` self FK,`note TEXT`; UNIQUE(document_id,version_number); CHECK version_number>0 and size_bytes>=0; indexes(sha256),(uploaded_by_user_id,uploaded_at),(source_reference_id). Immutable version rows; local configurable filesystem path, no object storage. |
| `matter_document` | Composite PK/FKs (`matter_id`,`document_id`) NOT NULL; `link_type VARCHAR(40) NOT NULL`,`linked_by_user_id` NOT NULL,`linked_at`; extra reverse index(`document_id`). |
| `patent_document` | Composite PK/FKs (`patent_id`,`document_id`) NOT NULL; same link metadata; extra reverse index(`document_id`). |
| `protection_document` | Composite PK/FKs (`protection_record_id`,`document_id`) NOT NULL; same link metadata; extra reverse index(`document_id`). |
| `approval_request` | PK; nullable target FKs `matter_id`,`task_id`,`patent_status_observation_id`,`protection_observation_id`; `approval_type VARCHAR(40) NOT NULL`,`status VARCHAR(20) NOT NULL`,`requested_by_user_id` NOT NULL,`requested_at TIMESTAMP(6) NOT NULL`,nullable `due_at`,`completed_at`,`reason TEXT`; CHECK exactly one target FK populated; indexes(each target FK),(status,due_at). |
| `approval_action` | PK; `approval_request_id` NOT NULL FK; `reviewer_user_id` NOT NULL FK; `step_number SMALLINT NOT NULL`,`decision VARCHAR(20) NOT NULL`,`comments TEXT`,`acted_at TIMESTAMP(6)`; UNIQUE(approval_request_id,step_number), UNIQUE(approval_request_id,reviewer_user_id); index(reviewer_user_id,acted_at). Ordered steps execute in step_number order; `PENDING -> APPROVED/REJECTED`, rejection ends request; a new request supersedes a completed decision. |
| `notification` | PK; `recipient_user_id` NOT NULL FK; nullable `task_id`,`deadline_id`,`approval_request_id` FKs; `notification_type VARCHAR(40) NOT NULL`,`created_at TIMESTAMP(6) NOT NULL`,`read_at`,`delivery_state VARCHAR(20) NOT NULL`,`payload_reference VARCHAR(500)`; CHECK at most one target set (zero allowed); indexes(recipient_user_id,read_at,created_at),(task_id),(deadline_id),(approval_request_id). In-app only. |

### Relationship integrity notes

- For every FK, the referenced key is NOT NULL on the child unless specifically described nullable. FKs use RESTRICT, with CASCADE only on pure role/join rows where explicitly stated. No composite tenant FKs.
- Composite-PK join tables carry a reverse-direction index on their second FK: `role_permission`, `portfolio_product`, `portfolio_patent`, `patent_family_member`, `matter_product`, `matter_patent`, `matter_protection`, `task_assignee`, `matter_document`, `patent_document`, `protection_document`.
- `matter_participant`, `approval_request`, `user_role_assignment`, and `notification` conditional targets are protected by MySQL CHECK constraints, not application validation alone.
- Audit events are appended in the same transaction as a material change. Database privileges should deny UPDATE/DELETE to the application account where practical; this is not cryptographic tamper evidence.

## 4. Seed lists and workflow states

**Illustrative, requires legal/domain review:** `standard_status_code`: `PENDING`, `GRANTED`, `ABANDONED`, `EXPIRED`, `WITHDRAWN`, `UNKNOWN`. These are normalized display buckets, not legal determinations.

**Illustrative, requires legal review:** `protection_type`: `US_REGULATORY_EXCLUSIVITY`, `PATENT_TERM_REFERENCE`. No duration or legal rule is implied. Patent term observations remain in their own table; `PATENT_TERM_REFERENCE` is a type label only if a unified timeline view requires it, never a regulatory protection record. SPC/Europe is later scope.

- Matter types: `LITIGATION`, `OPPOSITION`, `PARAGRAPH_IV`, `OFFICE_ACTION`, `OTHER`. States: `OPEN -> ON_HOLD | CLOSED`; `ON_HOLD -> OPEN | CLOSED`; `CLOSED` terminal (reopen via audited new transition if authorized).
- Task states: `OPEN -> IN_PROGRESS | CANCELLED`; `IN_PROGRESS -> BLOCKED | COMPLETED | CANCELLED`; `BLOCKED -> IN_PROGRESS | CANCELLED`; terminal `COMPLETED`,`CANCELLED`.
- Deadline states: `OPEN -> COMPLETED | SUPERSEDED | CANCELLED`; `COMPLETED` or `CANCELLED` terminal; corrections insert a replacement deadline and point to the superseded row.
- Approval states: `PENDING -> APPROVED | REJECTED | CANCELLED`; ordered approval actions are immutable; correction/reconsideration uses a new request.

## 5. Permission model

Global grants cover all installation records. Portfolio grants cover linked products/patents and associated work; matter grants cover that matter, its participants, linked records, documents, tasks, deadlines, and approvals. Access is the union of grants. Counsel is limited to explicit matter grants and may be revoked. Sensitive document classification further narrows access by eligibility; no explicit deny grants exist.

| Role | Read | Create/edit | Verify | Approve | Export | Administer |
|---|---|---|---|---|---|---|
| ADMIN | Global | Global operational/config | No by default | No by default | Global | Users, roles, settings |
| IP_MANAGER | Granted portfolio/matter | Granted scope | Yes | Assigned approvals | Granted scope | No |
| IP_ANALYST | Granted portfolio/matter | Granted scope | Submit/recommend only | No | Granted scope | No |
| LEGAL_REVIEWER | Granted portfolio/matter | Granted scope | Yes | Assigned approvals | Granted scope | No |
| COUNSEL | Granted matters only | Granted matters only | No by default | No by default | Granted matters only | No |
| EXEC_VIEWER | Global aggregate/read-only | No | No | No | Aggregate if granted | No |

## 6. Sprint 1 core tables and traceability

| Table | Module | Primary responsibility | Minimum required relationships (FKs) | Suggested build order |
|---|---|---|---|---|
| app_user | Auth / all | Local account and optional OIDC linkage | None | A |
| role | Auth | Fixed role definitions | None | A |
| permission | Auth | Fixed action definitions | None | A |
| role_permission | Auth | Role-to-action grants | role, permission | A |
| user_role_assignment | Auth | Scoped additive grants | app_user, role, optional portfolio/matter, grantor | A |
| audit_event | All | Append-only transactional audit | optional app_user actor; polymorphic target exception | A |
| portfolio | Products/Patents | Access grouping | creator app_user | A |
| product | Products | Product registry | app_user creator | B |
| portfolio_product | Products | Product grouping | portfolio, product | B |
| portfolio_patent | Patents | Patent grouping | portfolio, patent | B |
| jurisdiction | Patents/Protection | Jurisdiction reference | None | B |
| data_provider | Patents/Protection | Source provider vocabulary | None | B |
| source_reference | Patents/Protection/Legal | Provenance citation | optional data_provider | B |
| standard_status_code | Patents | Normalized status label | None | B |
| patent_record | Patents | Application/grant identity | jurisdiction, optional creator | B |
| product_patent | Products/Patents | Operational association | product, patent, optional source, creator | B |
| patent_family | Patents | Internal family grouping | creator | B |
| patent_family_member | Patents | Family membership evidence | family, patent, source, adding user | B |
| patent_relationship | Patents | Typed directed relationship | from patent, to patent, source, creator | B |
| patent_status_observation | Patents | Append-only status history | patent, optional status/source, recorder, optional verifier/superseded row | B |
| patent_term_observation | Patents/Protection | Append-only term-date facts | patent, optional source, required recorder, optional verifier/superseded row | B |
| protection_type | Protection Timeline | Protection categories | None | C |
| protection_record | Protection Timeline | Protection identity | jurisdiction, protection type | C |
| protection_product | Protection Timeline | Product association | protection, product, optional source | C |
| protection_observation | Protection Timeline | Status/date history | protection, optional source, required recorder, optional verifier/superseded row | C |
| legal_matter | Legal Matters | Matter root and single owner | optional jurisdiction, owner user | D |
| matter_product | Legal Matters | Matter/product links | matter, product | D |
| matter_patent | Legal Matters | Matter/patent links | matter, patent | D |
| matter_protection | Legal Matters | Matter/protection links | matter, protection | D |
| counsel_firm | Legal Matters | External firm directory | None | D |
| matter_participant | Legal Matters | User/firm participation | matter and exactly one of user/firm | D |
| matter_event | Legal Matters | Chronology | matter, optional source/user/document version | D |
| task | Legal Matters/Command Center | Work item | optional matter/patent/protection, creator; at least one context | D |
| task_assignee | Legal Matters | Task assignment | task, user, optional assigning user | D |
| deadline | Legal Matters/Command Center | Internal/external due item | optional task/matter/patent/protection/source; at least one context | D |
| document | Legal Matters | Logical document and classification | creator user | D |
| document_version | Legal Matters | Immutable local-file metadata/hash | document, uploader, optional source/prior version | D |
| matter_document | Legal Matters | Matter/document link | matter, document, linker | D |
| patent_document | Patents | Patent/document link | patent, document, linker | D |
| protection_document | Protection Timeline | Protection/document link | protection, document, linker | D |
| approval_request | Legal Matters | Ordered review request | requester and exactly one target among matter/task/status/protection observation | E |
| approval_action | Legal Matters | Immutable ordered decision | request, reviewer | E |
| notification | Command Center | In-app notice | recipient and optional single target | E |

**Deferred foreign key:** `user_role_assignment.matter_id` is created in Group A without a foreign key. Group D's migration adds its foreign key to `legal_matter` using `ALTER TABLE`. Every other foreign key references a table created in the same or an earlier group.

## 7. Later, not required for Sprint 1

**Migration grouping:** Database migrations are split by group: Group A (auth + audit), Group B (products/patents/observations), Group C (protection), Group D (matters/tasks/documents), and Group E (approvals/notifications). Each group is delivered as its own ordered Flyway migration set, with dependencies on earlier groups respected.

Automated data-provider ingestion, status-provider mapping, scheduled notifications/reports, source snapshots, external counsel portal, email/calendar integrations, export approvals/watermarking, bulk migration tooling, legal-hold/retention automation, and jurisdiction rule/calculation engines. These are not represented as speculative tables in the MVP schema.

## 8. Remaining decisions and migration readiness

No unresolved structural decision prevents writing the first Flyway migration. The schema above fixes key types, nullability, relationships, checks, uniqueness, indexes, and delete behavior. Qualified legal/domain review is still needed before production use of vocabulary, source fields, and workflows, but is not a migration blocker. Implementation may choose concrete text lengths where documented sizes need adjustment without changing the model.

## 9. Differences from earlier draft and risks

- Removed `organization`, `organization_user`, `organization_firm`, `firm_user`, tenant IDs, global multi-organization identity, and tenant-aware composite FKs to match the single-installation deployment decision.
- Replaced organization membership access with direct `app_user` grants and user FKs.
- Replaced OIDC-only/no-password identity with BCrypt local accounts and nullable OIDC subject fields, as required for a working certificate MVP login.
- Replaced four roles/customization TBD with six fixed seeded roles and the explicit permission matrix.
- Replaced multiple internal matter owners with one required owner FK plus participants.
- Added account lockout and forced password change in V4/V5; `INVITED` was removed from `app_user.account_status`.
- Replaced object storage with configurable local filesystem paths and SHA-256 immutable version metadata.
- Remaining risks are legal vocabulary validation, chosen source availability/licensing, and operational security policy; none requires changing the structural model before migration.
