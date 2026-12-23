# AI usage statistics

## Codex records

There are 18 IPGUARD Codex project conversations. Model metadata reports gpt-6-luna across these threads. Reasoning-effort distribution: xhigh = 4; high = 3; medium = 8; low = 3.

Per-thread counts in [codex-token-usage.csv](codex-token-usage.csv) are from the latest cumulative token_count event found in local session logs. Totals across completed threads, excluding the active evidence-pack session:

- Input tokens: 212,135,380
- Cached input tokens, already included in input: 201,958,634
- Output tokens: 1,805,933
- Total tokens recorded: 213,941,313

The active evidence-pack thread’s latest snapshot reports 3,974,556 total tokens. It is provisional because the turn was active during capture.

These are model usage counters, not unique text length. Cached input is a subset of input and must not be added a second time. Reasoning output is retained as a separately reported source field.

## ChatGPT and unavailable metrics

There are 20 selected ChatGPT conversations. The connected history records turn times and visible messages but does not expose per-thread model, reasoning effort, or token usage. These values are marked unavailable rather than inferred. Account-wide usage limits are not project-specific and were not substituted.

## Counts and source checks

- Visible user message items: 784
- Visible assistant message items: 1108
- Tool, command, and file-change event records: 1761
- History-reader truncated message items: 2
- Redaction replacements in visible message text: 290

Turn-level timestamps are exact as exposed by the app. Message items inside a turn are ordered but do not have separate timestamps in the available records. See [codex-session-sources.csv](codex-session-sources.csv) for local log basenames, sizes and SHA-256 hashes. Raw logs are not included; only metadata and counters were extracted.
