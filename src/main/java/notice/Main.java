package notice;

import com.zaxxer.hikari.*;
import java.nio.file.*;
import java.util.*;
import javax.sql.DataSource;
import org.springframework.boot.*;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.http.*;
import org.springframework.scheduling.annotation.*;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;


@EnableScheduling
@SpringBootApplication

public class Main {
    public static void main(String[] args) throws Exception { var context=SpringApplication.run(Main.class,args);
        if(Boolean.getBoolean("notice.probe")){
            try(context){
                var web=(org.springframework.boot.web.server.context.WebServerApplicationContext)context;
                Path signal=Path.of(".runtime","probe-"+testId()+"-"+ProcessHandle.current().pid());
                Files.writeString(signal,Integer.toString(web.getWebServer().getPort()),StandardOpenOption.CREATE_NEW);
                for(int i=0;i<1200 && !Files.exists(Path.of(signal+".stop"));i++) Thread.sleep(100);
            }
        } }

    static String testId(){
        var id=System.getProperty("notice.testId","");
        if(!id.matches("[0-9a-f]{32}")) throw new IllegalArgumentException();
        return id;
    }
    @Bean DataSource dataSource(){
        String file=Boolean.getBoolean("notice.probe")?"test-"+testId():"messages";
        var cfg=new HikariConfig();
        cfg.setJdbcUrl("jdbc:h2:file:./.runtime/"+file+";DATABASE_TO_LOWER=TRUE;WRITE_DELAY=0");
        return new HikariDataSource(cfg);
    }
    @Bean Delivery delivery(DataSource ds){return new Delivery(ds);}
    @Bean Pipe pipe(){return new Pipe();}
}
@RestController
class Controller {
    final Delivery app;
    final Pipe pipe;
    volatile boolean connected=true;
    Controller(Delivery app,Pipe pipe){this.app=app;this.pipe=pipe;}
    @Scheduled(fixedDelay=750) void tick(){
        try{pipe.pump(app);connected=true;}catch(Exception offline){connected=false;}
        app.dispatch(java.time.Instant.now());
    }
    @GetMapping("/api/state")
    Object state(@RequestParam(name="status",required=false) Delivery.Status status,
                 @RequestParam(name="offset",defaultValue="0") int offset){
        return Map.of("delivery",app.state(status,offset,java.time.Instant.now()),"online",connected);
    }
    @PostMapping(value="/api/redrive",headers="X-Lab=local")
    Object redrive(@RequestBody Delivery.Redrive request){
        return Map.of("applied",app.redrive(request,java.time.Instant.now()));
    }
    @ExceptionHandler(IllegalArgumentException.class) @ResponseStatus(HttpStatus.BAD_REQUEST)
    void invalid(){}
    @PostMapping(value="/api/events",headers="X-Lab=local")
    Object submit(@RequestBody Delivery.Message input){return Map.of("created",app.submit(input));}
    @PostMapping(value="/api/preferences",headers="X-Lab=local")
    Object save(@RequestBody Delivery.Preferences p){app.save(p);return p;}
    @GetMapping("/export") Object export(){return app.delivered();}
    @ExceptionHandler(IllegalStateException.class) @ResponseStatus(HttpStatus.CONFLICT)
    void conflict(){}
}


