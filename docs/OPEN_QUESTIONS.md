# IPGUARD Open Questions and Decisions

**Status:** MVP structural decisions recorded; discovery backlog remains for production/customer validation
**Purpose:** Distinguish decided migration/sprint requirements from assumptions and later concerns. `RESOLVED` cites an existing PRD/ER section; `DECIDED` is recorded in the decision log; `ASSUMED` is a one-line working assumption; `OUT OF SCOPE` is deferred from this US-only certificate MVP.

## Decision log

| Original question | Decision | Rationale | Updated document |
|---|---|---|---|
| Which company structures must be supported? | One customer per independent installation; no tenant root or company IDs. | Matches deployment and timeline. | PRD §9, ER §§1,3 |
| Which identity model and roles are required? | Local BCrypt accounts; nullable OIDC issuer/subject; six fixed roles, additive scoped grants. This changes the earlier OIDC/no-local-password direction. | A working login is achievable without external identity setup. | PRD §§4,10; ER §§1,3,5 |
| What are the primary keys? | BIGINT auto-increment. | Simple and sufficient for single-installation MVP. | ER §1,3 |
| What verification vocabulary/staleness applies? | Four verification states; configurable 90-day default. | Clear implementation baseline without hard-coding law. | PRD §11; ER §1,3 |
| How is the latest appropriately verified observation selected? | Newest non-superseded row meeting threshold; observed time descending, then effective date, recorded time, PK; unresolved competing rows are displayed as conflicts. | Deterministic and testable while preserving conflict evidence. | PRD §11; ER §1 |
| What legal status and protection types seed v1? | Small illustrative US status and US exclusivity lists, explicitly requiring review; no legal duration/rule asserted. | Enables UI/schema work without inventing law. | ER §4 |
| What defines patent identity and duplicate handling? | Jurisdiction + normalized identifier + record kind; flag duplicates/corrections/reissues for review; no auto-merge. | Avoids destructive identity inference. | PRD §5.2; ER §1,3 |
| What direction do patent relationships use? | Child/source -> parent/target for priority, PCT, national phase, continuation, divisional. | Consistent traversal convention; no legal conclusion. | PRD §5.2; ER §1 |
| How many matter owners? | One required owner FK, with additional users/firms represented as participants. | Simpler assignment model; resolves PRD/ER conflict. | PRD §5.4; ER §3 |
| What are matter/task/deadline/approval states? | Explicit compact states and transitions in ER §4; approvals are ordered steps; notifications in-app only. | Enough to implement MVP workflow. | PRD §§5.4,7; ER §4 |
| Where are documents stored? | Configurable local filesystem; immutable versions with SHA-256 metadata; no object storage. | Fits on-premises MVP. | PRD §9; ER §3 |
| Which product fields are required? | `product_code` and `name`; all other product attributes optional. | Keeps entry achievable before customer-specific validation. | PRD §5.1; ER §3 |
| How is audit history protected? | Append-only audit event in the same transaction; application does not update/delete it. Stronger tamper evidence later. | Operational audit baseline; avoid claiming immutable infrastructure. | PRD §11; ER §3 |
| What exact disclaimer appears? | “Planning information only — not legal advice or launch clearance. Patent expiry, regulatory exclusivity, and product associations do not establish a right to launch. Obtain qualified legal review.” Show on protection timeline, milestone/expiry displays, product-patent association views, and exports. | Prevents milestone/association display from being mistaken for clearance. | PRD §§5.3,8; ER §1 |
| How are patent-family memberships reviewed and retained? | A patent may belong to multiple families. Memberships start `PENDING_REVIEW` and may transition only to `CONFIRMED` or `REJECTED`; decisions require the existing `VERIFY` permission and are audited with the actor. No family delete or archival endpoint is provided. V2 lacks a review-state CHECK and permits direct deletion of an empty family, so these database-level invariants are not protected from direct SQL; no migration was added. | Implements the approved Group B decisions within V1–V3. | Group B implementation; V2 `patent_family` and `patent_family_member` |

## Tagged question backlog

Question text is retained from the discovery backlog; each has exactly one status and a short rationale.

### Business and customer

1. **[ASSUMED]** Which customer segment is first: large Indian generics, mid-sized manufacturers, contract development/manufacturing organizations, or another group? — Assume Indian generic manufacturers for the certificate MVP; validate with customer discovery.
2. **[ASSUMED]** Which roles are buyer, daily user, legal approver, security approver, and budget owner? — Use the persona-to-role map in PRD §4 pending actual customer interviews.
3. **[RESOLVED: PRD §9; ER §1]** Which company structures must be supported: one company, multiple subsidiaries, multiple business units, or multiple client portfolios managed by counsel? — One customer installation; internal portfolios and matter-scoped counsel.
4. **[ASSUMED]** Is IPGUARD intended to become an authoritative operational system of record, a coordination layer, or an analytics layer alongside existing docketing tools? — Treat as an operational coordination workspace, not authority filing system.
5. **[OUT OF SCOPE]** What measurable outcomes and baselines define MVP success? — Customer-specific baseline gathering is outside schema/sprint blockers.
6. **[ASSUMED]** Which languages, currencies, date formats, and time zones are required for the first release? — English, USD display when needed, and user/jurisdiction-aware date display; detailed localization later.

### Jurisdiction and legal domain

1. **[OUT OF SCOPE]** Which US patent, court, and regulatory authorities and record types are in the first release? Which sources are authoritative for each type? — Manual source references only; authority-by-field requires qualified review.
2. **[DECIDED]** Which types of patent rights and records are in scope per jurisdiction (for example, applications, grants, supplementary records, national validations, or other rights)? Domain experts must approve terminology. — US application and grant records in v1; terminology still requires legal/domain approval. See decision log.
3. **[DECIDED]** What status vocabulary and legal event taxonomy should be used in each jurisdiction, and which source is authoritative for each field? — Illustrative US status seed only, legal review required; source provenance stored per observation.
4. **[DECIDED]** Which date types must be captured, and which are source-reported versus user-entered versus derived? How should uncertain, corrected, extended, or disputed dates be represented? — Store source/effective/observed/recorded dates separately; corrections supersede; no derived date calculation in v1.
5. **[OUT OF SCOPE]** Which rules govern business-day adjustments, time zones, holidays, grace periods, and deadline reminders for each supported deadline type? What qualified reviewer validates each rule? — No automated deadline calculation or business-day adjustment in MVP.
6. **[DECIDED]** Which US regulatory exclusivity types are required, what authority/source will supply them, and what fields/effective dates must be retained? — Illustrative generic US exclusivity type seed only; source, status, date semantics retained; legal review required.
7. **[OUT OF SCOPE]** If European expansion is pursued later, which SPC data is needed for the selected countries, and how should national differences, extensions, status changes, and source conflicts be represented? — Europe/SPC excluded from v1.
8. **[OUT OF SCOPE]** Are any other protections required in MVP? If so, identify jurisdiction, legal basis, reliable data source, effective-date model, and reviewer. — No additional protection mechanism enters v1 without qualified review.
9. **[DECIDED]** What exact language must communicate that a potential market-entry milestone is not launch permission? Who approves labels and disclaimers? — Use exact label in decision log; customer legal approval is a production assumption, not a migration blocker.
10. **[OUT OF SCOPE]** Which users are qualified to verify records, approve legal conclusions, and record launch-related decisions? What evidence of qualification or organizational role is required? — Qualification proof is an organization policy; IPGUARD records actor and role but does not certify qualifications.

### Data sources and provenance

1. **[OUT OF SCOPE]** Which patent office, court, regulator, and licensed commercial sources may be used? What are the source terms, update frequency, coverage, identifiers, and redistribution rights? — No licensed integrations or redistribution in MVP.
2. **[DECIDED]** Are links to source pages sufficient, or must source documents, snapshots, and retrieval evidence be retained? — Store citation/URL/retrieval metadata; document evidence can be uploaded as a version; snapshots depend on rights and are later.
3. **[DECIDED]** How should conflicting source values be displayed and resolved? Can there be multiple concurrent observations? — Keep concurrent rows, flag unresolved conflicts, and preserve corrections through supersession.
4. **[DECIDED]** What does “verified” mean for each record type, who may verify, and how often does verification become stale? — Use verification states and role permissions; configurable 90-day default, customer/legal source process still to be validated.
5. **[DECIDED]** What staleness windows and deadline warning windows are useful by record/deadline type? — Configurable default 90 days for verification; warning windows configurable; no legal deadline rules.
6. **[OUT OF SCOPE]** Are bulk imports required for MVP? If yes, define source formats, mapping, validation, error correction, and audit requirements. — Manual entry only.
7. **[DECIDED]** Should source references be first-class records with retrieval timestamp, URL, document hash, and access/license metadata? — First-class source_reference includes retrieval, URI, citation, optional hash; license metadata/rights workflow later.

### Workflow and matter management

1. **[DECIDED]** Which matter types and states are mandatory at launch, and what are their allowed state transitions? — Types and compact states/transitions are specified in ER §4.
2. **[ASSUMED]** How do teams handle litigation, oppositions, Paragraph IV matters, and office actions today? Which workflows differ by jurisdiction? — Use a common matter/task/document chronology workflow; customer-specific workflow mapping later.
3. **[DECIDED]** What task types, priority levels, escalation rules, reminder channels, and approval chains are required? — Basic task priority/status; in-app notices; no automated escalation rules; ordered minimal approval steps.
4. **[DECIDED]** How should externally imposed deadlines be distinguished from internal target dates, and who can mark a deadline legally verified? — Store origin and verification state separately; Legal Reviewer/IP Manager grants may verify.
5. **[OUT OF SCOPE]** Can multiple law firms work on one matter? How are lead and supporting firms designated, and what conflicts or ethical screens are required? — Participants can include multiple firms; ethical screens and conflict workflow are excluded.
6. **[OUT OF SCOPE]** What counsel portal functions are required: upload-only, task updates, messaging, document review, or full matter collaboration? — No dedicated portal in MVP; granted matter access supports basic records only.
7. **[OUT OF SCOPE]** What document versioning, privilege/confidentiality labels, legal hold, e-signature, and retention behavior is required? — Immutable versions and basic classification are in MVP; legal hold, e-signature, retention policy are later.
8. **[ASSUMED]** Which event types and communications must be captured in the matter chronology? — Generic event type, summary, source, actor, and optional document suffice for first sprint.
9. **[DECIDED]** What approval records are required, who may approve, and can an approval be revoked or superseded? — Ordered immutable actions; new request supersedes/reconsiders; approval is not launch clearance.

### Product and portfolio

1. **[DECIDED]** What is the product identity model: ingredient, formulation, strength, dosage form, route, brand, development code, country-specific product, or other dimensions? — Product code and name required; listed attributes optional strings.
2. **[DECIDED]** Which product attributes are mandatory, controlled vocabularies, or customer-specific extensions? — Only product_code/name required; no controlled vocabulary in v1.
3. **[ASSUMED]** How should product-patent association rationale and review be captured? Is there an existing internal process or terminology? — Optional rationale, source, and review state; association explicitly not coverage.
4. **[DECIDED]** What family definition and relationship types must be supported beyond priority, PCT, national phase, continuation, and divisional? — Only these five relationship types and internal family groupings in v1.
5. **[DECIDED]** Can an application belong to multiple families or have multiple priority claims? What evidence and review rules apply? — Permit multiple family memberships; review each membership through `PENDING_REVIEW -> CONFIRMED|REJECTED` using the existing `VERIFY` permission and attributable audit events. Family delete/archive behavior remains outside this decision; see the implementation limitation in the decision log.
6. **[DECIDED]** Which patent identifiers should be unique, and how should corrections, reissues, transfers, ownership changes, and duplicate records be handled? — Uniqueness key and review-only duplicate behavior specified in ER §1/§3.

### Security, operations, and platform

1. **[RESOLVED: PRD §9; ER §1]** Is deployment single-tenant, customer-hosted, or multi-tenant SaaS? What data residency constraints apply? — Single-customer on-prem installation per database; no v1 tenant columns.
2. **[DECIDED]** Which identity provider, SSO, MFA, user provisioning, and deprovisioning standards are required? — Local accounts with BCrypt; no SSO/MFA in MVP; nullable OIDC mapping fields retained.
3. **[DECIDED]** What is the definitive permission matrix by role, portfolio, matter, document classification, and action? — Fixed role/action matrix and additive scopes documented in PRD §4 and ER §5.
4. **[OUT OF SCOPE]** What security certifications, threat model, encryption standards, penetration testing, incident response, and audit retention are required? — Production security program decisions exceed certificate MVP.
5. **[OUT OF SCOPE]** What availability target, backup cadence, RPO, RTO, support hours, and maintenance windows are expected? — Operational/service commitments later.
6. **[OUT OF SCOPE]** What portfolio sizes, concurrent users, document volumes, and search/report response times must be supported? — Scale qualification later; no speculative infrastructure.
7. **[OUT OF SCOPE]** What data retention, archival, deletion, legal hold, export, and customer offboarding policies apply? — Retention/legal hold policy deferred; business rows soft-archived where appropriate.
8. **[OUT OF SCOPE]** Which accessibility conformance target is required? — Formal conformance target deferred; basic keyboard/contrast usability remains a product quality expectation.
9. **[OUT OF SCOPE]** Which exports, APIs, and integrations (docketing, ERP, PLM, regulatory, document management, email/calendar) are MVP requirements? — No integrations in MVP; only basic authorized export capability if implemented.
10. **[ASSUMED]** What monitoring is permitted for sensitive legal content, and what operational telemetry must be retained? — Do not log document contents; operational policy to be confirmed before production.

### Reporting and adoption

1. **[ASSUMED]** Which dashboards are required for each persona, and what definitions should portfolio-level metrics use? — Command Center queues described in PRD; detailed metric definitions later.
2. **[DECIDED]** What constitutes approaching, overdue, stale, incomplete, and high priority? — Overdue derives from due date/status; stale uses configured 90-day verification baseline; warning and priority thresholds configurable.
3. **[DECIDED]** Who may export which data, and are watermarking or approval controls required? — Export follows read scope and role matrix; watermark/approval controls later.
4. **[OUT OF SCOPE]** Are scheduled reports, notifications, or subscriptions required? Through which channels? — Scheduled reports/subscriptions excluded; notifications in-app only.
5. **[OUT OF SCOPE]** What migration and onboarding support is expected for spreadsheets and incumbent systems? — Bulk migration excluded; manual entry for MVP.

## Remaining genuinely open questions

- Customer-specific success baselines and persona validation remain open, but do not block the first migration.
- Qualified US legal/domain review must validate illustrative status/exclusivity labels, field semantics, source authority, and disclaimer before production use; it does not block the schema migration.
- Source licensing and authority-by-field remain open; the v1 is manual-entry and stores provenance without selecting an integrated provider.
- Production security/retention/backup/accessibility policy remains open and outside the certificate sprint.

## Migration blockers

None. ER_DIAGRAM.md specifies keys, columns, nullability, FKs, checks, indexes, uniqueness, and delete behavior sufficiently to write the first Flyway migration. Legal vocabulary review is required before operational use, not before schema creation.
