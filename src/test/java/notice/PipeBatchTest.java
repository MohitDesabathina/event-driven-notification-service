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

    
}
