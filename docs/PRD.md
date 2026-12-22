# IPGUARD Product Requirements Document

**Status:** MVP decisions recorded; legal/domain validation pending
**Audience:** Product, design, engineering, legal operations, and pharmaceutical IP stakeholders
**Version:** 0.2

**Deployment decision (v1):** Single-tenant, on-premises. Each pharmaceutical company runs an independent IPGUARD installation with its own MySQL database. A separate demo installation will be hosted by IPGUARD. See Section 9 for configuration and future SaaS constraints.

## 1. Executive summary

IPGUARD is a global pharmaceutical intellectual property operations and intelligence platform for generic pharmaceutical manufacturers, initially focused on Indian companies operating in the United States. The first release will support US jurisdictional workflows; additional markets, including Europe, may be considered in later phases. It centralizes product records, patent portfolios and families, jurisdiction-specific protection timelines, legal matters, external counsel coordination, documents, tasks, and deadlines.

The platform supports informed professional review. It does not determine whether a patent covers a product, provide autonomous legal opinions, or decide whether a product may launch. Patent expiry and regulatory exclusivity are distinct records and must remain distinct throughout workflows, reporting, and user interfaces.

The initial product is a modular monolith with five user-facing modules: Products, Patents, Protection Timeline, Legal Matters, and Command Center. Legal data must retain source, effective date where applicable, verification status, and audit history.

## 2. Business problem

Pharmaceutical IP teams coordinate information spread across patent-office records, regulatory sources, counsel communications, spreadsheets, docketing tools, and internal product systems. This makes it difficult to maintain a reliable cross-border view of:

- Which patent records belong to a family and how filings relate across jurisdictions.
- Which records, dates, statuses, or source checks are stale, missing, unverified, or approaching a deadline.
- How patent events and regulatory exclusivity separately affect country-specific planning.
- Which legal matters, counsel, evidence, documents, tasks, approvals, and deadlines relate to a product or patent.
- Who verified information, what source was used, and what changed over time.

IPGUARD should improve coordination, traceability, and visibility without presenting incomplete information as legal certainty.

## 3. Product vision and objectives

### Vision

Provide one auditable workspace for global pharmaceutical patent operations, protection timeline intelligence, and related legal matter coordination.

### Objectives

1. Maintain structured product, patent, patent-family, and jurisdiction records.
2. Show patent expiry and regulatory exclusivity as separate protection mechanisms and events.
3. Surface deadlines, overdue work, missing fields, stale checks, and unverified data for human follow-up.
4. Connect legal matters and counsel work to relevant products, patents, jurisdictions, documents, and tasks.
5. Preserve provenance, effective dates, verification decisions, and append-only transactional audit history; stronger tamper evidence is future work.
6. Support role-appropriate access for internal teams, external counsel, administrators, and executive viewers.

### Success measures to define during planning

Candidate measures include the proportion of active portfolio records with current verification, the number of overdue and unassigned deadlines, time to assemble a country/product portfolio view, and completion time for counsel task handoffs. Baselines, targets, and measurement periods remain open.

## 4. Target customers and personas

| Persona | Responsibilities | Likely permissions |
|---|---|---|
| IP Head / Head of Intellectual Property | Portfolio oversight, risk prioritization, approvals, escalation | IP_MANAGER; global or portfolio scope |
| Patent Portfolio Manager | Maintain patent and family records, dates, verification | IP_MANAGER; portfolio scope |
| IP Analyst | Research and enter source-backed information | IP_ANALYST; portfolio scope |
| Legal Operations Manager | Coordinate matters, firms, deadlines, documents | IP_MANAGER; portfolio and matter scope |
| Internal Legal Counsel | Review matters and approve designated decisions | LEGAL_REVIEWER; portfolio and matter scope |
| External Patent Law Firm / Attorney | Work on assigned matters | COUNSEL; revocable matter scope only |
| System Administrator | Configure accounts and system settings | ADMIN; administration does not imply legal approval |
| Senior Management / Executive Viewer | Review summaries | EXEC_VIEWER; read-only summaries |

Roles are fixed and seeded. Grants are additive at global, portfolio, or matter scope; there is no explicit deny. Counsel access is matter-scoped and revocable. Document classification is an additional eligibility check. ADMIN administers users/settings; IP_MANAGER reads/edits/verifies/approves/exports within grants; IP_ANALYST reads/edits/exports and submits for verification; LEGAL_REVIEWER reads/edits/verifies/approves/exports; COUNSEL reads/edits/exports only granted matters; EXEC_VIEWER reads aggregate views and may export only if separately granted.

| Persona | Fixed role |
|---|---|
| IP Head | IP_MANAGER |
| Patent Portfolio Manager | IP_MANAGER |
| IP Analyst | IP_ANALYST |
| Legal Operations Manager | IP_MANAGER |
| Internal Legal Counsel | LEGAL_REVIEWER |
| External Patent Law Firm / Attorney | COUNSEL |
| System Administrator | ADMIN |
| Senior Management / Executive Viewer | EXEC_VIEWER |

## 5. Product modules and functional requirements

### 5.1 Products

**Purpose:** Maintain the pharmaceutical product registry used to organize portfolio and matter work.

Requirements:

- Create and maintain product identity, customer-defined names/codes, active state, and permitted descriptive attributes.
- Require only product_code and name. Ingredient, strength, dosage form, route, formulation, brand/reference product, and development identifiers are optional free-text attributes in v1.
- Associate products with patent records, protection timeline entries, and legal matters without implying legal coverage or infringement conclusions.
- Allow multiple products to link to the same patent and multiple patents to link to a product.
- Record association rationale, source, author, date, and review state where provided; label the association as an operational link, not a legal determination.
- Show the associated records and their current verification indicators.
- Preserve history when product attributes or associations change.

### 5.2 Patents

**Purpose:** Manage global patent records and relationships among applications and grants.

Requirements:

- Record patent/application identifiers, title, jurisdiction, type, applicant/owner, current status, relevant dates, and local counsel when known. Jurisdiction-specific field requirements remain configurable/TBD.
- Represent patent families and relationships including priority applications, PCT filings, national-phase entries, continuations, and divisionals in v1.
- Permit a record to have multiple relationships and preserve relationship type, direction, source, and confidence/review state.
- Distinguish application and granted-patent records; support multiple records within a family and jurisdiction.
- Track filing, renewal/maintenance, and office-action response deadlines as deadline records linked to the relevant patent or matter.
- Store jurisdiction-specific status as a dated observation with source and verification state, rather than silently overwriting the record's history.
- Flag missing required-by-customer fields, stale verification, unverified facts, and upcoming or overdue deadlines. Use a configurable 90-day initial verification staleness default and configurable warning windows.
- Use jurisdiction + normalized identifier + record kind as the uniqueness key. Flag duplicate candidates, corrections, and reissues for review; v1 does not auto-merge.
- Patent relationship direction is child/source record to parent/target for priority, PCT parent, national phase from, continuation of, and divisional from.
- Provide links to source references and preserve their capture date and effective date when available.

### 5.3 Protection Timeline

**Purpose:** Present country-specific patent and regulatory protection information for professional review.

Requirements:

- Model patent expiry-related dates separately from regulatory exclusivity periods and other jurisdiction-specific protection mechanisms.
- Support US regulatory exclusivity records as separate legal records from patents in the initial release. European Supplementary Protection Certificates (SPCs) and other jurisdiction-specific mechanisms are future scope and may be added only with reliable sources and validated data models.
- Capture jurisdiction, protection type, associated product(s), relevant authority/source, dates, status, effective date where known, verification status, and responsible reviewer.
- Display overlapping protection records as distinct timeline entries; never collapse them into one “expiry” date.
- Where an estimated or calculated date is shown, identify the input facts, source, rule/version, calculation date, and uncertainty. Do not calculate until jurisdictional rules and reliable input sources are approved.
- Identify potential generic market-entry milestones only as planning indicators for professional review. Clearly state that patent expiry or exclusivity end does not itself establish permission to launch.
- Allow users to record legal review notes and decisions with author, date, and linked matter/document; the system must not autonomously issue a launch clearance or legal conclusion.
- Show this exact label on Protection Timeline screens, expiry/milestone cards and details, product-patent association views, and exports containing those values: **“Planning information only — not legal advice or launch clearance. Patent expiry, regulatory exclusivity, and product associations do not establish a right to launch. Obtain qualified legal review.”**
- Provide filters by product, jurisdiction, protection type, status, and date range.

### 5.4 Legal Matters

**Purpose:** Coordinate patent-related legal matters and internal/external work.

Requirements:

- Create matters for litigation, oppositions, Paragraph IV matters, office actions, and other customer-defined patent-related work types.
- Record matter identifier, title, type, jurisdiction, status, responsible internal owner, external firm/team, relevant products and patents, key dates, and confidentiality/access classification.
- Require one internal owner; represent additional internal users and external firms as matter participants. Counsel user access is explicitly granted and revocable.
- Store or link correspondence, court orders, filings, evidence, legal opinions, and supporting documents with metadata, upload/source, date, version, and access controls.
- Create tasks with owner, due date, status, priority, approval requirement, and escalation rule. Changes and completion must be auditable.
- Track matter deadlines and distinguish internal target dates from externally imposed or legally verified dates.
- Capture approvals as ordered steps with approver, decision, timestamp, and supporting context. Approval states and transitions are defined in the ER model.
- Record communications and key events chronologically, including source, author, participants, and attachments.
- Support search and filtering within authorized matters only.

### 5.5 Command Center

**Purpose:** Provide an actionable operational view across authorized records.

Requirements:

- Show approaching deadlines, overdue work, unassigned tasks, escalations, and items awaiting approval.
- Show missing data, stale verification, unverified information, and records with incomplete provenance.
- Distinguish alert reason, severity, linked record, owner, due date/age, and next action.
- Allow users to acknowledge, assign, filter, and navigate to the source record. Acknowledgment must not alter legal status or dismiss the underlying data issue.
- Provide portfolio-level summaries by product, jurisdiction, matter type/status, deadline status, verification status, and protection type, subject to access controls.
- Let users drill from aggregate counts to authorized underlying records and export only permitted data.
- Make thresholds, saved views, and alert routing configurable after customer validation.

#### v1 backend queue behavior

The Command Center backend exposes read-only verification, deadline, and unassigned-task queues, plus a summary. The verification queue includes current, non-superseded patent status, patent term, and protection observations; it excludes rejected and superseded observations. Its reason codes are `UNVERIFIED`, `PENDING_REVIEW`, and `STALE_VERIFICATION`. A verified observation is stale only when its UTC verification calendar date is strictly earlier than the current UTC date minus the configured staleness window (default 90 days). A verified observation with no `verified_at` is not classified as stale and is omitted from this queue because no supported reason applies.

The deadline queue includes only `OPEN` deadlines. `OVERDUE` means `due_date` is before the current UTC date. `APPROACHING` includes dates from today through today plus the configured warning window (default 14 days), inclusive. Comparisons use UTC calendar dates only and make no business-day, holiday, legal-calendar, or timezone adjustments. The unassigned-task queue includes `OPEN`, `IN_PROGRESS`, and `BLOCKED` tasks with no `ACTIVE` task-assignee row; rows whose only assignee rows are `REMOVED` remain included under reason `UNASSIGNED`.

Severity is `HIGH` for `OVERDUE`, `MEDIUM` for `APPROACHING` and `STALE_VERIFICATION`, and `LOW` for `UNVERIFIED`, `PENDING_REVIEW`, and `UNASSIGNED`. Each queue and its summary counts are filtered by the caller's existing `READ` scope in SQL before pagination. Patent and protection observations require their own global or authorized portfolio resource scope; a matter grant alone does not authorize those observations. Task and deadline access continues to require authorization for every populated context. Summary totals and reason counts cover the complete filtered result sets and do not change with page selection. Responses identify their UTC date basis and the summary reports its `asOf` timestamp and configured thresholds.

## 6. Cross-module relationships and core domain rules

- Products may link to patent records, protection records, and legal matters; each link is an operational association and does not establish legal coverage.
- Patent records may be grouped into families and linked through typed relationships. Family membership does not imply identical status or dates across jurisdictions.
- Protection Timeline entries may reference products, patents, jurisdictions, sources, and review matters. Patent expiry and regulatory exclusivity remain separate records.
- Legal Matters may reference multiple products, patents, jurisdictions, firms, documents, tasks, and deadlines.
- Command Center presents derived work queues from the other modules; it does not become the authoritative source for legal facts.
- Dates and status observations must retain source and verification context. Corrections should create history rather than erase prior values.
- Jurisdiction-specific rules must be traceable to a reliable source and effective date. Rules and calculations require qualified review before operational use.
- Legal conclusions and launch decisions remain under qualified professional control.

## 7. Detailed workflows

### 7.1 Add and verify a patent record

1. An authorized portfolio user creates an application or granted-patent record and selects jurisdiction.
2. The user enters known identifiers, dates, status, owner/applicant, and source references.
3. The system identifies missing customer-required fields and marks the record unverified or partially verified as applicable.
4. An analyst or reviewer checks sources, records verification date and source, and confirms or corrects values.
5. Corrections retain prior values and audit details. The record appears in Command Center if required information remains missing, stale, or unverified.

### 7.2 Build a patent family

1. An authorized user creates or selects a family.
2. The user links applications/grants using typed relationships such as priority, PCT, national phase, continuation, or divisional.
3. The user records the evidence/source for each relationship and submits uncertain links for review.
4. Reviewers confirm, correct, or reject proposed links. Each decision is attributable and retained.
5. Family views show member records and jurisdiction-specific status separately.

### 7.3 Review a country protection timeline

1. A user selects a product and jurisdiction.
2. IPGUARD displays the distinct protection mechanisms supported for the selected jurisdiction. The initial US release may include US regulatory exclusivity; European SPC records are future scope.
3. Every entry shows source, date type, effective date if known, verification state, and any estimation caveat.
4. The user identifies a potential planning milestone and opens or links a professional review matter.
5. Any legal review outcome is recorded by an authorized qualified professional; IPGUARD does not issue launch clearance.

### 7.4 Coordinate a legal matter with external counsel

1. Legal operations creates a matter, sets type/jurisdiction, assigns an internal owner, and links relevant products/patents.
2. The owner grants matter-specific firm and user access and records scope and dates.
3. The team adds tasks, internal target dates, verified external deadlines, required approvals, and escalation paths.
4. Internal users and counsel exchange permitted documents and chronological updates.
5. The matter owner reviews submissions, records approvals/decisions, and closes or changes the matter status with history preserved.

### 7.5 Resolve a Command Center alert

1. A user filters the queue by alert type, jurisdiction, product, owner, or date.
2. The user opens the underlying record and reviews the reason, source, and history.
3. The user assigns follow-up or updates/verifies the source record; acknowledgment alone does not resolve the issue.
4. The system recomputes the alert state from the underlying data and retains the event history.

## 8. User stories and acceptance criteria

### Patent record provenance

**Story:** As a Patent Portfolio Manager, I want to record the source and verification date for a jurisdiction-specific status so that colleagues can assess its reliability.

**Acceptance criteria:**

- A status observation can be saved with jurisdiction, observed status, source reference, observation date, and verification state.
- A user can see who entered or verified it and when.
- Replacing the current observation retains the previous observation in history.
- An unverified observation is visibly distinguishable from a verified one.

### Separate protection mechanisms

**Story:** As an IP Head, I want patent expiry and regulatory exclusivity shown separately so that portfolio planning does not confuse distinct mechanisms.

**Acceptance criteria:**

- Patent and exclusivity entries have distinct types and are independently stored and displayed.
- A product/jurisdiction timeline can show both entries without merging dates.
- Any potential market-entry milestone is labeled for professional review and does not show a launch-clearance decision.

### Scoped counsel collaboration

**Story:** As Legal Operations, I want to grant an external firm access to only its assigned matters so that counsel can collaborate without seeing unrelated work.

**Acceptance criteria:**

- An authorized user can grant and revoke access at the configured matter/user scope.
- A counsel user can access assigned matter content and tasks only.
- Attempts to access an unassigned matter or document are denied and logged.
- Access changes record actor and timestamp.

### Deadline operations

**Story:** As an IP Analyst, I want upcoming and overdue deadlines shown with owners so that follow-up can be assigned and tracked.

**Acceptance criteria:**

- Deadline items show type, linked record, jurisdiction, due date, owner, and status.
- Overdue and approaching items can be filtered and assigned.
- Updates to due date, owner, or completion state are audit logged.
- Customer-configured alert windows are applied consistently and are visible to administrators.

### Product-patent association

**Story:** As an analyst, I want to associate a product with a patent for portfolio organization without implying legal coverage.

**Acceptance criteria:**

- The relationship is labeled as an association.
- The relationship can include rationale/source and review state.
- No user-facing label describes the association alone as proof of coverage, infringement, or launch restriction.

## 9. Non-functional requirements

The following are initial requirements; numerical service levels and retention values need customer and architecture decisions.

- **Architecture and deployment (decided):** Modular monolith, deployed single-tenant and on-premises. Each pharmaceutical company has an independent installation and MySQL database; IPGUARD separately hosts its demo installation. Stack: Java 21, Spring Boot 3.x, React/TypeScript, Material UI, MySQL 8.4, Spring Data JPA/Hibernate, Flyway, Maven, Docker Compose, and OpenAPI. Proposed test tools: JUnit 5, Mockito, Testcontainers, Vitest, and Playwright. No distributed infrastructure is justified by current requirements. Do not add company_id/tenant_id fields or multi-tenant runtime behavior in v1. Environment-specific settings, database credentials, and storage paths must be externally configurable. Keep deployment/configuration boundaries portable enough to support a possible later SaaS migration without implementing that migration or multi-tenancy now.
- **Authentication:** Spring Security local accounts with BCrypt password hashes. Nullable `identity_issuer` and `identity_subject` support future OIDC linking. This changes the earlier OIDC-only/no-local-password direction because a working login is achievable within the certificate timeline. Session or JWT is an implementation choice.
- **Security:** Enforce server-side authorization on every record and document operation; scope external accounts; use least privilege; protect credentials and secrets.
- **Data integrity:** Validate identifiers, dates, relationships, and state transitions; prevent silent overwrites; preserve historical values and provenance; use transactional updates where consistency requires them.
- **Auditability:** Append an audit_event in the same transaction as each material change, including actor, timestamp, action, entity, and relevant before/after values. Application code never updates or deletes audit rows. Stronger tamper evidence and retention policy are future work.
- **Privacy/confidentiality:** Support matter/document classification and controlled access. Data residency, personal data scope, retention, legal hold, and deletion requirements are TBD.
- **Availability/recovery:** Define availability target, backup frequency, recovery point objective, recovery time objective, and disaster-recovery process before production.
- **Performance/scalability:** Support portfolio search, filtered lists, dashboards, and timeline views at customer-defined scale. Record target portfolio size and response-time objectives during discovery.
- **Accessibility/usability:** Web interface should support keyboard navigation, clear status labels, and accessible contrast; formal conformance target TBD.
- **Interoperability:** OpenAPI documentation for approved APIs. Import/export formats and integrations are not assumed until source systems are selected.
- **Observability:** Operational logs and metrics must not expose confidential legal content unnecessarily; define alerting and retention with security architecture.
- **Time/date handling:** Store unambiguous timestamps and jurisdiction-aware dates; display the relevant local context. Rules for date-only deadlines, time zones, and non-business-day adjustments require domain validation.

## 10. Security and access-control expectations

- V1 serves one pharmaceutical company per independent installation; do not implement tenant identifiers or shared multi-tenant hosting. Enforce authorization within that installation, including scoped external counsel access.
- Apply role-based permissions with additional scope by portfolio, matter, document, and potentially jurisdiction.
- Enforce authorization in backend services and APIs, not only in the frontend.
- Restrict counsel accounts to explicitly assigned matters and permitted documents; support timely revocation.
- Matter access is the union of an applicable global grant, an active grant for that matter, and a portfolio grant when the matter is linked through `matter_product` or `matter_patent` to that portfolio. Matter owners and participant rows do not grant access by themselves.
- Detail or mutation requests for inaccessible or nonexistent protected records return the same forbidden response and write an `ACCESS_DENIED` audit event with the requested target, actor, and reason. List queries filter inaccessible records in the database.
- Separate administrative configuration from legal review and approval authority.
- Use local BCrypt accounts and Spring Security in v1; OIDC linking fields are reserved. MFA and external identity providers are later decisions.
- Log access grants, revocations, denied access events, exports, approvals, and material changes according to policy.
- Define export controls, watermarking, download restrictions, and document retention based on customer confidentiality needs.

## 11. Audit and data provenance requirements

For each material fact or derived value, retain as applicable:

- Source organization/system, reference/URL or document, and source type.
- Date retrieved/observed, effective date, and date verified (these are distinct fields).
- Protection Timeline observation selection has no `effective_date` column in `protection_observation`; order candidates by `observed_at` descending, then `recorded_at` descending, then `protection_observation_id` descending.
- Person or process that entered, imported, verified, corrected, or superseded the value.
- Verification state and reviewer notes; confidence vocabulary requires definition.
- Prior values and relationship changes, including actor and timestamp.
- For a calculated or estimated value: input values, rule/source version, calculation timestamp, and any caveat.

Verification states are `UNVERIFIED`, `PENDING_REVIEW`, `VERIFIED`, and `REJECTED`. The configurable default staleness window is initially 90 days. The latest appropriately verified observation is the newest non-superseded observation meeting the selected verification threshold, ordered by observed time descending, effective date descending (NULL last), recorded time descending, then stable key descending. Show unresolved competing observations as conflicts. If no observation meets threshold, show the newest current observation with its actual non-verified state.

Users must be able to navigate from a displayed legal fact to its provenance and history, subject to access controls. Automated imports, if later introduced, must preserve source identity and import run details.

## 12. Reporting and dashboard requirements

Initial reporting needs:

- Upcoming, overdue, unassigned, and escalated deadlines by owner, matter, product, and jurisdiction.
- Portfolio coverage and record counts by jurisdiction, family, status, and owner.
- Missing, stale, unverified, and provenance-incomplete records.
- Product-level and jurisdiction-level protection timeline views separating patents from regulatory exclusivity; future jurisdiction support may include SPCs.
- Legal matter workload by status, matter type, responsible team, firm, and due-date range.
- Executive summaries with drill-down restricted to the viewer's access.

Reports must expose “as of” time and relevant filters. Export formats, scheduled reports, data masking, and approved audience are TBD. Dashboard totals must reconcile to accessible underlying records and must not imply legal conclusions.

## 13. MVP scope

Recommended MVP for validation:

- User, role, and scoped access foundations for internal users and invited external counsel.
- Product registry with configurable attributes and operational associations.
- Manual patent and application records, family membership, typed relationship records, and source-backed verification.
- Manual patent and US regulatory exclusivity timeline records with distinct protection types and clear professional-review caveats.
- Legal matters, firms, matter-scoped documents, tasks, deadlines, correspondence/event log, and basic approvals.
- Command Center queues for deadlines, missing data, stale checks, unverified records, and pending tasks.
- Audit history, provenance display, basic filters, and operational dashboards.
- Initial jurisdiction templates and workflows for the United States, to be confirmed by legal/domain discovery. Future European scope must be decomposed into the relevant countries, offices, and legal regimes before implementation.

MVP excludes automated legal-rule calculations and launch decisions. External data acquisition/ingestion is excluded until sources, licenses, reliability, and update rights are validated.

## 14. Out of scope

- Autonomous legal opinions, infringement/coverage determinations, freedom-to-operate conclusions, or launch clearance.
- Treating patent expiry as automatic generic launch permission.
- Automated filing, prosecution, litigation, or regulatory submissions to authorities.
- Unvalidated legal deadline or exclusivity calculators.
- Broad regulatory submission/lifecycle management beyond validated protection/exclusivity data.
- Microservices, Kafka, Kubernetes, Redis, Elasticsearch, or other infrastructure without a demonstrated requirement.
- Replacing law-firm docketing systems or customer ERP/PLM/Regulatory systems in the MVP.
- Unapproved external data scraping or redistribution.

## 15. Risks, assumptions, and dependencies

### Decisions log and scope boundary

- **Decided:** v1 is US-only, single-customer on-premises, manually entered, with no tenant root/tenant columns. BIGINT auto-increment keys are used.
- **Changed decision:** local BCrypt accounts replace the earlier OIDC-only/no-local-password direction; nullable OIDC issuer/subject fields preserve a future linking path.
- **Decided:** six fixed roles (ADMIN, IP_MANAGER, IP_ANALYST, LEGAL_REVIEWER, COUNSEL, EXEC_VIEWER), additive global/portfolio/matter scopes; one matter owner plus participants.
- **Decided:** configurable 90-day verification staleness default; append-only observations and audit events; local filesystem documents with SHA-256 immutable versions.
- **Assumed:** English UI, manual source references, no legal conclusions, and no launch clearance.
- **Illustrative pending qualified review:** US status codes and US regulatory exclusivity types. No legal duration or rule is encoded.
- **Out of scope:** Europe/SPCs, data licensing/integrations, business-day/holiday calculations, certifications, RPO/RTO, scale commitments, retention/legal hold, ethical screens, e-signature, counsel portal depth, scheduled reports, bulk migration, formal accessibility target, and external identity/MFA.

### Risks

- Incomplete, inconsistent, delayed, or differently defined public and licensed data can create misleading portfolio views.
- Incorrect family links, dates, or status may affect planning; verification and provenance are essential.
- Future European expansion spans multiple jurisdictions and institutions; a single European rule or status model may be misleading.
- External counsel and internal teams may have different confidentiality and workflow expectations.
- Date calculation and deadline rules can vary by jurisdiction, event type, and procedural context.
- Product-patent association can be mistaken for legal coverage unless consistently labeled.
- Source licenses, data protection, retention, and cross-border hosting may constrain architecture and operations.

### Assumptions requiring confirmation

- Indian generic manufacturers are the initial customer segment, and the United States is the sole geographic focus for the first release.
- Initial source data may be entered and verified manually; no source feed is yet selected.
- Customers may configure alert thresholds and retention policy; v1 role keys and required product fields are fixed here.
- The system is an operational workspace and intelligence aid, not legal advice or a system of record for court/authority filings.
- A modular monolith meets initial scale and integration needs.

### Dependencies

- Legal/domain experts to validate field definitions, jurisdiction taxonomy, status vocabularies, relationship types, and workflow terminology.
- Future-market discovery to select European countries and define their operational workflows before expansion.
- Source providers, licensing terms, and data refresh policies before integration or calculation work.
- Security, privacy, hosting, identity, backup, and retention decisions.
- Product decisions on imports, exports, integrations, and migration from current tools.

## 16. Future enhancement possibilities

Subject to discovery and validation: licensed patent-office and regulatory data integrations; monitored source changes; configurable jurisdiction rules with versioned effective dates; customer-system imports; advanced portfolio analytics; configurable approval workflows; counsel portals and secure messaging; reporting exports and scheduled reports; multilingual/localized date displays; and API integrations. Each addition must preserve source traceability and professional control.

## 17. Planning and acceptance principles

- Every feature touching legal facts must identify its source, verification state, and history behavior.
- Every generated milestone must explain whether it is a reported date, user-entered date, or calculated estimate.
- Each workflow must specify authorized actor, record scope, required fields, state transitions, audit events, and failure handling before implementation.
- Legal/domain review is required before adopting jurisdiction-specific rules or labels.
- The next planning stage should convert this PRD into a validated domain model and workflow specification for US workflows, with representative Indian generic manufacturer users and counsel. Treat other jurisdictions as future expansion.
