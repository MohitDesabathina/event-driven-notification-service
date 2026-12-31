# Development notes

GitHub records December 30, 2026 (UTC) as the creation date of this repository. Earlier commit dates include reconstructed milestones and cannot establish the original development timeline.

Earlier work logs refer to “Agent 2.” The [documentation change](https://github.com/MohitDesabathina/event-driven-notification-service/commit/fc4c571f13573b52c9e98bd4e771524055a8bfa0) preserves the original wording in its diff. That label does not identify the author of individual code changes.

OpenAI Codex assisted with documentation and CI configuration. See the [workflow](.github/workflows/ci.yml) for the checks it runs and [GitHub Actions](https://github.com/MohitDesabathina/event-driven-notification-service/actions/workflows/ci.yml) for results by commit. The [benchmark notes](BENCHMARK.md) describe the available measurements.

## Historical log

The entries below retain the original build notes. Pending tasks, local paths and packaging results reflect those runs. Some referenced files are outside this repository. Follow the [README](README.md) for current instructions.

# IMPLEMENTING | New app. Approval row inspected. Next verify core workflow.
Bootstrap Maven package -DskipTests exit 0 6.981s evidence/bootstrap.log. Added H2, OIDC, Kafka dispatch and routing rules. Next compile and test.
Maven -B -ntp -Dfull=true verify 7 passed exit 0 25.081s evidence/full.log. Kafka checkpoint cleanup AccessDeniedException. OSV 237 JARs 3 flags. Next verify PKCE and restart.
probe.ps1 without UI exit 0 in 34.504 and 19.311s with real OIDC discovery, unauthenticated export rejection, loopback PKCE exchange, scoped export, 4 deliveries and 2 dead letters. Next repackage UI and inspect.
setup.bat clean online .runtime/online-70931/online.log 667 hashes exit 0 44.242s. Repackaged probe.ps1 -Capture target 21.977 and 16.232s exit 0 including LoginCheck.java. cache-test.ps1 rejected missing and modified artifacts. setup.bat offline exit 0. Both themes visually inspected. node ../../.tools-reverse/keyboard28.cjs exit 0 evidence/key.log. Next clean release.
 
## VERIFYING | independent audit pending
Fast 5 enabled passed. Full 7 passed. Both launcher runs passed scoped PKCE workflow and preserved 12 attempts. Kafka temporary cleanup AccessDeniedException in full.log. ZIP entries compared to manifest.
Windows Lite via pwsh -NoProfile -File release.ps1 in .release/89c10db/Test é. Live STATUS updated after packaging. See FAANG-REVIEW-DRAFT.md for limitations.
setup .\setup.bat offline exit=0 seconds=23.1612057
fast .\verify.bat fast exit=0 seconds=11.940554
full .\verify.bat full exit=0 seconds=18.2365242
launcher powershell -NoProfile -ExecutionPolicy Bypass -File probe.ps1 -Capture target exit=0 seconds=36.1234216
Both ZIPs SHA-256 B3635E4331409BF43B185ACF354820F265C3F3595F56A6F8E1E29F2FE0328164
Unchanged source manifest SHA-256 F3D92374D6C027C085506BEE081EBEDC2BB50148EABD90228998DC2FFD18A204
The original ZIPs and TRANSFER.sha256 predate these changes.
