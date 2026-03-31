package com.enterprise.wms.service;

import com.enterprise.wms.domain.WmsEnums.AlertType;
import com.enterprise.wms.domain.entity.Alert;
import com.enterprise.wms.domain.entity.Inventory;
import com.enterprise.wms.domain.entity.LotBatch;
import com.enterprise.wms.repository.AlertRepository;
import com.enterprise.wms.repository.InventoryRepository;
import com.enterprise.wms.repository.LotBatchRepository;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Service
public class AnalyticsService {
    private final InventoryRepository inventoryRepository;
    private final LotBatchRepository lotBatchRepository;
    private final AlertRepository alertRepository;

    public AnalyticsService(InventoryRepository inventoryRepository,
                            LotBatchRepository lotBatchRepository,
                            AlertRepository alertRepository) {
        this.inventoryRepository = inventoryRepository;
        this.lotBatchRepository = lotBatchRepository;
        this.alertRepository = alertRepository;
    }

    public List<Alert> runRuleEngine() {
        List<Alert> created = new ArrayList<>();
        for (Inventory inventory : inventoryRepository.findAll()) {
            int qty = inventory.getQuantity() == null ? 0 : inventory.getQuantity();
            int reorder = inventory.getProduct().getReorderLevel() == null ? 0 : inventory.getProduct().getReorderLevel();
            if (qty <= reorder) {
                created.add(createAlert(AlertType.LOW_STOCK, "Low stock: " + inventory.getProduct().getSku(), "HIGH"));
            }
        }
        for (LotBatch lot : lotBatchRepository.findByExpiryDateLessThanEqual(LocalDate.now().plusDays(7))) {
            created.add(createAlert(AlertType.EXPIRY, "Expiry soon for lot " + lot.getLotNo(), "MEDIUM"));
        }
        return created;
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
