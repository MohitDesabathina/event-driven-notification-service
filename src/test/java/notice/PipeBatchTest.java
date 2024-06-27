package notice;

import java.util.UUID;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import static org.junit.jupiter.api.Assertions.*;

class PipeBatchTest {
    private final UUID id = UUID.randomUUID();

    private ConsumerRecord<String,String> record(long offset, String key, String value) {
        return new ConsumerRecord<>(Pipe.TOPIC, 0, offset, key, value);
    }

    @Test void interleavedRecordsAreNotReceipts() {
        String uuid = id.toString();
        assertFalse(Pipe.matches(record(10, uuid, uuid), 11, id));
        assertTrue(Pipe.matches(record(11, uuid, uuid), 11, id));
        assertThrows(IllegalStateException.class, () -> Pipe.matches(record(12, uuid, uuid), 11, id));
        assertThrows(IllegalStateException.class, () -> Pipe.matches(record(11, "other", uuid), 11, id));
        assertThrows(IllegalStateException.class, () -> Pipe.matches(record(11, uuid, null), 11, id));
        assertThrows(IllegalStateException.class, () -> Pipe.matches(
                new ConsumerRecord<>(Pipe.TOPIC, 1, 11, uuid, uuid), 11, id));
    }

    // Frozen single-event baseline. Only the synthetic in-memory outbox is used.
    private static void sequential(Pipe pipe, Delivery store) throws Exception {
        for (UUID event : store.pending()) {
            String raw = event.toString();
            long offset = pipe.producer.send(new org.apache.kafka.clients.producer.ProducerRecord<>(
                    Pipe.TOPIC,0,raw,raw)).get(10,java.util.concurrent.TimeUnit.SECONDS).offset();
            pipe.reader.seek(pipe.partition, offset);
            boolean accepted = false;
            for (int i=0; i<10 && !accepted; i++) {
                for (var r : pipe.reader.poll(java.time.Duration.ofMillis(500))) {
                    if (!Pipe.matches(r,offset,event)) continue;
                    store.receive(event);
                    accepted = true;
                    break;
                }
            }
            assertTrue(accepted);
        }
    }

    private static void enqueue(Delivery store, int count) {
        for (int i=0; i<count; i++)
            store.submit(new Delivery.Message(UUID.randomUUID(), Delivery.Template.READY, "Box "+i, Delivery.Fault.NONE));
    }

    @Test @EnabledIfSystemProperty(named="full", matches="true")
    void twoBatchesAndRedelivery() throws Exception {
        var source = new org.h2.jdbcx.JdbcDataSource();
        source.setURL("jdbc:h2:mem:"+UUID.randomUUID()+";DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1");
        var store = new Delivery(source);
        try (var pipe = new Pipe()) {
            enqueue(store, 5);
            assertEquals(5, pipe.pump(store)); // initialize metadata and consumer
            enqueue(store,50);
            long start = System.nanoTime();
            sequential(pipe,store);
            long baseline = System.nanoTime()-start;
            assertTrue(store.pending().isEmpty());
            enqueue(store,53);
            start = System.nanoTime();
            assertEquals(50, pipe.pump(store));
            long batched = System.nanoTime()-start;
            System.out.printf(java.util.Locale.ROOT,
                    "Kafka 50 events, sequential=%.3f ms, batched=%.3f ms%n",baseline/1e6,batched/1e6);
            assertEquals(3, pipe.pump(store));
            assertEquals(0, pipe.pump(store));
        }
        for (var key : store.db.queryForList("SELECT id FROM event_log",UUID.class)) store.receive(key);
        assertEquals(216, store.db.queryForObject("SELECT count(*) FROM inbox",Integer.class));
        assertEquals(108, store.db.queryForObject("SELECT count(*) FROM event_log WHERE routed",Integer.class));
    }
}
