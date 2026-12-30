# F024 Pinned folders

| Field | Value |
| --- | --- |
| Release | v1.1 |
| Priority | P1 |
| Status | Draft |
| Depends on | [F006 Computer file browser](F006-computer-browser.md) |
| Modules | `:feature:browser`, `:data` |
| Design screens | Not designed |
| PRD reference | BRW-7 |

## Summary

Jump to favourite folders.

## User story

As a frequent user, I want my usual folders one tap away.

## Scope

**In scope**

- Pin, unpin and open computer folders

**Out of scope**

- Pinning files or phone folders

## User flow

1. Pin a folder from its menu; open it from the pinned list.

## Requirements

- **F024-R1** Pins are per computer and persist.
- **F024-R2** A pinned folder can be chosen as a destination.

## Edge cases and errors

- Pinned folder deleted or renamed: say so and offer to unpin.

## Technical notes

- New `pin` table by migration.

## Acceptance criteria

- [ ] **F024-A1** Pins survive restart
- [ ] **F024-A2** A missing folder is handled without a crash

## Open points

- Needs a screen design.
