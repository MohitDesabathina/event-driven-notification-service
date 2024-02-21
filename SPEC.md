# Event-driven notification service
1. Persist preferences, template choice, synthetic messages and local SMS and email receipts. Handle disabled routes, midnight-spanning quiet hours, rate limits, retries, dead letters and duplicate IDs.
2. Transport events through embedded Kafka. Recover pending work and avoid duplicate receipts across restarts.
3. Provide local Spring Authorization Server OIDC discovery and a public client with PKCE. Require a scoped bearer token for programmatic inbox export.
4. Exercise the console, launcher, benchmark and release checks. No external provider.
