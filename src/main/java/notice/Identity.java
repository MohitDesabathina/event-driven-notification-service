package notice;
import java.security.*;
import java.security.interfaces.*;
import java.util.*;
import com.nimbusds.jose.jwk.*;
import com.nimbusds.jose.jwk.source.JWKSource;
import com.nimbusds.jose.proc.SecurityContext;
import org.springframework.context.annotation.*;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.core.userdetails.*;
import org.springframework.security.provisioning.InMemoryUserDetailsManager;
import org.springframework.security.oauth2.core.*;
import org.springframework.security.oauth2.server.authorization.client.*;
import org.springframework.security.oauth2.server.authorization.settings.*;
import org.springframework.security.oauth2.jwt.*;
import static org.springframework.security.config.Customizer.withDefaults;

@Configuration
class Identity {
    @Bean SecurityFilterChain security(HttpSecurity http)throws Exception{
        return http.oauth2AuthorizationServer(server->server.oidc(withDefaults()))
            .oauth2ResourceServer(rs->rs.jwt(withDefaults()))
            .authorizeHttpRequests(auth->auth.requestMatchers("/export").hasAuthority("SCOPE_inbox.read")
                .requestMatchers("/","/index.html","/dispatch.js","/dispatch.css","/api/**","/error","/favicon.ico").permitAll()
                .anyRequest().authenticated())
            .csrf(c->c.ignoringRequestMatchers("/api/**"))
            .formLogin(withDefaults()).build();
    }
    @Bean UserDetailsService users(){
        String pass=System.getenv().getOrDefault("NOTICE_DEMO_PASSWORD",UUID.randomUUID().toString());
        if(pass.length()<16)throw new IllegalArgumentException("Use a longer demo password");
        var encoder=org.springframework.security.crypto.factory.PasswordEncoderFactories.createDelegatingPasswordEncoder();
        return new InMemoryUserDetailsManager(User.withUsername("operator").password(encoder.encode(pass)).roles("OPERATOR").build());
    }
    @Bean RegisteredClientRepository clients(){
        return new InMemoryRegisteredClientRepository(RegisteredClient.withId("desktop")
            .clientId("inbox-viewer").clientAuthenticationMethod(ClientAuthenticationMethod.NONE)
            .authorizationGrantType(AuthorizationGrantType.AUTHORIZATION_CODE)
            .redirectUri("http://127.0.0.1:8765/callback").scope("openid").scope("inbox.read")
            .clientSettings(ClientSettings.builder().requireProofKey(true).build()).build());
    }
    @Bean JWKSource<SecurityContext> source()throws Exception{
        var generator=KeyPairGenerator.getInstance("RSA");
        generator.initialize(2048);
        var pair=generator.generateKeyPair();
        var jwk=new com.nimbusds.jose.jwk.RSAKey.Builder((RSAPublicKey)pair.getPublic())
            .privateKey((RSAPrivateKey)pair.getPrivate()).keyID(UUID.randomUUID().toString()).build();
        var set=new JWKSet(jwk);
        return (selector,context)->selector.select(set);
    }
    @Bean JwtDecoder decoder(JWKSource<SecurityContext> keys){
        return org.springframework.security.config.annotation.web.configuration.OAuth2AuthorizationServerConfiguration.jwtDecoder(keys);
    }
    @Bean AuthorizationServerSettings settings(){return AuthorizationServerSettings.builder().build();}
}
