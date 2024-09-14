# Routing latency
Windows x64, Core i5-12500T, Temurin 21.0.13.1+2. Run verify.bat full to regenerate target/hot.csv. DeliveryTest.load preloads 1,000 events then runs 500 sequential submissions and immediate two-channel routing on in-memory H2. Checks 3,000 final outcomes. Excludes Kafka, delivery attempts, HTTP and file persistence. This measures only the routing transaction path.
Raw samples in evidence/hot.csv (elapsed nanoseconds). Sorted nearest ranks for 500 samples give p50 0.3654 ms, p95 0.598 ms and p99 0.7684 ms. Single shared workstation run, local services only.
