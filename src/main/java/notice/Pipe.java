package notice;

import java.util.*;
import java.time.Duration;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.Future;
import java.util.concurrent.TimeoutException;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.springframework.kafka.test.EmbeddedKafkaKraftBroker;
import org.apache.kafka.clients.producer.*;
import org.apache.kafka.clients.consumer.KafkaConsumer;
import org.apache.kafka.common.TopicPartition;
import org.apache.kafka.common.serialization.*;

final class Pipe implements AutoCloseable {
    static final String TOPIC="notice.v1";
    final EmbeddedKafkaKraftBroker broker;
    final KafkaProducer<String,String> producer;
    final KafkaConsumer<String,String> reader;
    final TopicPartition partition=new TopicPartition(TOPIC,0);
    Pipe(){
        String servers=System.getenv("NOTICE_KAFKA");
        if(servers==null||Boolean.getBoolean("notice.probe")){
            broker=new EmbeddedKafkaKraftBroker(1,1,TOPIC);
            broker.afterPropertiesSet();
            servers=broker.getBrokersAsString();
        }else{
            if(!servers.matches("127[.]0[.]0[.]1:[0-9]{1,5}"))throw new IllegalArgumentException();
            broker=null;
        }
        producer=new KafkaProducer<>(Map.of("bootstrap.servers",servers,"acks","all","max.block.ms",5000,"enable.idempotence",true),
            new StringSerializer(),new StringSerializer());
        reader=new KafkaConsumer<>(Map.of("bootstrap.servers",servers,"enable.auto.commit",false),
            new StringDeserializer(),new StringDeserializer());
        reader.assign(List.of(partition));
    }
    static boolean matches(ConsumerRecord<String,String> record, long expectedOffset, UUID event) {
        if (!TOPIC.equals(record.topic()) || record.partition() != 0 || record.offset() < 0)
            throw new IllegalStateException("Unexpected Kafka source");
        // Unrelated writes may occur between two offsets acknowledged to this producer.
        if (record.offset() < expectedOffset) return false;
        String id = event.toString();
        if (record.offset() != expectedOffset || !id.equals(record.key()) || !id.equals(record.value()))
            throw new IllegalStateException("Missing or mismatched notification receipt");
        return true;
    }

    synchronized int pump(Delivery store) throws Exception {
        var rows = store.pending(); // bounded by the durable outbox query
        if (rows.isEmpty()) return 0;

        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
        var sent = new ArrayList<Future<RecordMetadata>>(rows.size());
        for (UUID id : rows) {
            if (System.nanoTime() - deadline >= 0) throw new TimeoutException("Kafka publish timeout");
            String key = id.toString();
            sent.add(producer.send(new ProducerRecord<>(TOPIC, partition.partition(), key, key)));
        }
        long[] offsets = new long[rows.size()];
        long previous = -1;
        for (int i = 0; i < sent.size(); i++) {
            var ack = sent.get(i).get(deadline - System.nanoTime(), TimeUnit.NANOSECONDS);
            if (!TOPIC.equals(ack.topic()) || ack.partition() != partition.partition() || ack.offset() <= previous)
                throw new IllegalStateException("Invalid notification acknowledgement");
            offsets[i] = previous = ack.offset();
        }

        reader.seek(partition, offsets[0]);
        int next = 0;
        long remaining = TimeUnit.SECONDS.toNanos(5);
        while (next < rows.size()) {
            if (remaining <= 0) throw new TimeoutException("Kafka receipt timeout");
            long start = System.nanoTime();
            var batch = reader.poll(Duration.ofNanos(Math.min(remaining, TimeUnit.MILLISECONDS.toNanos(500))));
            remaining -= System.nanoTime() - start;
            for (var record : batch.records(partition)) {
                if (!matches(record, offsets[next], rows.get(next))) continue;
                // The transaction sets routed and inserts both channel rows together.
                // Only the uncommitted suffix remains eligible for a later pump.
                store.receive(rows.get(next));
                if (++next == rows.size()) break;
            }
        }
        return next;
    }
    public synchronized void close(){
        try{reader.close();}finally{try{producer.close();}finally{if(broker!=null)broker.destroy();}}
    }
}
