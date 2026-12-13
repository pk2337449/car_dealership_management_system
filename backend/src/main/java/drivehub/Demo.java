package drivehub;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@Profile("demo")
class Demo implements CommandLineRunner {
    private final JdbcClient db;
    private final Inventory inventory;
    private final Identity identity;
    private final ObjectMapper mapper;

    Demo(JdbcClient db, Inventory inventory, Identity identity, ObjectMapper mapper) {
        this.db = db;
        this.inventory = inventory;
        this.identity = identity;
        this.mapper = mapper;
    }

    @Transactional
    public void run(String... args) throws Exception {
        if (!db.sql("""
                SELECT NOT EXISTS(SELECT 1 FROM users) AND NOT EXISTS(SELECT 1 FROM vehicles)
                AND NOT EXISTS(SELECT 1 FROM purchase_history)
                """).query(Boolean.class).single())
            throw new IllegalStateException("Demo requires an empty SQLite database");
        try (var stream = getClass().getResourceAsStream("/vehicles.json")) {
            mapper.readTree(stream).forEach(inventory::create);
        }
        var admin = identity.register(new Identity.Credentials("admin@dealership.com","admin123"));
        db.sql("UPDATE users SET role='admin' WHERE id=?").param(admin.id()).update();
        identity.register(new Identity.Credentials("user@dealership.com","user123"));
    }
}
