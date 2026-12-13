package drivehub;

import com.fasterxml.jackson.databind.JsonNode;
import java.math.BigDecimal;
import java.util.*;
import static drivehub.Errors.*;

final class Input {
    private final JsonNode body;
    private final List<Map<String,Object>> issues = new ArrayList<>();

    Input(JsonNode body) {
        this.body = body;
        if (!body.isObject()) throw new Failure(422,List.of(issue("body","","model_attributes_type",
                "Input should be a valid dictionary or object to extract fields from",body)));
    }

    private JsonNode field(String key) {
        if (!body.has(key)) issues.add(issue("body",key,"missing","Field required",body));
        return body.get(key);
    }

    String text(String key, String fallback) {
        if (!body.has(key) && fallback != null) return fallback;
        JsonNode node = field(key);
        if (node == null) return null;
        if (!node.isTextual()) issues.add(issue("body",key,"string_type","Input should be a valid string",node));
        return node.textValue();
    }

    String note() {
        return body.hasNonNull("note") ? text("note",null) : null;
    }

    BigDecimal number(String key, BigDecimal fallback, int minimum, boolean integer) {
        if (!body.has(key) && fallback != null) return fallback;
        JsonNode node = field(key);
        if (node == null) return null;
        try {
            BigDecimal value = new BigDecimal(node.asText().strip());
            if (integer) value.intValueExact();
            if (value.compareTo(BigDecimal.valueOf(minimum)) < 0)
                issues.add(bound("body",key,node,minimum));
            return value;
        } catch (NumberFormatException | ArithmeticException invalid) {
            issues.add(issue("body",key,integer ? "int_parsing" : "float_parsing",
                    integer ? "Input should be a valid integer" : "Input should be a valid number",node));
            return null;
        }
    }

    static Map<String,Object> bound(String source,String key,Object input,int minimum) {
        var error = issue(source,key,"greater_than_equal","Input should be greater than or equal to " + minimum,input);
        error.put("ctx",Map.of("ge",minimum));
        return error;
    }

    int integer(String key, Integer fallback, int min) {
        var value = number(key,fallback == null ? null : BigDecimal.valueOf(fallback),min,true);
        return value == null ? 0 : value.intValueExact();
    }

    void validate() {
        if (!issues.isEmpty()) throw new Failure(422,issues);
    }
}
