import java.net.*;
import java.net.http.*;
import java.nio.charset.StandardCharsets;
import java.security.*;
import java.util.*;
import java.util.regex.*;
class LoginCheck {
    static final HttpClient client=HttpClient.newBuilder().cookieHandler(new CookieManager(null,CookiePolicy.ACCEPT_ALL)).build();
    static String base;
    static HttpResponse<String> call(String path,String body)throws Exception{
        var b=HttpRequest.newBuilder(URI.create(base+path)).header("Accept","text/html");
        if(body!=null)b.header("Content-Type","application/x-www-form-urlencoded").POST(HttpRequest.BodyPublishers.ofString(body));
        return client.send(b.build(),HttpResponse.BodyHandlers.ofString());
    }
    static String match(String data,String regex){
        var matcher=Pattern.compile(regex).matcher(data);
        if(!matcher.find())throw new IllegalStateException("Expected field not found");
        return matcher.group(1);
    }
    static String random(){
        byte[] data=new byte[32];new SecureRandom().nextBytes(data);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(data);
    }
    public static void main(String[] args)throws Exception{
        if(!args[0].matches("http://127[.]0[.]0[.]1:[0-9]+"))throw new IllegalArgumentException();
        base=args[0];
        String csrf=match(call("/login",null).body(),"name=\"_csrf\"[^>]*value=\"([^\"]+)\"");
        var login=call("/login","username=operator&password="+System.getenv("NOTICE_DEMO_PASSWORD")+"&_csrf="+csrf);
        if(login.statusCode()!=302||login.headers().firstValue("location").orElse("").contains("error"))throw new Exception("Login failed");
        var verifier=random();
        var challenge=Base64.getUrlEncoder().withoutPadding().encodeToString(MessageDigest.getInstance("SHA-256").digest(verifier.getBytes(StandardCharsets.US_ASCII)));
        var state=random();
        String redirect="http://127.0.0.1:8765/callback";
        var authorization=call("/oauth2/authorize?response_type=code&client_id=inbox-viewer&redirect_uri="+redirect+
            "&scope=openid%20inbox.read&state="+state+"&code_challenge_method=S256&code_challenge="+challenge,null);
        String url=authorization.headers().firstValue("location").orElse("");
        if(!url.startsWith(redirect+"?")||!url.contains("state="+state))throw new Exception("Authorization failed "+authorization.statusCode());
        String code=match(url,"[?&]code=([^&]+)");
        var token=call("/oauth2/token","grant_type=authorization_code&client_id=inbox-viewer&redirect_uri="+redirect+
            "&code="+code+"&code_verifier="+verifier);
        if(token.statusCode()!=200||!token.body().contains("id_token"))throw new Exception("Token exchange failed "+token.statusCode());
        var access=match(token.body(),"\"access_token\"\\s*:\\s*\"([^\"]+)\"");
        var output=HttpClient.newHttpClient().send(HttpRequest.newBuilder(URI.create(base+"/export"))
            .header("Authorization","Bearer "+access).build(),HttpResponse.BodyHandlers.ofString());
        if(output.statusCode()!=200||!output.body().contains("DELIVERED"))throw new Exception("Scoped export failed "+output.statusCode());
        System.out.println("Local authorization code, PKCE, ID token issuance and scoped export passed");
    }
}
