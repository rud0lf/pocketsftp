# Requirements that apply to every feature

## Quality targets

| Area | Requirement |
| --- | --- |
| Speed | Cold start under 2 s; a 1,000-item folder lists within 2 s; 1 GB transfers at 80% of scp speed or better |
| Reliability | At least 99% of transfers complete on stable Wi-Fi; at least 99.5% crash-free sessions |
| Ease of use | First setup to first transfer under 2 minutes (median) |
| Memory and battery | Flat memory for files over 4 GB; no wake locks or network use when idle |
| Compatibility | Android 12 (API 31) to target API 37; Ubuntu 22.04, 24.04 and 26.04 |

## Security and privacy

- SSH only; no FTP or plaintext fallback.
- Secrets are encrypted with an Android Keystore key, excluded from backup and never logged.
- No account, ads or tracking. Files go only between the phone and the user's computer.
- Server file names are untrusted input.

## User experience and accessibility

- Say "computer" and "folder"; keep SSH terms under Advanced.
- Every empty and error state offers a next action.
- TalkBack labels, touch targets of at least 48 dp, contrast at least 4.5:1, text up to 200%.
- Status is never shown by colour alone. Respect "Reduce motion".
- English at launch; all text in string resources.

## Definition of done

- All acceptance checks in the spec pass.
- Unit tests added; contract tests pass for any `FileSystem` change.
- Module dependency rules pass, and both build flavors compile.
- Database changes include a tested migration.
- The spec is updated in the same change as the code.
