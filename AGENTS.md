# Compose Preview IDE

Read README.md before changing the build or release boundary.

- Use `agent/...` branches and Conventional Commits. Open a PR; never auto-merge.
- Commits use the human identity Yuri Schimke <yuri@schimke.ee>, with no AI authorship trailers.
- Run `./gradlew ktfmtFormat` before committing Kotlin changes, then `./gradlew check buildPlugin`.
- Write unit tests as TestBalloon suites (`val FooTest by testSuite { … }`), asserting with `kotlin.test`.
  The version comes from compose-ui-builder's catalog. `integrationTest` stays on Jupiter. A `--tests`
  filter needs a wildcard on both sides, `'*FooTest*'`.
- Fetch main and check that the branch/PR has not merged immediately before every push.
- The editor and JVM host stay in compose-ui-builder. Do not copy their source into this repository.
- Keep the plugin ID and Compose/Skiko exclusions stable. The IDE supplies those runtime classes.
- The default source dependency must remain a full commit SHA. Release jobs must use that pin.

## Review guidelines

- **Do not report commit author, committer or `Co-authored-by:` findings.** Your review sandbox
  applies the pull request as a new commit under your own identity (`Codex <codex@openai.com>`),
  so any identity you read from a local `git log` is yours, not the author's. Attribution is
  enforced by the `No Agent Attribution` CI gate; leave it out of reviews entirely.
