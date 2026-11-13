package io.github.virajgadhe.cachemorph.product;

import java.math.BigDecimal;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

public final class ProductCatalog {

    private static final ProductCatalog STANDARD =
            new ProductCatalog(List.of(
                    product("P001", "AeroBook 14", "Laptops", "72999.00"),
                    product("P002", "ProBook 15", "Laptops", "84999.00"),
                    product("P003", "CreatorBook 16", "Laptops", "119999.00"),
                    product("P004", "ViewPlus 24", "Monitors", "12999.00"),
                    product("P005", "ViewPlus 27", "Monitors", "18999.00"),
                    product("P006", "KeyPro Mechanical", "Keyboards", "4999.00"),
                    product("P007", "TypeLite Wireless", "Keyboards", "1999.00"),
                    product("P008", "ClickPro Mouse", "Mice", "1499.00"),
                    product("P009", "TrackMax Mouse", "Mice", "2499.00"),
                    product("P010", "SoundCore Headset", "Audio", "3999.00"),
                    product("P011", "StudioMic USB", "Audio", "5499.00"),
                    product("P012", "ClearView Webcam", "Accessories", "2999.00"),
                    product("P013", "PortHub 7", "Accessories", "2499.00"),
                    product("P014", "DockStation Pro", "Accessories", "8999.00"),
                    product("P015", "FastSSD 1TB", "Storage", "6999.00"),
                    product("P016", "FastSSD 2TB", "Storage", "11999.00"),
                    product("P017", "DataDrive 2TB", "Storage", "5999.00"),
                    product("P018", "DataDrive 4TB", "Storage", "8999.00"),
                    product("P019", "MemoryKit 16GB", "Memory", "3499.00"),
                    product("P020", "MemoryKit 32GB", "Memory", "6499.00"),
                    product("P021", "GraphiCard 8GB", "Components", "32999.00"),
                    product("P022", "GraphiCard 12GB", "Components", "49999.00"),
                    product("P023", "ComputeCore 5", "Components", "15999.00"),
                    product("P024", "ComputeCore 7", "Components", "27999.00"),
                    product("P025", "NetRouter AX", "Networking", "4999.00"),
                    product("P026", "NetRouter AX Pro", "Networking", "7999.00"),
                    product("P027", "Switch 8-Port", "Networking", "2999.00"),
                    product("P028", "PowerBank 20000", "Power", "2499.00"),
                    product("P029", "QuickCharge 65W", "Power", "1999.00"),
                    product("P030", "SmartSpeaker Mini", "Audio", "3499.00"),
                    product("P031", "PhotoCam Mirrorless", "Cameras", "64999.00"),
                    product("P032", "BeamProjector HD", "Displays", "22999.00")
            ));

    private final List<Product> products;
    private final Map<String, Product> productsById;

    public ProductCatalog(List<Product> products) {

        Objects.requireNonNull(products, "Products cannot be null");

        if (products.isEmpty()) {
            throw new IllegalArgumentException(
                    "Product catalogue cannot be empty");
        }

        List<Product> productList = List.copyOf(products);
        Map<String, Product> productIndex = new LinkedHashMap<>();

        for (Product product : productList) {
            Product previous = productIndex.putIfAbsent(
                    product.id(),
                    product);

            if (previous != null) {
                throw new IllegalArgumentException(
                        "Duplicate product ID: " + product.id());
            }
        }

        this.products = productList;
        this.productsById = Collections.unmodifiableMap(productIndex);
    }

    public static ProductCatalog standard() {
        return STANDARD;
    }

    public List<Product> getProducts() {
        return products;
    }

    public Optional<Product> findById(String productId) {
        Objects.requireNonNull(productId, "Product ID cannot be null");
        return Optional.ofNullable(productsById.get(productId));
    }

    public int size() {
        return products.size();
    }

    private static Product product(
            String id,
            String name,
            String category,
            String price) {

        return new Product(
                id,
                name,
                category,
                new BigDecimal(price));
    }
}
