package drivehub;

import java.util.*;
import java.util.concurrent.*;
import org.junit.jupiter.api.*;
import java.nio.file.Path;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import static org.assertj.core.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@DirtiesContext
@SpringBootTest(properties="SECRET_KEY=example-only-test-signing-key-0000000000")
@AutoConfigureMockMvc
class WorkflowTest {
    @TempDir static Path directory;

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", () -> "jdbc:sqlite:" + directory.resolve("workflow.db"));
    }

    @Autowired MockMvc mvc;
    @Autowired JdbcTemplate db;
    @Autowired Identity identity;
    String token;
    String path;

    @BeforeEach void setup() {
        assertThat(db.queryForObject("PRAGMA foreign_keys", Integer.class)).isOne();
        db.update("DELETE FROM users");
        db.update("DELETE FROM vehicles");
        var credentials = new Identity.Credentials("buyer@example.com","local");
        identity.register(credentials);
        db.update("update users set role='admin'");
        token = "Bearer " + identity.login(credentials).get("access_token");
        int id = db.queryForObject("""
                insert into vehicles(maker,model,year,category,price_cents,quantity)
                values('Toyota','Camry',2023,'Sedan',9995,1) returning id
                """,Integer.class);
        path = "/api/vehicles/" + id;
    }

    int stock() { return db.queryForObject("select quantity from vehicles",Integer.class); }

    int postAction(String action) throws Exception {
        return mvc.perform(post(path + action).header("Authorization",token)).andReturn().getResponse().getStatus();
    }

    List<Integer> race(String a, String b) throws Exception {
        var barrier = new CyclicBarrier(2);
        try (var pool = Executors.newFixedThreadPool(2)) {
            var futures = List.of(a,b).stream().map(action -> pool.submit(() -> {
                barrier.await(5,TimeUnit.SECONDS);
                return postAction(action);
            })).toList();
            return List.of(futures.get(0).get(10,TimeUnit.SECONDS),futures.get(1).get(10,TimeUnit.SECONDS));
        }
    }

    @Test void lastUnit() throws Exception {
        assertThat(race("/purchase","/purchase")).containsExactlyInAnyOrder(200,400);
        assertThat(stock()).isZero();
        assertThat(db.queryForObject("select count(*) from purchase_history",Integer.class)).isOne();
        assertThatThrownBy(() -> db.update("update vehicles set quantity=-1"))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test void concurrentRestock() throws Exception {
        assertThat(race("/purchase","/restock")).containsExactly(200,200);
        assertThat(stock()).isOne();
    }

    @Test void failedInsertRollsBack() throws Exception {
        db.execute("CREATE TRIGGER fail_test BEFORE INSERT ON purchase_history BEGIN SELECT RAISE(ABORT,'failed insert'); END");
        try {
            assertThat(postAction("/purchase")).isEqualTo(400);
            assertThat(stock()).isOne();
        } finally {
            db.execute("DROP TRIGGER fail_test");
        }
    }

    @Test void historySurvivesDeletion() throws Exception {
        assertThat(postAction("/purchase")).isEqualTo(200);
        mvc.perform(put(path).header("Authorization",token).contentType("application/json")
                .content("{\"price\":0,\"model\":\"Updated\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.maker").value("Toyota"));
        mvc.perform(get("/api/purchases/me").header("Authorization",token))
                .andExpect(jsonPath("$[0].vehicle_model").value("Updated"))
                .andExpect(jsonPath("$[0].price_at_purchase").value(99.95));
        mvc.perform(delete(path).header("Authorization",token)).andExpect(status().isOk());
        mvc.perform(get("/api/purchases/me").header("Authorization",token))
                .andExpect(jsonPath("$[0].vehicle_id").value(org.hamcrest.Matchers.nullValue()))
                .andExpect(jsonPath("$[0].vehicle_maker").value("Unknown"))
                .andExpect(jsonPath("$[0].buyer_name").value("buyer"));
    }

    @Test void validationAndPublicAccess() throws Exception {
        mvc.perform(get("/api/vehicles/search?q=am&maker=toy&model=ry&category=sed&min_price=99.95&max_price=99.95")
                .header("Authorization","Bearer stale")).andExpect(jsonPath("$[0].maker").value("Toyota"));
        mvc.perform(post(path+"/purchase").header("Authorization",token).contentType("application/json").content("{}"))
                .andExpect(status().isUnprocessableEntity()).andExpect(jsonPath("$.detail.length()").value(3));
        assertThat(postAction("/restock?amount=0")).isEqualTo(422);
        db.update("update users set role='user'");
        assertThat(postAction("/restock")).isEqualTo(403);
        assertThat(stock()).isOne();
    }

    @Test void routingAndCors() throws Exception {
        mvc.perform(get("/api/vehicles/search/?q=Toyota"))
                .andExpect(status().isTemporaryRedirect())
                .andExpect(header().string("Location","/api/vehicles/search?q=Toyota"));
        mvc.perform(options(path+"/purchase").header("Origin","http://localhost:5173")
                .header("Access-Control-Request-Method","POST")
                .header("Access-Control-Request-Headers","authorization,content-type"))
                .andExpect(status().isOk())
                .andExpect(header().string("Access-Control-Allow-Origin","http://localhost:5173"));
        mvc.perform(get("/api/purchases/me").header("Authorization","Bearer invalid"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.detail").value("Could not validate credentials"));
    }

    @Test void multiUnit() throws Exception {
        assertThat(postAction("/restock?amount=2")).isEqualTo(200);
        mvc.perform(post(path+"/purchase").header("Authorization",token).contentType("application/json")
                .content("""
                        {"buyer_name":"Ada","buyer_phone":"555","delivery_address":"Home","quantity":2}
                        """)).andExpect(status().isOk()).andExpect(jsonPath("$.quantity").value(2))
                .andExpect(jsonPath("$.price_at_purchase").value(99.95));
        assertThat(stock()).isOne();
    }

    private static final String CUSTOMER = """
            {"email":"customer@example.com","password":"example-password","role":"admin"}
            """;

    private String customerToken() throws Exception {
        mvc.perform(post("/api/auth/register").contentType("application/json").content(CUSTOMER))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.role").value("user"))
                .andExpect(jsonPath("$.email").value("customer@example.com"))
                .andExpect(jsonPath("$.id").isNumber())
                .andExpect(jsonPath("$.password").doesNotExist())
                .andExpect(jsonPath("$.hashed_password").doesNotExist());
        var result = mvc.perform(post("/api/auth/login").contentType("application/json").content(CUSTOMER))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token_type").value("bearer"))
                .andExpect(jsonPath("$.access_token").isString()).andReturn();
        return "Bearer " + new com.fasterxml.jackson.databind.ObjectMapper()
                .readTree(result.getResponse().getContentAsString()).get("access_token").asText();
    }

    @Test void registrationAndLogin() throws Exception {
        customerToken();
        mvc.perform(post("/api/auth/register").contentType("application/json").content(CUSTOMER))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.detail").value("Email already registered"));
        for (String email : List.of("missing@example.com","customer@example.com")) {
            mvc.perform(post("/api/auth/login").contentType("application/json")
                    .content("""
                            {"email":"%s","password":"wrong"}
                            """.formatted(email)))
                    .andExpect(status().isUnauthorized())
                    .andExpect(jsonPath("$.detail").value("Invalid credentials"));
        }
    }

    @Test void permissions() throws Exception {
        String customer = customerToken();
        for (var request : List.of(post("/api/vehicles"),put(path),delete(path),post(path+"/restock"))) {
            mvc.perform(request).andExpect(status().isUnauthorized());
            mvc.perform(request.header("Authorization",customer))
                    .andExpect(status().isForbidden())
                    .andExpect(jsonPath("$.detail").value("Admin privileges required"));
        }
        mvc.perform(get("/api/purchases/me")).andExpect(status().isUnauthorized());
        mvc.perform(post(path+"/purchase")).andExpect(status().isUnauthorized());
        assertThat(stock()).isOne();
    }

    @Test void customerCheckoutAndIsolation() throws Exception {
        String customer = customerToken();
        mvc.perform(post(path+"/purchase").header("Authorization",customer)
                .contentType("application/json").content("""
                        {"buyer_name":"Jane","buyer_phone":"123","delivery_address":"Home","note":"Call"}
                        """)).andExpect(status().isOk()).andExpect(jsonPath("$.quantity").value(1))
                .andExpect(jsonPath("$.buyer_name").value("Jane"))
                .andExpect(jsonPath("$.note").value("Call"));
        mvc.perform(post(path+"/purchase").header("Authorization",customer))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.detail").value("Vehicle out of stock"));
        mvc.perform(get("/api/purchases/me").header("Authorization",customer))
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].vehicle_model").value("Camry"));
        mvc.perform(get("/api/purchases/me").header("Authorization",token))
                .andExpect(jsonPath("$.length()").value(0));
    }

    @Test void publicCatalogAndAdminWrites() throws Exception {
        mvc.perform(post("/api/vehicles").header("Authorization",token).contentType("application/json")
                .content("""
                        {"maker":"Ford","model":"Focus","year":2020,"category":"Sedan","quantity":0,"price":15000}
                        """)).andExpect(status().isCreated()).andExpect(jsonPath("$.id").isNumber())
                .andExpect(jsonPath("$.price").value(15000));
        for (String auth : List.of("",token)) {
            mvc.perform(get("/api/vehicles").header("Authorization",auth))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(2));
            mvc.perform(get("/api/vehicles/search?maker=for&max_price=15000").header("Authorization",auth))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(1))
                    .andExpect(jsonPath("$[0].model").value("Focus"));
        }
        mvc.perform(post(path+"/restock?amount=3").header("Authorization",token))
                .andExpect(status().isOk()).andExpect(jsonPath("$.quantity").value(4));
        mvc.perform(delete(path).header("Authorization",token))
                .andExpect(status().isOk()).andExpect(jsonPath("$.message").value("Vehicle deleted successfully"));
        mvc.perform(post(path+"/purchase").header("Authorization",token))
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.detail").value("Vehicle not found"));
    }

    @Test void healthAndDocumentation() throws Exception {
        for (String url : List.of("/","/health","/healthz","/api/health")) {
            mvc.perform(get(url)).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("healthy"))
                    .andExpect(jsonPath("$.message").value("Car Dealership API is operational"));
            mvc.perform(head(url)).andExpect(status().isOk());
        }
        mvc.perform(get("/openapi.json")).andExpect(status().isOk())
                .andExpect(jsonPath("$.components.securitySchemes.bearerAuth.scheme").value("bearer"));
        for (String url : List.of("/docs","/redoc","/docs/oauth2-redirect"))
            mvc.perform(get(url)).andExpect(status().isOk());
    }

    @Autowired CatalogInitializer initializer;

    @Test void catalogLoadsOnceWithoutCreatingDemoUsers() throws Exception {
        db.update("delete from users");
        db.update("delete from vehicles");
        db.update("delete from sqlite_sequence where name='vehicles'");
        initializer.run();
        assertThat(db.queryForObject("select count(*) from users",Integer.class)).isZero();
        assertThat(db.queryForObject("select sum(quantity) from vehicles",Integer.class)).isEqualTo(280);
        mvc.perform(get("/api/vehicles")).andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(50));
        db.update("update vehicles set quantity=0 where id=1");
        initializer.run();
        assertThat(db.queryForObject("select quantity from vehicles where id=1",Integer.class)).isZero();
        db.update("delete from vehicles");
        initializer.run();
        assertThat(db.queryForObject("select count(*) from vehicles",Integer.class)).isZero();
    }
}
