# F016 Name conflict handling

| Field | Value |
| --- | --- |
| Release | v1.0 |
| Priority | P0 |
| Status | Implemented (background notification hook lands in F014) |
| Depends on | [F013 Transfer queue](F013-transfer-queue.md), [F015 Safe writes, resume and retry](F015-safe-resume.md) |
| Modules | `:transfer:engine`, `:feature:transfers` |
| Design screens | S15 |
| PRD reference | TRN-7 |

## Summary

Ask what to do when the destination name already exists.

## User story

As a user, I never want a file overwritten without my say.

## Scope

**In scope**

- Keep both, Replace, Skip, and apply to all

**Out of scope**

- Merging file contents

## User flow

1. A conflicting item pauses and asks.
2. Other items continue.

## Requirements

- **F016-R1** The "If a file exists" setting ([F019 Settings and privacy](F019-settings.md)) defaults to asking every time.
- **F016-R2** Never overwrite by default. The default choice is Keep both, named like "report (1).pdf".
- **F016-R3** "Apply to all conflicts" covers the rest of that batch.
- **F016-R4** In the background, hold the item and notify.

## Edge cases and errors

- The new name also exists: try the next number.
- A file clashes with a folder of the same name: offer only Keep both or Skip.

## Technical notes

- `TransferQueue.resolve`; the choice is stored on the item.

## Acceptance criteria

- [ ] **F016-A1** No existing file changes unless Replace was chosen
- [ ] **F016-A2** Apply to all resolves later clashes without asking
- [ ] **F016-A3** Uploads and downloads behave the same

## Open points

- File-versus-folder handling is a proposal.
