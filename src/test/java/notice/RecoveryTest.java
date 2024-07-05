package notice;

import static notice.Delivery.*;
import static org.junit.jupiter.api.Assertions.*;
import java.util.*;
import java.time.Instant;
import java.util.concurrent.*;
import org.junit.jupiter.api.*;

class RecoveryTest {
    final Instant now=Instant.parse("2026-01-01T23:00:00Z");
    final org.h2.jdbcx.JdbcDataSource ds=new org.h2.jdbcx.JdbcDataSource();
    Delivery app;

    @BeforeEach void setup(){
        ds.setURL("jdbc:h2:mem:"+UUID.randomUUID()+";DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1");
        app=new Delivery(ds);
    }

    UUID submit(Fault fault){
        var id=UUID.randomUUID();
        app.submit(new Message(id,Template.READY,"Parcel",fault));
        return id;
    }

    UUID fail(){
        var id=submit(Fault.ALWAYS);
        app.receive(id);
        app.dispatch(now);
        app.dispatch(now.plusSeconds(2));
        app.dispatch(now.plusSeconds(6));
        return id;
    }

    @SuppressWarnings("unchecked")
    List<Map<String,Object>> rows(Status status, int offset, Instant at){
        return (List<Map<String,Object>>)app.state(status,offset,at).get("entries");
    }

    @Test void concurrentRepairPreservesOtherChannelAndSurvivesReopen()throws Exception{
        var id=fail();
        var request=new Redrive(UUID.randomUUID(),id,Channel.EMAIL);
        var at=now.plusSeconds(7);
        try(var pool=Executors.newFixedThreadPool(4)){
            var tasks=new ArrayList<Future<Boolean>>();
            for(int i=0;i<20;i++)tasks.add(pool.submit(()->app.redrive(request,at)));
            int created=0;
            for(var f:tasks)if(f.get())created++;
            assertEquals(1,created);
        }
        app=new Delivery(ds);
        app.dispatch(at);
        assertEquals("EMAIL",rows(Status.DELIVERED,0,at).getFirst().get("channel"));
        assertEquals("SMS",rows(Status.DEAD,0,at).getFirst().get("channel"));
        assertFalse(app.redrive(request,at));
        assertThrows(IllegalStateException.class,()->app.redrive(new Redrive(request.requestId(),id,Channel.SMS),at));
        assertThrows(IllegalStateException.class,()->app.redrive(new Redrive(UUID.randomUUID(),id,Channel.EMAIL),at));
        assertEquals(7L,((Map<?,?>)app.state().get("stats")).get("attempts"));
        assertEquals(3,app.db.queryForObject("SELECT attempts FROM redrive_log",Integer.class));
    }

    @Test void preferencesAndRollback(){
        var id=fail();
        var request=new Redrive(UUID.randomUUID(),id,Channel.SMS);
        var at=now.plusSeconds(7);
        app.save(new Preferences(true,false,22,7));
        assertThrows(IllegalStateException.class,()->app.redrive(request,at));
        app.save(new Preferences(true,true,22,7));
        app.tx.executeWithoutResult(t->{app.redrive(request,at);t.setRollbackOnly();});
        assertEquals(2,rows(Status.DEAD,0,at).size());
        assertTrue(app.redrive(request,at));
        app.dispatch(at);
        var waiting=rows(Status.PENDING,0,at).getFirst();
        assertEquals("QUIET",waiting.get("reason"));
        assertEquals(now.plusSeconds(8*3600).toEpochMilli(),waiting.get("readyAt"));
        app.save(new Preferences(true,false,0,0));
        app.save(new Preferences(true,true,0,0));
        app.dispatch(now.plusSeconds(8*3600));
        assertEquals(1,rows(Status.DISABLED,0,at).size());
        assertTrue(app.delivered().isEmpty());
    }

    

    
}
