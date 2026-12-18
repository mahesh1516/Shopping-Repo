package com.example.shopcart;

import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api")
public class ShopController {
    public record Product(String id, String name, int priceInr) {}
    public record Quote(int quantity, int totalInr) {}

    private static final List<Product> PRODUCTS = List.of(
        new Product("desk", "Desk mat", 799),
        new Product("stand", "Laptop stand", 1499),
        new Product("mouse", "Wireless mouse", 999),
        new Product("light", "Reading lamp", 1299)
    );

    @GetMapping("/products")
    public List<Product> products() {
        return PRODUCTS;
    }

    // Prices come only from the server catalog. Each request contains the complete cart.
    @PostMapping("/cart/quote")
    public Quote quote(@RequestBody Map<String, Integer> cart) {
        int count = 0;
        int total = 0;
        for (var entry : cart.entrySet()) {
            Integer units = entry.getValue();
            if (units == null || units < 1 || units > 99) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Use 1 to 99 units");
            }
            Product product = PRODUCTS.stream()
                .filter(p -> p.id().equals(entry.getKey()))
                .findFirst()
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unknown product"));
            count += units;
            total += units * product.priceInr();
        }
        return new Quote(count, total);
    }
}
