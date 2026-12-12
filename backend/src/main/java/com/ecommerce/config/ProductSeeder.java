package com.ecommerce.config;

import com.ecommerce.entity.Product;
import com.ecommerce.entity.Seller;
import com.ecommerce.repository.ProductRepository;
import com.ecommerce.repository.SellerRepository;
import java.math.BigDecimal;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

/**
 * Seeds initial realistic INR product records into PostgreSQL only when the {@code products}
 * table is empty, ensuring an immediately usable storefront without overwriting user data.
 */
@Component
@Profile("dev & !prod")
@ConditionalOnProperty(name = "app.seed.enabled", havingValue = "true", matchIfMissing = false)
public class ProductSeeder implements CommandLineRunner {

    private static final Logger log = LoggerFactory.getLogger(ProductSeeder.class);

    private final ProductRepository productRepository;
    private final SellerRepository sellerRepository;

    @Autowired
    public ProductSeeder(ProductRepository productRepository, SellerRepository sellerRepository) {
        this.productRepository = productRepository;
        this.sellerRepository = sellerRepository;
    }

    public ProductSeeder(ProductRepository productRepository) {
        this(productRepository, null);
    }

    @Override
    public void run(String... args) {
        if (productRepository.count() > 0) {
            return;
        }

        Seller defaultSeller = sellerRepository != null ? sellerRepository.resolveDefaultHouseSeller() : null;

        List<Product> initialProducts = List.of(
                buildProduct(
                        "Sony WH-1000XM5 Wireless Noise Cancelling Headphones",
                        "Industry-leading dual-processor active noise cancellation with 30-hour battery life, multipoint Bluetooth connectivity, and crystal-clear hands-free calling.",
                        new BigDecimal("26990.00"),
                        "Audio",
                        "Sony",
                        "AUD-SONY-XM5",
                        "https://images.unsplash.com/photo-1618366712010-f4ae9c647dcb?auto=format&fit=crop&w=800&q=80",
                        18,
                        defaultSeller
                ),
                buildProduct(
                        "Apple Watch Series 10 GPS 46mm",
                        "Thinnest Apple Watch design featuring an expansive wide-angle OLED display, advanced health sensors, fast charging, and 50m water resistance.",
                        new BigDecimal("46900.00"),
                        "Wearables",
                        "Apple",
                        "WRB-APL-S10",
                        "https://images.unsplash.com/photo-1546868871-7041f2a55e12?auto=format&fit=crop&w=800&q=80",
                        12,
                        defaultSeller
                ),
                buildProduct(
                        "Keychron K2 Pro Mechanical Keyboard",
                        "Wireless QMK/VIA programmable 75% mechanical keyboard with hot-swappable tactile switches, PBT keycaps, and Mac/Windows support.",
                        new BigDecimal("8999.00"),
                        "Electronics",
                        "Keychron",
                        "ELC-KEY-K2P",
                        "https://images.unsplash.com/photo-1587829741301-dc798b83add3?auto=format&fit=crop&w=800&q=80",
                        25,
                        defaultSeller
                ),
                buildProduct(
                        "Logitech MX Master 3S Wireless Mouse",
                        "Ergonomic performance mouse with 8,000 DPI track-on-glass sensor, MagSpeed electromagnetic scrolling, and quiet clicks.",
                        new BigDecimal("9495.00"),
                        "Electronics",
                        "Logitech",
                        "ELC-LOG-MX3S",
                        "https://images.unsplash.com/photo-1527864550417-7fd91fc51a46?auto=format&fit=crop&w=800&q=80",
                        30,
                        defaultSeller
                ),
                buildProduct(
                        "Nike Pegasus 41 Running Shoes",
                        "Responsive daily road running shoes built with ReactX foam midsole and dual Air Zoom units for energized cushioning.",
                        new BigDecimal("11895.00"),
                        "Footwear",
                        "Nike",
                        "FTW-NIK-PEG41",
                        "https://images.unsplash.com/photo-1542291026-7eec264c27ff?auto=format&fit=crop&w=800&q=80",
                        20,
                        defaultSeller
                ),
                buildProduct(
                        "Nespresso Vertuo Pop Espresso Maker",
                        "Compact single-serve coffee and espresso machine featuring one-touch Centrifusion brewing technology and fast 30-second heat-up.",
                        new BigDecimal("14999.00"),
                        "Home & Kitchen",
                        "Nespresso",
                        "HMK-NES-VPOP",
                        "https://images.unsplash.com/photo-1517668808822-9ebb02f2a0e6?auto=format&fit=crop&w=800&q=80",
                        9,
                        defaultSeller
                ),
                buildProduct(
                        "Bellroy Transit Workpack 20L",
                        "Weather-resistant everyday backpack with separate padded 16-inch laptop pocket, hidden valuables pouch, and contoured breathable straps.",
                        new BigDecimal("15490.00"),
                        "Accessories",
                        "Bellroy",
                        "ACC-BEL-TR20",
                        "https://images.unsplash.com/photo-1553062407-98eeb64c6a62?auto=format&fit=crop&w=800&q=80",
                        14,
                        defaultSeller
                ),
                buildProduct(
                        "Marshall Emberton II Portable Speaker",
                        "Compact IP67 dust-and-waterproof Bluetooth speaker delivering rich 360-degree True Stereophonic sound for up to 30 hours.",
                        new BigDecimal("14999.00"),
                        "Audio",
                        "Marshall",
                        "AUD-MAR-EMB2",
                        "https://images.unsplash.com/photo-1608043152269-423dbba4e7e1?auto=format&fit=crop&w=800&q=80",
                        4,
                        defaultSeller
                )
        );

        productRepository.saveAll(initialProducts);
        log.info("Seeded {} sample products into PostgreSQL.", initialProducts.size());
    }

    private static Product buildProduct(
            String name,
            String description,
            BigDecimal price,
            String category,
            String brand,
            String sku,
            String imageUrl,
            int stockQuantity,
            Seller seller
    ) {
        Product product = new Product();
        product.setSeller(seller);
        product.setName(name);
        product.setDescription(description);
        product.setPrice(price);
        product.setCategory(category);
        product.setBrand(brand);
        product.setSku(sku);
        product.setImageUrl(imageUrl);
        product.setStockQuantity(stockQuantity);
        product.setActive(Boolean.TRUE);
        return product;
    }
}
