package drivehub;

import java.math.BigDecimal;
import java.util.*;
import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import static drivehub.Errors.Failure;

@RestController
class Purchases {
    record Receipt(int id, int userId, Integer vehicleId, String vehicleMaker, String vehicleModel,
                   int quantity, BigDecimal priceAtPurchase, String buyerName, String buyerPhone,
                   String deliveryAddress, String note, String purchasedAt) {}
    private static final String HISTORY = """
            SELECT p.id,p.user_id,p.vehicle_id,coalesce(v.maker,'Unknown') AS vehicle_maker,
                   coalesce(v.model,'Unknown') AS vehicle_model,p.quantity,p.price_at_purchase_cents / 100.0 AS price_at_purchase,
                   p.buyer_name,p.buyer_phone,p.delivery_address,p.note,p.purchased_at
            FROM purchase_history p LEFT JOIN vehicles v ON v.id=p.vehicle_id
            WHERE p.user_id=?
            """;
    private final JdbcClient db;
    private final Inventory inventory;

    Purchases(JdbcClient db, Inventory inventory) {
        this.db = db;
        this.inventory = inventory;
    }

    @GetMapping("/api/purchases/me")
    List<Receipt> history(@AuthenticationPrincipal Identity.User user) {
        return db.sql(HISTORY + " ORDER BY p.purchased_at DESC, p.id DESC").param(user.id()).query(Receipt.class).list();
    }

    @Transactional
    @PostMapping("/api/vehicles/{vehicle_id}/purchase")
    Receipt purchase(@AuthenticationPrincipal Identity.User user, @PathVariable int vehicle_id,
                     @RequestBody(required=false) JsonNode body) {
        String name = user.email().split("@")[0], phone = "N/A", address = "N/A", note = null;
        int quantity = 1;
        if (body != null && !body.isNull()) {
            Input input = new Input(body);
            name = input.text("buyer_name",null);
            phone = input.text("buyer_phone",null);
            address = input.text("delivery_address",null);
            note = input.note();
            quantity = input.integer("quantity",1,1);
            input.validate();
        }
        var vehicle = inventory.find(vehicle_id);
        if (vehicle.quantity() < quantity) throw new Failure(400,"Vehicle out of stock");
        try {
            db.sql("UPDATE vehicles SET quantity=quantity-?, updated_at=strftime('%Y-%m-%dT%H:%M:%fZ','now') WHERE id=?")
                    .params(quantity,vehicle_id).update();
            int id = db.sql("""
                    INSERT INTO purchase_history(user_id,vehicle_id,quantity,price_at_purchase_cents,
                                                 buyer_name,buyer_phone,delivery_address,note)
                    VALUES (?,?,?,?,?,?,?,?) RETURNING id
                    """).params(user.id(),vehicle_id,quantity,Inventory.cents(vehicle.price()),name,phone,address,note)
                    .query(Integer.class).single();
            return db.sql(HISTORY + " AND p.id=?").params(user.id(),id).query(Receipt.class).single();
        } catch (org.springframework.dao.DataIntegrityViolationException ex) {
            throw new Failure(400,"Vehicle out of stock");
        }
    }
}
