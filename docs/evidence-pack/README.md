# IPGUARD evidence pack

Start with [AI_DEVELOPMENT_EVIDENCE.md](AI_DEVELOPMENT_EVIDENCE.md), then use [EVIDENCE_INDEX.md](EVIDENCE_INDEX.md) to navigate the detailed records.

Transcript archives are JSONL, with one visible user or assistant message per line. Records include source thread ID, title, turn start/completion timestamps, role, and a truncation flag. Example:

```python
import json
with open("conversation-transcripts-codex.jsonl", encoding="utf-8") as f:
    for line in f:
        item = json.loads(line)
        print(item["turnStartedAt"], item["role"], item["title"])
        print(item["text"])
```

The active evidence-pack turn has a labelled manual supplement for the current user request and four visible assistant commentary items not returned by the reader item window; exact item times are unavailable. Conversation text is redacted for likely secrets and personal identifiers. Internal reasoning, system/developer content, raw tool arguments/output bodies, and attachment contents are omitted. Check each record’s truncated field. ChatGPT model, effort and token metrics were unavailable in the connected history.

Codex token totals came from local session logs. Their file hashes are listed in [codex-session-sources.csv](codex-session-sources.csv); raw logs are not copied here. [git-history.txt](git-history.txt) contains captured commit metadata and changed-file names.

Captured 2026-12-23 19:19:03 UTC UTC; local date 2026-12-24 (Asia/Calcutta).
