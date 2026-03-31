package com.enterprise.wms.config;

import com.enterprise.wms.domain.WmsEnums.LocationType;
import com.enterprise.wms.domain.WmsEnums.MovementType;
import com.enterprise.wms.domain.WmsEnums.RoleName;
import com.enterprise.wms.domain.WmsEnums.VelocityClass;
import com.enterprise.wms.domain.WmsEnums.WeightClass;
import com.enterprise.wms.domain.entity.*;
import com.enterprise.wms.repository.*;
import org.springframework.boot.CommandLineRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.HashSet;

@Component
public class DataInitializer implements CommandLineRunner {
    private final WarehouseRepository warehouseRepository;
    private final LocationRepository locationRepository;
    private final ProductRepository productRepository;
    private final AppUserRepository appUserRepository;
    private final RoleRepository roleRepository;
    private final InventoryRepository inventoryRepository;
    private final LotBatchRepository lotBatchRepository;
    private final MovementHistoryRepository movementHistoryRepository;
    private final PasswordEncoder passwordEncoder;

    public DataInitializer(WarehouseRepository warehouseRepository,
                           LocationRepository locationRepository,
                           ProductRepository productRepository,
                           AppUserRepository appUserRepository,
                           RoleRepository roleRepository,
                           InventoryRepository inventoryRepository,
                           LotBatchRepository lotBatchRepository,
                           MovementHistoryRepository movementHistoryRepository,
                           PasswordEncoder passwordEncoder) {
        this.warehouseRepository = warehouseRepository;
        this.locationRepository = locationRepository;
        this.productRepository = productRepository;
        this.appUserRepository = appUserRepository;
        this.roleRepository = roleRepository;
        this.inventoryRepository = inventoryRepository;
        this.lotBatchRepository = lotBatchRepository;
        this.movementHistoryRepository = movementHistoryRepository;
        this.passwordEncoder = passwordEncoder;
    }

    @Override
    public void run(String... args) {
        Warehouse mum = warehouseRepository.findByCode("WH-MUM-01")
                .orElseGet(() -> createWarehouse("WH-MUM-01", "Mumbai Main Warehouse"));
        Warehouse del = warehouseRepository.findByCode("WH-DEL-01")
                .orElseGet(() -> createWarehouse("WH-DEL-01", "Delhi Distribution Hub"));
        Warehouse blr = warehouseRepository.findByCode("WH-BLR-01")
                .orElseGet(() -> createWarehouse("WH-BLR-01", "Bengaluru Automation Hub"));

        Location mumFast = ensureLocation(mum, "A", "R1", "S1", "B1", 1000);
        Location mumSlow = ensureLocation(mum, "C", "R8", "S3", "B4", 800);
        Location delSafety = ensureLocation(del, "B", "R2", "S1", "B2", 700);
        Location blrBulk = ensureLocation(blr, "D", "R4", "S2", "B6", 1200);

        Product bearings = ensureProduct("SKU-1001", "Industrial Bearings", "8901000000011", 20, VelocityClass.FAST, WeightClass.HEAVY);
        Product hydraulic = ensureProduct("SKU-1002", "Hydraulic Fluid 5L", "8901000000012", 15, VelocityClass.MEDIUM, WeightClass.MEDIUM);
        Product bolts = ensureProduct("SKU-1003", "Steel Bolts M12", "8901000000013", 100, VelocityClass.FAST, WeightClass.MEDIUM);
        Product helmets = ensureProduct("SKU-1004", "Safety Helmets", "8901000000014", 25, VelocityClass.MEDIUM, WeightClass.LIGHT);
        Product spray = ensureProduct("SKU-1005", "Lubricant Spray", "8901000000015", 10, VelocityClass.SLOW, WeightClass.LIGHT);
        Product filters = ensureProduct("SKU-1006", "Filter Cartridges", "8901000000016", 30, VelocityClass.MEDIUM, WeightClass.LIGHT);

        if (inventoryRepository.count() == 0) {
            seedInventory(bearings, mum, mumFast, 12, 20, 18, MovementType.RECEIVE, "OPS-01");
            seedInventory(hydraulic, mum, mumSlow, 5, 15, 12, MovementType.PICK, "OPS-03");
            seedInventory(bolts, del, delSafety, 340, 100, 180, MovementType.RECEIVE, "OPS-01");
            seedInventory(helmets, del, delSafety, 8, 25, 7, MovementType.SHIP, "OPS-02");
            seedInventory(spray, blr, blrBulk, 3, 10, 5, MovementType.REPLENISH, "OPS-02");
            seedInventory(filters, blr, blrBulk, 55, 30, 45, MovementType.RECEIVE, "OPS-01");
        }

        if (appUserRepository.count() == 0) {
            Role adminRole = roleRepository.findByName(RoleName.ADMIN).orElseGet(() -> {
                Role r = new Role();
                r.setName(RoleName.ADMIN);
                return roleRepository.save(r);
            });
            Role managerRole = roleRepository.findByName(RoleName.MANAGER).orElseGet(() -> {
                Role r = new Role();
                r.setName(RoleName.MANAGER);
                return roleRepository.save(r);
            });
            Role workerRole = roleRepository.findByName(RoleName.WORKER).orElseGet(() -> {
                Role r = new Role();
                r.setName(RoleName.WORKER);
                return roleRepository.save(r);
            });

            AppUser admin = new AppUser();
            admin.setUsername("admin");
            admin.setPasswordHash(passwordEncoder.encode("admin123"));
            admin.setRoles(new HashSet<>(Arrays.asList(adminRole, managerRole, workerRole)));
            appUserRepository.save(admin);
        }
    }

    private Warehouse createWarehouse(String code, String name) {
        Warehouse warehouse = new Warehouse();
        warehouse.setCode(code);
        warehouse.setName(name);
        return warehouseRepository.save(warehouse);
    }

    private Location ensureLocation(Warehouse warehouse, String zone, String rack, String shelf, String bin, int capacity) {
        return locationRepository.findAll().stream()
                .filter(location -> location.getWarehouse() != null
                        && location.getWarehouse().getId().equals(warehouse.getId())
                        && zone.equals(location.getZone())
                        && rack.equals(location.getRack())
                        && shelf.equals(location.getShelf())
                        && bin.equals(location.getBin()))
                .findFirst()
                .orElseGet(() -> {
                    Location location = new Location();
                    location.setWarehouse(warehouse);
                    location.setZone(zone);
                    location.setRack(rack);
                    location.setShelf(shelf);
                    location.setBin(bin);
                    location.setLocationType(LocationType.STORAGE);
                    location.setCapacity(capacity);
                    location.setOccupied(0);
                    return locationRepository.save(location);
                });
    }

    private Product ensureProduct(String sku, String name, String barcode, int reorderLevel,
                                  VelocityClass velocityClass, WeightClass weightClass) {
        return productRepository.findBySku(sku).orElseGet(() -> {
            Product product = new Product();
            product.setSku(sku);
            product.setName(name);
            product.setBarcode(barcode);
            product.setReorderLevel(reorderLevel);
            product.setVelocityClass(velocityClass);
            product.setWeightClass(weightClass);
            return productRepository.save(product);
        });
    }

    private void seedInventory(Product product, Warehouse warehouse, Location location, int qty,
                               int reorderLevel, int expiryDays, MovementType movementType, String performedBy) {
        product.setReorderLevel(reorderLevel);
        productRepository.save(product);

        LotBatch lotBatch = new LotBatch();
        lotBatch.setProduct(product);
        lotBatch.setLotNo("LOT-" + product.getSku());
        lotBatch.setExpiryDate(LocalDate.now().plusDays(expiryDays));
        lotBatch.setReceivedAt(LocalDateTime.now().minusDays(3));
        lotBatchRepository.save(lotBatch);

        Inventory inventory = new Inventory();
        inventory.setProduct(product);
        inventory.setWarehouse(warehouse);
        inventory.setLocation(location);
        inventory.setLotBatch(lotBatch);
        inventory.setQuantity(qty);
        inventory.setReservedQty(Math.min(3, qty));
        inventoryRepository.save(inventory);

        MovementHistory history = new MovementHistory();
        history.setProduct(product);
        history.setToLocation(location);
        history.setQuantity(Math.max(1, Math.min(qty, 25)));
        history.setMovementType(movementType);
        history.setEventTime(LocalDateTime.now().minusHours((long) (Math.random() * 8) + 1));
        history.setPerformedBy(performedBy);
        history.setReferenceNo("INIT-" + product.getSku());
        movementHistoryRepository.save(history);
    }
}
