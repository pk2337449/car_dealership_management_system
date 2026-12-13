package drivehub;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.*;
import com.fasterxml.jackson.databind.JsonNode;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import static drivehub.Errors.Failure;

@RestController
@RequestMapping("/api/vehicles")
class Inventory {
    record Vehicle(int id, String maker, String model, int year, String category, BigDecimal price,
                   int quantity, String createdAt, String updatedAt) {}
    private static final String COLUMNS = "id,maker,model,year,category,price_cents / 100.0 AS price,quantity,created_at,updated_at";
    private static final String SELECT = "SELECT " + COLUMNS + " FROM vehicles";
    private final JdbcClient db;

    Inventory(JdbcClient db) { this.db = db; }

    @GetMapping
    List<Vehicle> all() { return db.sql(SELECT).query(Vehicle.class).list(); }

    @GetMapping("/search")
    List<Vehicle> search(@RequestParam(required=false) String q,
                         @RequestParam(required=false) String maker,
                         @RequestParam(required=false) String model,
                         @RequestParam(required=false) String category,
                         @RequestParam(required=false) BigDecimal min_price,
                         @RequestParam(required=false) BigDecimal max_price) {
        StringBuilder sql = new StringBuilder(SELECT + " WHERE true");
        List<Object> args = new ArrayList<>();
        if (q != null && !q.isEmpty()) {
            sql.append(" AND (maker LIKE ? OR model LIKE ?)");
            args.add("%" + q + "%");
            args.add("%" + q + "%");
        }
        if (maker != null && !maker.isEmpty()) {
            sql.append(" AND maker LIKE ?");
            args.add("%" + maker + "%");
        }
        if (model != null && !model.isEmpty()) {
            sql.append(" AND model LIKE ?");
            args.add("%" + model + "%");
        }
        if (category != null && !category.isEmpty()) {
            sql.append(" AND category LIKE ?");
            args.add("%" + category + "%");
        }
        if (min_price != null) { sql.append(" AND price_cents >= ?"); args.add(min_price.movePointRight(2)); }
        if (max_price != null) { sql.append(" AND price_cents <= ?"); args.add(max_price.movePointRight(2)); }
        return db.sql(sql.toString()).params(args).query(Vehicle.class).list();
    }

    private List<Object> fields(JsonNode body, Vehicle old) {
        Input input = new Input(body);
        String maker = input.text("maker",old == null ? null : old.maker());
        String model = input.text("model",old == null ? null : old.model());
        int year = input.integer("year",old == null ? null : old.year(),1886);
        String category = input.text("category",old == null ? null : old.category());
        BigDecimal price = input.number("price",old == null ? null : old.price(),0,false);
        int quantity = input.integer("quantity",old == null ? null : old.quantity(),0);
        input.validate();
        if (price.compareTo(new BigDecimal("99999999.995")) >= 0)
            throw new Failure(422,List.of(Errors.issue("body","price","value_error","Price exceeds limit",price)));
        return new ArrayList<>(List.of(maker,model,year,category,cents(price),quantity));
    }

    static long cents(BigDecimal price) {
        return price.setScale(2,RoundingMode.HALF_UP).unscaledValue().longValueExact();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    Vehicle create(@RequestBody JsonNode body) {
        return db.sql("INSERT INTO vehicles(maker, model, year, category, price_cents, quantity) VALUES (?,?,?,?,?,?) RETURNING " + COLUMNS)
                .params(fields(body,null)).query(Vehicle.class).single();
    }

    Vehicle find(int id) {
        return db.sql(SELECT + " WHERE id=?").param(id).query(Vehicle.class)
                .optional().orElseThrow(Inventory::missing);
    }

    private static Failure missing() { return new Failure(404,"Vehicle not found"); }

    @Transactional
    @PutMapping("/{vehicle_id}")
    Vehicle update(@PathVariable int vehicle_id, @RequestBody JsonNode body) {
        Vehicle current = find(vehicle_id);
        var values = fields(body,current);
        if (values.equals(List.of(current.maker(), current.model(), current.year(),
                current.category(), cents(current.price()), current.quantity())))
            return current;
        values.add(vehicle_id);
        return db.sql("""
                UPDATE vehicles SET maker=?, model=?, year=?, category=?, price_cents=?, quantity=?, updated_at=strftime('%Y-%m-%dT%H:%M:%fZ','now')
                WHERE id=? RETURNING
                """ + COLUMNS).params(values).query(Vehicle.class).single();
    }

    @DeleteMapping("/{vehicle_id}")
    Map<String,String> delete(@PathVariable int vehicle_id) {
        if (db.sql("DELETE FROM vehicles WHERE id=?").param(vehicle_id).update() == 0) throw missing();
        return Map.of("message","Vehicle deleted successfully");
    }

    @Transactional
    @PostMapping("/{vehicle_id}/restock")
    Vehicle restock(@PathVariable int vehicle_id, @RequestParam(required=false) Integer amount) {
        if (amount == null) amount = 1;
        if (amount < 1) throw new Failure(422,List.of(Input.bound("query","amount",amount.toString(),1)));
        return db.sql("UPDATE vehicles SET quantity=quantity+?, updated_at=strftime('%Y-%m-%dT%H:%M:%fZ','now') WHERE id=? RETURNING " + COLUMNS)
                .params(amount,vehicle_id).query(Vehicle.class).optional().orElseThrow(Inventory::missing);
    }
}
