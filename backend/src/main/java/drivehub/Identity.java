package drivehub;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.nimbusds.jose.jwk.source.ImmutableSecret;
import jakarta.servlet.http.*;
import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.*;
import java.util.*;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.http.*;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.authentication.*;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.web.bind.annotation.*;
import static drivehub.Errors.Failure;

@RestController
@RequestMapping("/api/auth")
class Identity {
    record Credentials(@NotBlank @Email @Pattern(regexp=".+@.+[.].+") String email, @NotNull String password) {
        Credentials {
            if (email != null) {
                email = email.strip();
                int domain = email.lastIndexOf('@') + 1;
                email = email.substring(0,domain) + email.substring(domain).toLowerCase(Locale.ROOT);
            }
        }
    }
    private record Account(int id, String role, String hashedPassword) {}
    record User(int id, String email, String role, String createdAt) {}
    private final JdbcClient db;
    private final BCryptPasswordEncoder bcrypt = new BCryptPasswordEncoder(BCryptPasswordEncoder.BCryptVersion.$2B, 12);
    private final NimbusJwtEncoder encoder;
    private final NimbusJwtDecoder decoder;
    private final int minutes;

    Identity(JdbcClient db, @Value("${SECRET_KEY}") String secret,
             @Value("${ALGORITHM:HS256}") String algorithm,
             @Value("${ACCESS_TOKEN_EXPIRE_MINUTES:60}") int minutes) {
        this.db = db;
        this.minutes = minutes;
        if (!algorithm.equals("HS256") || secret.getBytes(StandardCharsets.UTF_8).length < 32)
            throw new IllegalArgumentException("HS256 requires a signing key of at least 32 bytes");
        var key = new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256");
        encoder = new NimbusJwtEncoder(new ImmutableSecret<>(key));
        decoder = NimbusJwtDecoder.withSecretKey(key).build();
        decoder.setJwtValidator(new JwtTimestampValidator(Duration.ZERO));
    }

    @PostMapping("/register")
    @ResponseStatus(HttpStatus.CREATED)
    User register(@Valid @RequestBody Credentials credentials) {
        return db.sql("""
                INSERT INTO users(email, hashed_password, role) VALUES (?, ?, 'user')
                ON CONFLICT(email) DO NOTHING RETURNING id, email, role, created_at
                """).params(credentials.email(), bcrypt.encode(credentials.password()))
                .query(User.class).optional().orElseThrow(() -> new Failure(400,"Email already registered"));
    }

    @PostMapping("/login")
    Map<String,String> login(@Valid @RequestBody Credentials credentials) {
        var user = db.sql("SELECT id, role, hashed_password FROM users WHERE email=?")
                .param(credentials.email()).query(Account.class).optional()
                .filter(row -> bcrypt.matches(credentials.password(), row.hashedPassword()))
                .orElseThrow(() -> new Failure(401,"Invalid credentials"));
        var claims = JwtClaimsSet.builder().subject(credentials.email())
                .claim("role",user.role()).claim("id",user.id())
                .expiresAt(Instant.now().plusSeconds(minutes * 60L)).build();
        var header = JwsHeader.with(MacAlgorithm.HS256).type("JWT").build();
        return Map.of("token_type","bearer","access_token",
                encoder.encode(JwtEncoderParameters.from(header,claims)).getTokenValue());
    }

    private UsernamePasswordAuthenticationToken authenticate(Jwt jwt) {
        if (jwt.getSubject() == null || jwt.getExpiresAt() == null)
            throw new BadCredentialsException("Invalid claims");
        var user = db.sql("SELECT id,email,role,created_at FROM users WHERE email=?")
                .param(jwt.getSubject()).query(User.class).optional()
                .orElseThrow(() -> new BadCredentialsException("Unknown user"));
        return UsernamePasswordAuthenticationToken.authenticated(user,null,
                List.of(new SimpleGrantedAuthority(user.role())));
    }

    private void unauthorized(HttpServletRequest request, HttpServletResponse response,
                              org.springframework.security.core.AuthenticationException exception) throws IOException {
        response.setHeader("WWW-Authenticate","Bearer");
        String header = request.getHeader("Authorization");
        deny(response,401,header != null && header.regionMatches(true,0,"Bearer ",0,7)
                ? "Could not validate credentials" : "Not authenticated");
    }

    private void deny(HttpServletResponse response,int status,String detail) throws IOException {
        response.setStatus(status);
        response.setContentType("application/json");
        new ObjectMapper().writeValue(response.getOutputStream(),Map.of("detail",detail));
    }

    @Bean
    SecurityFilterChain security(HttpSecurity http) throws Exception {
        return http.csrf(csrf -> csrf.disable()).cors(cors -> {})
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth
                    .requestMatchers(HttpMethod.GET,"/api/vehicles","/api/vehicles/search").permitAll()
                    .requestMatchers(HttpMethod.POST,"/api/vehicles/*/purchase").authenticated()
                    .requestMatchers("/api/purchases/me").authenticated()
                    .requestMatchers("/api/vehicles","/api/vehicles/**").hasAuthority("admin")
                    .anyRequest().permitAll())
                .exceptionHandling(e -> e.authenticationEntryPoint(this::unauthorized)
                    .accessDeniedHandler((req,res,ex) -> deny(res,403,"Admin privileges required")))
                .oauth2ResourceServer(o -> o.authenticationEntryPoint(this::unauthorized)
                    .bearerTokenResolver(req -> {
                        String path = req.getServletPath();
                        if (path.isEmpty()) path = req.getRequestURI();
                        if (req.getMethod().equals("GET") && (path.equals("/api/vehicles") ||
                                path.equals("/api/vehicles/search"))) return null;
                        if (!path.startsWith("/api/vehicles") && !path.equals("/api/purchases/me")) return null;
                        String header = req.getHeader("Authorization");
                        return header != null && header.regionMatches(true,0,"Bearer ",0,7)
                                ? header.substring(7) : null;
                    })
                    .jwt(j -> j.decoder(decoder).jwtAuthenticationConverter(this::authenticate)))
                .build();
    }
}
