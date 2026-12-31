# Routing latency

Windows x64, Core i5-12500T, Temurin 21.0.13.1+2. DeliveryTest.load preloads 1,000 events then runs 500 sequential submissions and immediate two-channel routing on in-memory H2. Checks 3,000 final outcomes. Excludes Kafka, delivery attempts, HTTP and file persistence. This measures only the routing transaction path.

New runs write samples to `target/hot.csv` (elapsed nanoseconds). Sorted nearest ranks for 500 samples give p50 0.3654 ms, p95 0.598 ms and p99 0.7684 ms. Single shared workstation run, local services only.

## Reproduce locally

After setup, run `verify.bat full` in the project root on Windows. The CSV is generated locally. The original run’s `evidence/hot.csv` is absent from this checkout, so the reported figures are historical and cannot be recomputed from the repository alone. To check a new run, sort the nanoseconds, select one-based ranks `ceil(n × p / 100)` for p = 50, 95 and 99, and divide by 1,000,000 for milliseconds.
