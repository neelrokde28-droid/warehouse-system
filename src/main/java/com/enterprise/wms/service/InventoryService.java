package com.enterprise.wms.service;

import com.enterprise.wms.domain.WmsEnums.AlertType;
import com.enterprise.wms.domain.WmsEnums.MovementType;
import com.enterprise.wms.domain.entity.Alert;
import com.enterprise.wms.domain.entity.Inventory;
import com.enterprise.wms.domain.entity.MovementHistory;
import com.enterprise.wms.repository.AlertRepository;
import com.enterprise.wms.repository.InventoryRepository;
import com.enterprise.wms.repository.MovementHistoryRepository;
import jakarta.transaction.Transactional;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
public class InventoryService {
    private final InventoryRepository inventoryRepository;
    private final MovementHistoryRepository movementHistoryRepository;
    private final AlertRepository alertRepository;

    public InventoryService(InventoryRepository inventoryRepository,
                            MovementHistoryRepository movementHistoryRepository,
                            AlertRepository alertRepository) {
        this.inventoryRepository = inventoryRepository;
        this.movementHistoryRepository = movementHistoryRepository;
        this.alertRepository = alertRepository;
    }

    public List<Inventory> realTimeStock() {
        return inventoryRepository.findAll();
    }

    public List<MovementHistory> movementHistory() {
        return movementHistoryRepository.findAll();
    }

    @Transactional
    public Inventory cycleCountAdjust(Long inventoryId, Integer actualQty, String performedBy) {
        Inventory inventory = inventoryRepository.findById(inventoryId).orElseThrow();
        int before = inventory.getQuantity() == null ? 0 : inventory.getQuantity();
        int delta = actualQty - before;
        inventory.setQuantity(actualQty);
        inventoryRepository.save(inventory);

        MovementHistory adjustment = new MovementHistory();
        adjustment.setProduct(inventory.getProduct());
        adjustment.setQuantity(Math.abs(delta));
        adjustment.setMovementType(MovementType.ADJUSTMENT);
        adjustment.setEventTime(LocalDateTime.now());
        adjustment.setPerformedBy(performedBy);
        adjustment.setReferenceNo("CYCLE-COUNT");
        movementHistoryRepository.save(adjustment);
        return inventory;
    }

    public List<Alert> replenishmentAlerts() {
        return inventoryRepository.findAll().stream()
                .filter(i -> (i.getQuantity() == null ? 0 : i.getQuantity()) <= (i.getProduct().getReorderLevel() == null ? 0 : i.getProduct().getReorderLevel()))
                .map(i -> createAlert(AlertType.REPLENISHMENT, "Replenish SKU " + i.getProduct().getSku(), "HIGH"))
                .toList();
    }

    public Map<String, List<String>> fastSlowDeadStock() {
        LocalDateTime since = LocalDateTime.now().minusDays(30);
        Map<String, Long> moveCounts = movementHistoryRepository.findByEventTimeAfter(since).stream()
                .collect(Collectors.groupingBy(m -> m.getProduct().getSku(), Collectors.counting()));
        List<String> sorted = moveCounts.entrySet().stream()
                .sorted(Map.Entry.comparingByValue(Comparator.reverseOrder()))
                .map(Map.Entry::getKey)
                .toList();
        List<String> fast = sorted.stream().limit(5).toList();
        List<String> slow = sorted.stream().skip(Math.max(0, sorted.size() - 5)).toList();
        List<String> dead = inventoryRepository.findAll().stream()
                .map(i -> i.getProduct().getSku())
                .filter(sku -> !moveCounts.containsKey(sku))
                .distinct()
                .toList();
        return Map.of("fastMoving", fast, "slowMoving", slow, "deadStock", dead);
    }

    private Alert createAlert(AlertType type, String message, String severity) {
        Alert alert = new Alert();
        alert.setAlertType(type);
        alert.setMessage(message);
        alert.setSeverity(severity);
        alert.setResolved(false);
        alert.setCreatedAt(LocalDateTime.now());
        return alertRepository.save(alert);
    }
}
