package com.enterprise.wms.service;

import com.enterprise.wms.domain.WmsEnums.MovementType;
import com.enterprise.wms.domain.WmsEnums.VelocityClass;
import com.enterprise.wms.domain.WmsEnums.WeightClass;
import com.enterprise.wms.domain.entity.Inventory;
import com.enterprise.wms.domain.entity.Location;
import com.enterprise.wms.domain.entity.MovementHistory;
import com.enterprise.wms.domain.entity.Product;
import com.enterprise.wms.domain.entity.Warehouse;
import com.enterprise.wms.repository.InventoryRepository;
import com.enterprise.wms.repository.LocationRepository;
import com.enterprise.wms.repository.MovementHistoryRepository;
import com.enterprise.wms.repository.ProductRepository;
import com.enterprise.wms.repository.WarehouseRepository;
import jakarta.transaction.Transactional;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;

@Service
public class PutawayService {
    private final WarehouseRepository warehouseRepository;
    private final LocationRepository locationRepository;
    private final InventoryRepository inventoryRepository;
    private final MovementHistoryRepository movementHistoryRepository;
    private final ProductRepository productRepository;

    public PutawayService(WarehouseRepository warehouseRepository,
                          LocationRepository locationRepository,
                          InventoryRepository inventoryRepository,
                          MovementHistoryRepository movementHistoryRepository,
                          ProductRepository productRepository) {
        this.warehouseRepository = warehouseRepository;
        this.locationRepository = locationRepository;
        this.inventoryRepository = inventoryRepository;
        this.movementHistoryRepository = movementHistoryRepository;
        this.productRepository = productRepository;
    }

    public Location suggestStorageLocation(String warehouseCode) {
        Warehouse warehouse = warehouseRepository.findByCode(warehouseCode)
                .orElseThrow(() -> new IllegalArgumentException("Warehouse not found"));
        List<Location> candidates = locationRepository.findByWarehouseAndOccupiedLessThan(warehouse, Integer.MAX_VALUE);
        return candidates.stream()
                .filter(l -> l.getCapacity() != null && l.getOccupied() != null && l.getCapacity() > l.getOccupied())
                .min(Comparator.comparingInt(l -> l.getCapacity() - l.getOccupied()))
                .orElseThrow(() -> new IllegalStateException("No available location"));
    }

    public Location suggestStorageLocation(String warehouseCode, Long productId) {
        Warehouse warehouse = warehouseRepository.findByCode(warehouseCode)
                .orElseThrow(() -> new IllegalArgumentException("Warehouse not found"));
        Product product = productRepository.findById(productId)
                .orElseThrow(() -> new IllegalArgumentException("Product not found"));
        List<Location> candidates = locationRepository.findByWarehouseAndOccupiedLessThan(warehouse, Integer.MAX_VALUE);
        return candidates.stream()
                .filter(l -> l.getCapacity() != null && l.getOccupied() != null && l.getCapacity() > l.getOccupied())
                .min(Comparator.comparingInt(l -> slottingScore(l, product)))
                .orElseThrow(() -> new IllegalStateException("No slot available for product"));
    }

    @Transactional
    public Inventory executePutaway(Long inventoryId, Long locationId, Integer quantity, String performedBy) {
        Inventory inventory = inventoryRepository.findById(inventoryId).orElseThrow();
        Location location = locationRepository.findById(locationId).orElseThrow();
        inventory.setLocation(location);
        inventoryRepository.save(inventory);

        location.setOccupied((location.getOccupied() == null ? 0 : location.getOccupied()) + quantity);
        locationRepository.save(location);

        MovementHistory history = new MovementHistory();
        history.setProduct(inventory.getProduct());
        history.setToLocation(location);
        history.setQuantity(quantity);
        history.setMovementType(MovementType.PUTAWAY);
        history.setEventTime(LocalDateTime.now());
        history.setPerformedBy(performedBy);
        movementHistoryRepository.save(history);
        return inventory;
    }

    private int slottingScore(Location location, Product product) {
        int score = (location.getCapacity() - location.getOccupied());
        String zone = location.getZone() == null ? "" : location.getZone().toUpperCase();
        String shelf = location.getShelf() == null ? "" : location.getShelf().toUpperCase();
        if (product.getVelocityClass() == VelocityClass.FAST && zone.startsWith("A")) {
            score -= 100;
        }
        if (product.getVelocityClass() == VelocityClass.SLOW && zone.startsWith("C")) {
            score -= 80;
        }
        if (product.getWeightClass() == WeightClass.HEAVY && shelf.endsWith("1")) {
            score -= 120;
        }
        if (product.getWeightClass() == WeightClass.LIGHT && shelf.endsWith("3")) {
            score -= 40;
        }
        return score;
    }
}
