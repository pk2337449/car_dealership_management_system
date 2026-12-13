package drivehub;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.core.env.Environment;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
class CatalogInitializer implements CommandLineRunner {
    private final JdbcClient db;
    private final Inventory inventory;
    private final Identity identity;
    private final ObjectMapper mapper;
    private final boolean demo;
    private final boolean seedInventory;

    CatalogInitializer(JdbcClient db, Inventory inventory, Identity identity, ObjectMapper mapper,
                       Environment environment, @Value("${SEED_INVENTORY:true}") boolean seedInventory) {
        this.db = db;
        this.inventory = inventory;
        this.identity = identity;
        this.mapper = mapper;
        this.demo = environment.matchesProfiles("demo");
        this.seedInventory = seedInventory;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void run(String... args) throws Exception {
        if (!seedInventory) return;
        // AUTOINCREMENT retains the last ID even after an admin removes every vehicle.
        boolean fresh = db.sql("""
                SELECT NOT EXISTS(SELECT 1 FROM vehicles)
                   AND NOT EXISTS(SELECT 1 FROM sqlite_sequence WHERE name='vehicles' AND seq>0)
                   AND NOT EXISTS(SELECT 1 FROM purchase_history)
                """).query(Boolean.class).single();
        if (!fresh) return;
        if (demo && db.sql("SELECT EXISTS(SELECT 1 FROM users)").query(Boolean.class).single())
            throw new IllegalStateException("Demo requires an empty SQLite database");

        try (var stream = getClass().getResourceAsStream("/vehicles.json")) {
            mapper.readTree(stream).forEach(inventory::create);
        }
        if (!demo) return;

        var admin = identity.register(new Identity.Credentials("admin@dealership.com","admin123"));
        db.sql("UPDATE users SET role='admin' WHERE id=?").param(admin.id()).update();
        identity.register(new Identity.Credentials("user@dealership.com","user123"));
    }
}
