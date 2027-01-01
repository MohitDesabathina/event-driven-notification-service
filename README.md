# Local Dispatch · Event-Driven Notifications

A Java dispatcher routes synthetic events from an H2 outbox through Kafka to local inboxes. A stable event ID lets the consumer recognize a repeat delivery while each channel keeps its own retry state.

[Implementation](src/main/java/notice/Delivery.java) · [Tests](src/test/java/notice/RecoveryTest.java) · [Architecture](ARCHITECTURE.md) · [Benchmark](BENCHMARK.md) · [CI runs](https://github.com/MohitDesabathina/event-driven-notification-service/actions/workflows/ci.yml)

[Regression test](https://github.com/MohitDesabathina/event-driven-notification-service/blob/217e594e41c9b22488a18752e3a2be3eb1ac2862/src/test/java/notice/RecoveryTest.java#L40) · A four-thread pool handles 20 identical email retry requests. Only one creates a retry. A new dispatcher using the same in-memory H2 database delivers the email and leaves the SMS marked DEAD.

> **Project history.** Published on GitHub in December 2026. The commit history includes reconstructed milestones. [Development notes](STATUS.md) explain the dates and the scope of the tests.

Use synthetic data on a trusted workstation. The simulator and `/api/**` routes allow local access without signing in. The [export endpoint](src/main/java/notice/Identity.java) requires an access token with the `inbox.read` scope. Keep the database and local services private.

## Local workflow
Use Temurin 21.0.13.1+2 via JAVA_HOME or .runtime/jdk. On Windows run setup.bat, verify.bat fast, verify.bat full, then run.bat. Open the loopback port printed by Tomcat. Stop with Ctrl+C. The first setup fetches Maven 3.9.11 and locked dependencies from Maven Central. Supply offline to setup with the verified .runtime/m.zip and .runtime/repo caches. The Maven wrapper always works offline. For a failed checksum, preserve the suspect cache and build from a fresh copy.
On macOS use sh setup.sh, sh verify.sh fast, sh verify.sh full and sh run.sh. macOS not runtime-verified. Embedded Kafka cleanup can leave temporary checkpoint files on Windows. Windows Lite is the target platform. Docker support is unverified.

H2 persists in .runtime/messages.mv.db. Back up the file after shutdown. Preserve the original if startup fails. Check for another instance and restore a known good copy separately. Never force a lock open. Test databases are separate. Reproduce Windows packaging with pwsh -NoProfile -File release.ps1 from a Git working tree with JAVA_HOME set, Git, Edge and PowerShell 7 available. The source archives omit runtime and private logs.
## Simulator
Preferences apply to one synthetic subscriber. Equal UTC start and end hours disable quiet time. A disabled channel is terminal for that event. Queue a parcel and choose NONE, ONCE or ALWAYS to model transport failures. At most five successful receipts per channel per rolling minute. PENDING retries wait two then four seconds. Failure three is DEAD. No real SMS or email.

POST /api/events with X-Lab set to local and JSON like {"id":"bbcb1cb1-0123-4012-babc-110022334455","item":"Box","template":"READY","fault":"ONCE"}. Use READY or DELAYED. Reuse the UUID to retry. Expect 409 on changed content and 400 for malformed input. POST /api/preferences accepts {"email":true,"sms":true,"start":22,"stop":7}. GET /api/state includes synthetic bodies and delivery attempts. Simulator routes are public to local processes. Do not use personal data.

## OIDC export
For interactive access set NOTICE_DEMO_PASSWORD to a private random string of at least 16 characters before launching. The operator account otherwise receives a random unavailable password. Use the printed loopback origin as issuer, public client inbox-viewer, redirect http://127.0.0.1:8765/callback, scopes openid and inbox.read, authorization code and S256 PKCE. A native client must own the callback port. LoginCheck.java intercepts the redirect without opening that port and exercises GET /export. The server rotates its signing key on restart. This is an interoperability lab. The local console itself has no confidentiality boundary.

## Optional broker
For a dedicated local Docker Kafka broker with a loopback advertised listener set NOTICE_KAFKA to 127.0.0.1 followed by a colon and the mapped port. Create notice.v1 with one partition first. Only use this with a dedicated local broker. No Docker runtime available here. The default embedded broker needs no installation.

## Queue filters and delivery retries
Filter by status across the queue, then search the current page. The CSV omits message content. Redrive simulates provider repair on one DEAD channel. POST /api/redrive with X-Lab local, JSON requestId and id (UUIDs), and channel EMAIL or SMS. Retry with the same requestId after a lost response. Original attempts remain visible and quiet hours and rate limits apply. GET /api/state accepts status and offset. Recent logs show up to 50 records.
