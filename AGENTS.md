# Repository instructions

## Product knowledge (Tingjun Workspace only)

- Before working on positioning, feature or UX decisions, or public messaging, read `design/products/smb-share/PRODUCT.md` at the Workspace root. Skip this section if the file is absent. Keep the file local to the Workspace.
- When the user confirms, revises or rules out a lasting product choice, proactively update the file within the current write scope. Leave it untouched during read-only work or preliminary discussion. Check for missed decisions before delivery.
- Fold corrections and their stated reasons into existing guidance. Replace outdated decisions and distinguish agreed goals from verified behavior. Omit tentative ideas, one-off requests, temporary permissions and sensitive data.

## Repository workflow and branch protection

- Before local changes, confirm the GitHub default branch (currently `main`) and fetch it. Keep the primary checkout read-only. Reuse the matching worktree or create an isolated one on a new `codex/` branch from that base.
- In Tingjun Workspace, first read the control plane's `AGENTS.md` beside `sources/` and `worktrees/` for Task admission and permissions. Without a Task, use an intake worktree with one owner. Keep it under intake ownership if a Task is registered later. For Task worktrees, use an active Session, acknowledge the current Context revision and hold the unique writer claim.
- All changes to the GitHub default branch must go through a PR. Direct pushes, force pushes and deletion of that branch are prohibited. Administrators and apps have no bypass. Never use `--admin`, disable protection or add a bypass actor to land a change.
- Only squash merging is allowed. Inspect the final diff, current head, review threads and actual verification results before an authorized merge. Resolve all review conversations and address substantive findings; zero mandatory approvals supports the single-maintainer workflow. Merge with `gh pr merge <PR> --squash --match-head-commit <verified-full-head-SHA>` and verify the merged state afterward.
- Keep `delete_branch_on_merge = true` and verify that GitHub automatically removes the merged PR's remote task branch when eligible. Do not use `--delete-branch`, which also removes the local branch. In Tingjun Workspace, release only the intake ownership or Task writer claim at completion. Retain the local branch and worktree for separate archiving.
- The default-branch ruleset declaration is [`.github/rulesets/default-branch.json`](.github/rulesets/default-branch.json); repository merge and deletion settings are declared in [`.github/repository-settings.json`](.github/repository-settings.json). These files do not apply themselves. After an authorized configuration update, read back the GitHub repository settings, effective rules and any classic branch protection. Protect the actual default branch rather than assuming it is named `main`.
- Keep CI aligned with the minimal checks documented below. Workflow or required-check changes need explicit task authorization; preserve app bindings and strictness unless that change is authorized. Existing stronger protections and immutable release tags remain in force. An empty or legitimately path-filtered checks list does not prove application tests passed; report the checks actually run and mark unavailable verification `UNVERIFIED`. Follow this repository's existing verification requirements and use proportionate document/configuration checks for documentation changes.

## Continuous integration

- Keep one required Ubuntu `Android checks` job with JDK 17 and Android SDK 36. Reuse `./gradlew --no-daemon :app:testReleaseUnitTest :app:lintRelease :app:assembleRelease`.
- CI uses the existing development signing configuration only; it does not publish an APK, install on a phone or contact a real SMB server.
- Physical Android share flows, background transfers and server compatibility remain separate real-device acceptance.
