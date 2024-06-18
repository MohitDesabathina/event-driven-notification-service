package notice;
import java.util.*;
import java.util.concurrent.*;
import java.time.*;
import java.nio.file.*;
import org.junit.jupiter.api.*;
import static org.junit.jupiter.api.Assertions.*;
import static notice.Delivery.*;

class DeliveryTest {
    Delivery app;
    final Instant now=Instant.parse("2026-01-01T23:00:00Z");
    @BeforeEach void init(){
        var ds=new org.h2.jdbcx.JdbcDataSource();
        ds.setURL("jdbc:h2:mem:"+UUID.randomUUID()+";DATABASE_TO_LOWER=TRUE;DB_CLOSE_DELAY=-1");
        app=new Delivery(ds);
    }
    Message add(Fault f){
        var m=new Message(UUID.randomUUID(),Template.READY,"Parcel",f);
        app.submit(m);app.receive(m.id());return m;
    }
    int count(String where){return app.db.queryForObject("SELECT count(*) FROM inbox WHERE "+where,Integer.class);}
    @Test void quiet(){
        app.save(new Preferences(true,false,22,7));
        add(Fault.NONE);app.dispatch(now);app.dispatch(now.plusSeconds(7*3600));
        assertEquals(1,count("status='PENDING'"));
        app.dispatch(now.plusSeconds(8*3600));
        assertEquals(1,count("status='DELIVERED'"));assertEquals(1,count("status='DISABLED'"));
        assertThrows(IllegalArgumentException.class,()->new Preferences(false,true,-1,1));
    }
    @Test void attempts(){
        add(Fault.ONCE);add(Fault.ALWAYS);
        app.dispatch(now);app.dispatch(now.plusSeconds(1));
        assertEquals(4,count("attempts=1"));
        app.dispatch(now.plusSeconds(2));app.dispatch(now.plusSeconds(6));
        assertEquals(2,count("status='DEAD' AND attempts=3"));
        assertEquals(2,count("status='DELIVERED' AND attempts=2"));
    }
    @Test void limit(){
        for(int i=0;i<6;i++)add(Fault.NONE);
        app.dispatch(now);assertEquals(10,count("status='DELIVERED'"));
        app.dispatch(now.plusSeconds(60));assertEquals(12,count("status='DELIVERED'"));
    }
    @Test void duplicate()throws Exception{
        var m=new Message(UUID.randomUUID(),Template.DELAYED,"Parcel",Fault.NONE);
        try(var pool=Executors.newFixedThreadPool(8)){
            var tasks=new ArrayList<Future<Boolean>>();
            for(int i=0;i<40;i++)tasks.add(pool.submit(()->app.submit(m)));
            int n=0;for(var task:tasks)if(task.get())n++;assertEquals(1,n);
        }
        assertThrows(IllegalStateException.class,()->app.submit(new Message(m.id(),Template.READY,"Other",Fault.NONE)));
        app.receive(m.id());app.receive(m.id());assertEquals(2,count("true"));
    }
    @Test void rollback(){
        app.tx.executeWithoutResult(s->{add(Fault.NONE);s.setRollbackOnly();});
        assertEquals(0,count("true"));assertTrue(app.pending().isEmpty());
    }
    @Test @org.junit.jupiter.api.condition.EnabledIfSystemProperty(named="full",matches="true")
    void broker()throws Exception{
        try(var pipe=new Pipe()){
            app.submit(new Message(UUID.randomUUID(),Template.READY,"Box",Fault.NONE));
            assertEquals(1,pipe.pump(app));assertEquals(0,pipe.pump(app));assertEquals(2,count("true"));
        }
    }
    @Test @org.junit.jupiter.api.condition.EnabledIfSystemProperty(named="full",matches="true")
    void load()throws Exception{
        for(int i=0;i<1000;i++)add(Fault.NONE);
        var rows=new ArrayList<String>();rows.add("elapsed_ns");
        for(int i=0;i<500;i++){
            long t=System.nanoTime();add(Fault.ONCE);rows.add(Long.toString(System.nanoTime()-t));
        }
        assertEquals(3000,count("true"));Files.write(Path.of("target","hot.csv"),rows);
    }
}
