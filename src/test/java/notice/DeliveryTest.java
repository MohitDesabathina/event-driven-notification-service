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
    
    
    
    
    
    
}
